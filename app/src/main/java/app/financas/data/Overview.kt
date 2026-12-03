package app.financas.data

import app.financas.domain.AnnualSummary
import app.financas.domain.Billing
import app.financas.domain.MonthSummary
import app.financas.domain.Recurrence
import app.financas.domain.RecurringSource
import app.financas.domain.TxType
import app.financas.domain.ofx.ImportHeuristics
import java.time.LocalDate
import java.time.YearMonth

/** Um pagamento que vem aí: fatura de cartão ou conta recorrente. */
data class UpcomingPayment(
    val date: LocalDate,
    val name: String,
    val detail: String,
    val amount: Long,
    val cardId: Long? = null,
    val invoice: YearMonth? = null,
    val recurringId: Long? = null,
    val overdue: Boolean = false,
)

/** Visão do mês para a tela inicial. */
data class MonthOverview(
    val summary: MonthSummary,
    /** Já gasto: saídas da conta + recorrentes lançadas. */
    val spent: Long,
    /** Ainda a pagar: faturas do mês + recorrentes previstas. */
    val toPay: Long,
) {
    val income: Long get() = summary.income
    val left: Long get() = summary.net
}

data class PersonDue(val person: PersonEntity, val invoice: YearMonth, val byCard: List<Pair<CardEntity, Long>>, val count: Int) {
    val total: Long get() = byCard.sumOf { it.second }
}

fun Snapshot.monthSummary(ym: YearMonth): MonthSummary = AnnualSummary.month(ym, described, recurringDefs, me?.id)

fun Snapshot.overview(ym: YearMonth): MonthOverview {
    val m = monthSummary(ym)
    val launched = m.recurring.filter { it.source == RecurringSource.LAUNCHED }.sumOf { it.amount }
    val projected = m.recurring.filter { it.source == RecurringSource.PROJECTED }.sumOf { it.amount }
    return MonthOverview(m, spent = m.otherExpense + launched, toPay = m.cardsTotal + projected)
}

/** Faturas a vencer (e vencidas sem pagamento) e recorrentes nos próximos [days] dias. */
fun Snapshot.upcoming(today: LocalDate, days: Long): List<UpcomingPayment> {
    val end = today.plusDays(days)
    val out = mutableListOf<UpcomingPayment>()
    cards.forEach { card ->
        val open = Billing.invoiceFor(today, card.closingDay)
        listOf(open.minusMonths(2), open.minusMonths(1), open).forEach { inv ->
            val total = invoiceTotal(card.id, inv)
            if (total <= 0) return@forEach
            val status = invoiceStatus(card, inv, today)
            val due = Billing.dueDate(inv, card.closingDay, card.dueDay)
            val include = status == InvoiceStatus.OVERDUE || (status == InvoiceStatus.CLOSED && !due.isAfter(end))
            if (include) {
                out += UpcomingPayment(
                    date = due, name = "Fatura ${card.name}",
                    detail = if (status == InvoiceStatus.OVERDUE) "Cartão · vencida" else "Cartão · fechada",
                    amount = total, cardId = card.id, invoice = inv, overdue = status == InvoiceStatus.OVERDUE,
                )
            }
        }
    }
    recurring.filter { it.type == TxType.OUT }.forEach { r ->
        val next = Recurrence.next(r.anchorDate, r.frequency, today)
        if (next.isAfter(end)) return@forEach
        val norm = ImportHeuristics.normalize(r.name)
        val launched = transactions.any {
            it.type == TxType.OUT && YearMonth.from(it.date) == YearMonth.from(next) &&
                !it.date.isBefore(next.minusDays(7)) && AnnualSummary.sameName(ImportHeuristics.normalize(it.description), norm)
        }
        if (!launched) {
            out += UpcomingPayment(next, r.name, "Recorrente " + Recurrence.label(r.frequency).lowercase(), r.amount, recurringId = r.id)
        }
    }
    return out.sortedBy { it.date }
}

/** O que cada pessoa (exceto "Eu") deve nas faturas de [invoice]. */
fun Snapshot.dues(invoice: YearMonth): List<PersonDue> {
    val meId = me?.id
    val byPerson = mutableMapOf<Long, MutableMap<Long, Long>>()
    val counts = mutableMapOf<Long, MutableSet<Long>>()
    installments.filter { it.invoice == invoice }.forEach { inst ->
        val p = purchaseById[inst.purchaseId] ?: return@forEach
        if (isIgnored(p.categoryId)) return@forEach
        val sign = if (p.type == TxType.IN) -1 else 1
        sharesFor(p.id, inst.amount).forEach { (personId, v) ->
            if (personId == meId) return@forEach
            val m = byPerson.getOrPut(personId) { mutableMapOf() }
            m[inst.cardId] = (m[inst.cardId] ?: 0L) + sign * v
            counts.getOrPut(personId) { mutableSetOf() } += p.id
        }
    }
    return byPerson.mapNotNull { (personId, m) ->
        val person = personById[personId] ?: return@mapNotNull null
        val list = m.mapNotNull { (cardId, v) -> cardById[cardId]?.let { it to v } }.filter { it.second != 0L }
        if (list.isEmpty()) null else PersonDue(person, invoice, list.sortedByDescending { it.second }, counts[personId]?.size ?: 0)
    }.sortedByDescending { it.total }
}

/** Mês das faturas mais relevante para cobrar: o das faturas fechadas mais recentes. */
fun Snapshot.chargeMonth(today: LocalDate): YearMonth {
    val closed = cards.map { Billing.invoiceFor(today, it.closingDay).minusMonths(1) }
    return closed.maxOrNull() ?: YearMonth.from(today)
}
