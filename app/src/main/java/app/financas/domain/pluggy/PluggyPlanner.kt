package app.financas.domain.pluggy

import app.financas.domain.Billing
import app.financas.domain.ofx.ImportCandidate
import app.financas.domain.ofx.ImportHeuristics
import app.financas.domain.ofx.ImportPlanner
import app.financas.domain.ofx.InstallmentInfo
import app.financas.domain.ofx.OfxStatement
import app.financas.domain.ofx.OfxTransaction
import app.financas.domain.ofx.PlanContext
import app.financas.domain.ofx.PlanOptions
import java.text.Normalizer
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs

/** Transação como vem da Pluggy, já com o valor em centavos e a data local. */
data class PluggyTx(
    val id: String,
    val description: String,
    /** Valor com o sinal da Pluggy. Cartão: positivo = compra, negativo = pagamento/estorno. */
    val amount: Long,
    /** DEBIT (saída) ou CREDIT (entrada). */
    val type: String,
    val date: LocalDate,
    val status: String? = null,
    val category: String? = null,
    val installmentNumber: Int? = null,
    val totalInstallments: Int? = null,
    val purchaseDate: LocalDate? = null,
    val billId: String? = null,
)

data class PluggyBill(val id: String, val dueDate: LocalDate, val closeDate: LocalDate?, val total: Long)

/** Candidato da sincronização: o mesmo do importador de arquivos, mais a fatura (cartão) e a data da compra. */
data class PluggyCandidate(val candidate: ImportCandidate, val invoice: YearMonth?, val purchaseDate: LocalDate)

object PluggyPlanner {

    const val ID_PREFIX = "pluggy:"

    fun linkId(pluggyAccountId: String) = ID_PREFIX + pluggyAccountId

    // ---------- Cartão: fechamento, vencimento e faturas ----------

    /** Dia de fechamento e vencimento a partir dos dados do cartão ou, na falta, da fatura mais recente. */
    fun closingAndDueDays(closeDate: LocalDate?, dueDate: LocalDate?, bills: List<PluggyBill>): Pair<Int, Int> {
        val last = bills.maxByOrNull { it.dueDate }
        val due = dueDate?.dayOfMonth ?: last?.dueDate?.dayOfMonth
        val close = closeDate?.dayOfMonth ?: last?.closeDate?.dayOfMonth
            ?: due?.let { d -> if (d > 7) d - 7 else d + 21 } // fechamento típico: ~7 dias antes do vencimento
        return (close ?: 1) to (due ?: 10)
    }

    /** Fatura (mês em que fecha) de uma fatura da Pluggy. */
    fun billInvoice(bill: PluggyBill, closingDay: Int, dueDay: Int): YearMonth =
        bill.closeDate?.let { YearMonth.from(it) }
            ?: YearMonth.from(bill.dueDate).let { if (dueDay > closingDay) it else it.minusMonths(1) }

    fun invoiceOf(tx: PluggyTx, bills: Map<String, PluggyBill>, closingDay: Int, dueDay: Int): YearMonth =
        tx.billId?.let(bills::get)?.let { billInvoice(it, closingDay, dueDay) }
            ?: Billing.invoiceFor(tx.date, closingDay)

    // ---------- Conversão para o formato do importador ----------

    fun toOfx(tx: PluggyTx, isCard: Boolean): OfxTransaction {
        val outflow = if (isCard) tx.amount > 0 else tx.type.equals("DEBIT", ignoreCase = true) || (tx.type.isBlank() && tx.amount < 0)
        val value = abs(tx.amount)
        val transfer = tx.category?.let { normalize(it).contains("TRANSFER") } == true
        return OfxTransaction(
            fitId = ID_PREFIX + tx.id,
            date = tx.date,
            amount = if (outflow) -value else value,
            trnType = if (transfer) "XFER" else null,
            memo = tx.description,
            name = null,
        )
    }

    private fun statement(txs: List<PluggyTx>, isCard: Boolean, accountId: String) = OfxStatement(
        isCreditCard = isCard, bankId = null, organization = null, accountId = linkId(accountId), currency = "BRL",
        start = txs.minOfOrNull { it.date }, end = txs.maxOfOrNull { it.date }, balance = null,
        transactions = txs.map { toOfx(it, isCard) },
    )

    /**
     * Planeja as transações de uma conta bancária. [firstId] permite ids únicos entre várias contas.
     * Lançamentos pendentes (agendados/bloqueados) ficam de fora: podem ainda ser cancelados.
     */
    fun planAccount(
        pluggyAccountId: String,
        txs: List<PluggyTx>,
        ctx: PlanContext,
        options: PlanOptions,
        firstId: Int,
        categoryFor: (String?, Boolean) -> Long?,
    ): List<PluggyCandidate> {
        val usable = txs.filter { it.amount != 0L && !it.status.equals("PENDING", ignoreCase = true) }.sortedBy { it.date }
        val planned = ImportPlanner.plan(statement(usable, false, pluggyAccountId), ctx, options)
        return planned.mapIndexed { i, c ->
            val tx = usable[i]
            PluggyCandidate(withHint(c, tx, firstId + i, options, categoryFor), null, tx.date)
        }
    }

    /**
     * Planeja as transações de um cartão. Cada transação vai para a fatura indicada pela Pluggy (billId)
     * ou, se a fatura ainda está aberta, para a fatura calculada pelo dia de fechamento.
     */
    fun planCard(
        pluggyAccountId: String,
        txs: List<PluggyTx>,
        bills: List<PluggyBill>,
        closingDay: Int,
        dueDay: Int,
        contextFor: (YearMonth) -> PlanContext,
        options: PlanOptions,
        firstId: Int,
        categoryFor: (String?, Boolean) -> Long?,
    ): List<PluggyCandidate> {
        val billMap = bills.associateBy { it.id }
        val usable = txs.filter { it.amount != 0L }.sortedBy { it.date }
        var nextId = firstId
        val result = mutableListOf<PluggyCandidate>()
        usable.groupBy { invoiceOf(it, billMap, closingDay, dueDay) }.toSortedMap().forEach { (invoice, group) ->
            val planned = ImportPlanner.plan(statement(group, true, pluggyAccountId), contextFor(invoice), options)
            planned.forEachIndexed { i, c ->
                val tx = group[i]
                result += PluggyCandidate(withHint(c, tx, nextId++, options, categoryFor), invoice, tx.purchaseDate ?: tx.date)
            }
        }
        return dropRepeatedInstallments(result)
    }

    private fun withHint(
        c: ImportCandidate,
        tx: PluggyTx,
        id: Int,
        options: PlanOptions,
        categoryFor: (String?, Boolean) -> Long?,
    ): ImportCandidate {
        val total = tx.totalInstallments ?: 0
        val number = tx.installmentNumber ?: 0
        val installment = if (options.detectInstallments && total in 2..72 && number in 1..total) InstallmentInfo(number, total) else c.installment
        val category = c.categoryId ?: if (options.suggestCategories) categoryFor(tx.category, c.type == app.financas.domain.TxType.OUT) else null
        return c.copy(id = id, installment = installment, categoryId = category)
    }

    /**
     * A mesma compra parcelada aparece uma vez por fatura (1/6, 2/6...). Só a parcela mais antiga
     * da lista é importada: as seguintes são geradas pelo app a partir dela.
     */
    private fun dropRepeatedInstallments(items: List<PluggyCandidate>): List<PluggyCandidate> {
        val firstByKey = mutableMapOf<String, PluggyCandidate>()
        items.filter { it.candidate.installment != null && it.invoice != null }
            .sortedBy { it.candidate.installment!!.number }
            .forEach { p ->
                val c = p.candidate
                val key = "${ImportHeuristics.normalize(c.rawMemo)}|${c.amount}|${c.installment!!.total}|${c.type}"
                firstByKey.putIfAbsent(key, p)
            }
        return items.map { p ->
            val c = p.candidate
            val inst = c.installment ?: return@map p
            val key = "${ImportHeuristics.normalize(c.rawMemo)}|${c.amount}|${inst.total}|${c.type}"
            val first = firstByKey[key] ?: return@map p
            if (first === p) return@map p
            val firstInst = first.candidate.installment!!
            val expected = first.invoice!!.plusMonths((inst.number - firstInst.number).toLong())
            if (inst.number > firstInst.number && expected == p.invoice) {
                p.copy(candidate = c.copy(selected = false, ignoredReason = "Parcela ${inst.label} já gerada pela ${firstInst.label}"))
            } else p
        }
    }

    // ---------- Categorias ----------

    /**
     * Traduz a categoria da Pluggy (em inglês) para o nome de uma categoria padrão do app.
     * Devolve null quando não há correspondência clara.
     */
    fun mapCategory(pluggyCategory: String?, outflow: Boolean): String? {
        val n = pluggyCategory?.let(::normalize) ?: return null
        // Cada termo precisa começar uma palavra; termos curtos (PIX, DOC, BAR) precisam ser a palavra inteira.
        fun has(vararg words: String) = words.any { w ->
            Regex("(^|[^A-Z])" + Regex.escape(w) + if (w.length <= 3) "($|[^A-Z])" else "").containsMatchIn(n)
        }
        return if (outflow) when {
            has("CREDIT CARD PAYMENT") -> "Pagamento de fatura"
            has("SAME PERSON") -> "Entre minhas contas"
            has("TRANSFER", "PIX", "TED", "DOC") -> "Transferência"
            has("RENT", "HOUSING", "ELECTRIC", "WATER", "GAS BILL", "CONDO", "UTILIT", "HOME") -> "Moradia"
            has("GROCER", "SUPERMARKET", "FOOD", "EATING", "RESTAURANT", "DELIVERY", "BAKER") -> "Alimentação"
            has("TRANSPORT", "TAXI", "RIDE", "GAS STATION", "FUEL", "PARKING", "TOLL", "PUBLIC TRANSPORT", "AUTOMOTIVE", "VEHICLE") -> "Transporte"
            has("HEALTH", "PHARMAC", "DRUGSTORE", "HOSPITAL", "DENTIST", "MEDICAL", "WELLNESS", "GYM", "FITNESS") -> "Saúde"
            has("STREAMING", "DIGITAL SERVICE", "SUBSCRIPTION", "TELECOM", "INTERNET", "MOBILE", "SOFTWARE") -> "Assinaturas"
            has("LEISURE", "ENTERTAINMENT", "TRAVEL", "TOURISM", "HOTEL", "AIRLINE", "GAMING", "CINEMA", "BAR") -> "Lazer"
            has("EDUCATION", "SCHOOL", "UNIVERSITY", "COURSE", "BOOK") -> "Educação"
            has("SHOPPING", "CLOTHING", "ELECTRONICS", "ONLINE", "RETAIL", "PET", "STORE") -> "Compras"
            else -> null
        } else when {
            has("SAME PERSON") -> "Entre minhas contas"
            has("SALARY", "WAGE", "PAYROLL", "INCOME") -> "Salário"
            has("REFUND", "CASHBACK", "REVERSAL", "CHARGEBACK") -> "Estorno"
            has("REIMBURSE") -> "Reembolso"
            has("TRANSFER", "PIX", "TED", "DOC") -> "Transferência"
            else -> null
        }
    }

    private fun normalize(s: String): String =
        Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").uppercase()
}
