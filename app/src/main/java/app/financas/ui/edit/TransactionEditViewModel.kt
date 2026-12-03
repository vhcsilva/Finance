package app.financas.ui.edit

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.financas.data.AccountTransactionEntity
import app.financas.data.CardPurchaseEntity
import app.financas.data.FinanceRepository
import app.financas.data.RecurringEntity
import app.financas.data.Snapshot
import app.financas.domain.Billing
import app.financas.domain.Dates
import app.financas.domain.Frequency
import app.financas.domain.Money
import app.financas.domain.TxType
import app.financas.domain.ofx.HistoryItem
import app.financas.domain.ofx.ImportHeuristics
import app.financas.ui.navigation.Routes
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

enum class EditMode(val label: String) { EXPENSE("Despesa"), INCOME("Receita"), CARD("Cartão"), TRANSFER("Transf.") }

data class SplitRow(val personId: Long, val selected: Boolean, val shareText: String)

data class EditForm(
    val loaded: Boolean = false,
    val mode: EditMode = EditMode.EXPENSE,
    val editingId: Long? = null,
    /** Só no cartão: estorno/crédito em vez de compra. */
    val refund: Boolean = false,
    val cents: Long = 0,
    val description: String = "",
    val date: LocalDate = LocalDate.now(),
    val notes: String = "",
    val accountId: Long? = null,
    val toAccountId: Long? = null,
    val cardId: Long? = null,
    val categoryId: Long? = null,
    val installments: Int = 1,
    val firstInstallment: Int = 1,
    val firstInvoice: YearMonth? = null,
    val splits: List<SplitRow> = emptyList(),
    val customShares: Boolean = false,
    val repeat: Frequency? = null,
    val fitId: String? = null,
    val importedMemo: String? = null,
    val error: String? = null,
    val message: String? = null,
    val finished: Boolean = false,
)

data class Suggestion(val description: String, val categoryId: Long?)

data class EditUi(val form: EditForm, val data: Snapshot) {
    val isEditing: Boolean get() = form.editingId != null
    val type: TxType
        get() = when (form.mode) {
            EditMode.INCOME -> TxType.IN
            EditMode.CARD -> if (form.refund) TxType.IN else TxType.OUT
            else -> TxType.OUT
        }
    val categories get() = data.categories.filter { it.type == type && !(form.mode != EditMode.TRANSFER && it.ignoreInReports && it.name != "Pagamento de fatura") }

    val installmentHint: String?
        get() {
            val card = form.cardId?.let { data.cardById[it] } ?: return null
            val invoice = if (form.firstInstallment > 1 && form.firstInvoice != null) form.firstInvoice
            else Billing.invoiceFor(form.date, card.closingDay)
            val per = if (form.cents > 0) Money.splitEven(form.cents, form.installments).first() else 0L
            val head = if (form.installments > 1) "${form.installments}× de ${Money.format(per)} · " else ""
            return head + "1ª na fatura de ${Dates.monthShortYear(invoice)}"
        }

    val peopleLabel: String
        get() = form.splits.filter { it.selected }.mapNotNull { data.personById[it.personId]?.name }.joinToString(" + ").ifEmpty { "Ninguém" }

    val sharesSum: Long get() = form.splits.filter { it.selected }.sumOf { Money.parse(it.shareText) ?: 0L }

    /** Sugestão pelo histórico enquanto o usuário digita a descrição. */
    val suggestion: Suggestion?
        get() {
            val typed = ImportHeuristics.normalize(form.description)
            if (typed.length < 3 || isEditing) return null
            val hit: HistoryItem = data.history
                .filter { it.normalized.startsWith(typed) || it.normalized.contains(" $typed") }
                .maxByOrNull { it.date } ?: return null
            if (hit.description.equals(form.description.trim(), ignoreCase = true) && hit.categoryId == form.categoryId) return null
            val cat = hit.categoryId?.takeIf { id -> data.categoryById[id]?.type == type }
            return Suggestion(hit.description, cat)
        }
}

class TransactionEditViewModel(
    private val repository: FinanceRepository,
    handle: SavedStateHandle,
) : ViewModel() {

    private val form = MutableStateFlow(EditForm())

    val ui: StateFlow<EditUi?> = combine(form, repository.snapshot) { f, s -> EditUi(f, s) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        val mode = when (handle.get<String>("mode")) {
            Routes.MODE_CARD -> EditMode.CARD
            Routes.MODE_INCOME -> EditMode.INCOME
            Routes.MODE_TRANSFER -> EditMode.TRANSFER
            else -> EditMode.EXPENSE
        }
        val id = handle.get<Long>("id") ?: -1L
        val recurringId = handle.get<Long>("recurringId") ?: -1L
        viewModelScope.launch { load(mode, id, recurringId) }
    }

    private suspend fun load(mode: EditMode, id: Long, recurringId: Long) {
        val s = repository.snapshot.first()
        var f = EditForm(
            loaded = true,
            mode = mode,
            accountId = s.accounts.firstOrNull()?.id,
            toAccountId = s.accounts.getOrNull(1)?.id,
            cardId = s.cards.firstOrNull()?.id,
            splits = defaultSplits(s),
        )
        if (id > 0 && mode != EditMode.CARD) {
            repository.accountTransaction(id)?.let { t ->
                f = f.copy(
                    editingId = t.id, mode = if (t.type == TxType.IN) EditMode.INCOME else EditMode.EXPENSE,
                    cents = t.amount, description = t.description, date = t.date, notes = t.notes.orEmpty(),
                    accountId = t.accountId, categoryId = t.categoryId, fitId = t.fitId, importedMemo = t.importedMemo,
                )
            }
        } else if (id > 0) {
            repository.purchase(id)?.let { p ->
                val splits = repository.splitsOf(p.id).associate { it.personId to it.share }
                f = f.copy(
                    editingId = p.id, refund = p.type == TxType.IN, cents = p.totalAmount, description = p.description,
                    date = p.date, cardId = p.cardId, categoryId = p.categoryId, installments = p.installments,
                    firstInstallment = p.firstInstallment, firstInvoice = p.firstInvoice, fitId = p.fitId,
                    importedMemo = p.importedMemo, customShares = splits.isNotEmpty(),
                    splits = if (splits.isEmpty()) defaultSplits(s) else s.people.map { person ->
                        val share = splits[person.id]
                        SplitRow(person.id, share != null, share?.let(Money::plain).orEmpty())
                    },
                )
            }
        } else if (recurringId > 0) {
            repository.recurring(recurringId)?.let { r ->
                f = f.copy(
                    mode = if (r.type == TxType.IN) EditMode.INCOME else EditMode.EXPENSE,
                    cents = r.amount, description = r.name, categoryId = r.categoryId,
                )
            }
        }
        form.value = recalcShares(f)
    }

    private fun defaultSplits(s: Snapshot): List<SplitRow> = s.people.map { SplitRow(it.id, it.isMe, "") }

    // ---- Edição ----
    fun setMode(mode: EditMode) = edit {
        if (it.mode == mode) it else it.copy(mode = mode, categoryId = null, refund = false, repeat = if (mode == EditMode.CARD || mode == EditMode.TRANSFER) null else it.repeat)
    }
    fun setRefund(v: Boolean) = edit { it.copy(refund = v, categoryId = null) }
    fun key(k: String) = edit { f ->
        val digits = f.cents.toString().let { if (f.cents == 0L) "" else it }
        val next = when (k) {
            "del" -> digits.dropLast(1)
            "00" -> digits + "00"
            else -> digits + k
        }.take(10)
        recalcShares(f.copy(cents = next.toLongOrNull() ?: 0L))
    }
    fun setDescription(text: String) = edit { it.copy(description = text) }
    fun applySuggestion(sg: Suggestion) = edit { it.copy(description = sg.description, categoryId = sg.categoryId ?: it.categoryId) }
    fun setDate(date: LocalDate) = edit { it.copy(date = date) }
    fun setNotes(text: String) = edit { it.copy(notes = text) }
    fun setAccount(id: Long) = edit { it.copy(accountId = id, toAccountId = if (it.toAccountId == id) null else it.toAccountId) }
    fun setToAccount(id: Long) = edit { it.copy(toAccountId = id) }
    fun setCard(id: Long) = edit { it.copy(cardId = id) }
    fun setCategory(id: Long?) = edit { it.copy(categoryId = id) }
    fun setRepeat(freq: Frequency?) = edit { it.copy(repeat = freq) }
    fun setInstallments(n: Int) = edit { recalcShares(it.copy(installments = n.coerceIn(maxOf(1, it.firstInstallment), 72))) }
    fun togglePerson(personId: Long) = edit { f ->
        recalcShares(f.copy(splits = f.splits.map { if (it.personId == personId) it.copy(selected = !it.selected) else it }), force = true)
    }
    fun setShare(personId: Long, text: String) = edit { f ->
        f.copy(customShares = true, splits = f.splits.map { if (it.personId == personId) it.copy(shareText = text) else it })
    }
    fun splitEvenly() = edit { recalcShares(it.copy(customShares = false), force = true) }
    fun consumeMessage() = form.update { it.copy(message = null) }

    private fun edit(transform: (EditForm) -> EditForm) = form.update { transform(it).copy(error = null) }

    private fun recalcShares(f: EditForm, force: Boolean = false): EditForm {
        if (f.customShares && !force) return f
        val selected = f.splits.filter { it.selected }
        if (f.cents <= 0 || selected.isEmpty()) return f.copy(customShares = false, splits = f.splits.map { it.copy(shareText = "") })
        val parts = Money.splitEven(f.cents, selected.size)
        var i = 0
        return f.copy(
            customShares = false,
            splits = f.splits.map { if (it.selected) it.copy(shareText = Money.plain(parts[i++])) else it.copy(shareText = "") },
        )
    }

    // ---- Salvar / excluir ----
    fun save(andNew: Boolean) {
        val f = form.value
        val amount = f.cents
        val error = when {
            amount <= 0 -> "Digite o valor."
            f.mode != EditMode.TRANSFER && f.description.isBlank() -> "Informe a descrição."
            (f.mode == EditMode.EXPENSE || f.mode == EditMode.INCOME) && f.accountId == null -> "Cadastre uma conta antes de lançar."
            f.mode == EditMode.TRANSFER && (f.accountId == null || f.toAccountId == null) -> "Escolha as duas contas."
            f.mode == EditMode.TRANSFER && f.accountId == f.toAccountId -> "Escolha contas diferentes."
            f.mode == EditMode.CARD && f.cardId == null -> "Cadastre um cartão antes de lançar."
            f.mode == EditMode.CARD && f.splits.none { it.selected } -> "Escolha quem vai pagar."
            f.mode == EditMode.CARD && f.customShares && f.splits.filter { it.selected }.sumOf { Money.parse(it.shareText) ?: 0 } != amount ->
                "A soma das partes precisa ser ${Money.format(amount)}."
            else -> null
        }
        if (error != null) {
            form.update { it.copy(error = error) }
            return
        }
        viewModelScope.launch {
            when (f.mode) {
                EditMode.EXPENSE, EditMode.INCOME -> {
                    val type = if (f.mode == EditMode.INCOME) TxType.IN else TxType.OUT
                    repository.saveAccountTransaction(
                        AccountTransactionEntity(
                            id = f.editingId ?: 0, accountId = f.accountId!!, description = f.description.trim(),
                            amount = amount, type = type, date = f.date, categoryId = f.categoryId,
                            notes = f.notes.trim().ifEmpty { null }, fitId = f.fitId, importedMemo = f.importedMemo,
                        )
                    )
                    if (f.repeat != null && f.editingId == null) {
                        repository.saveRecurring(
                            RecurringEntity(
                                name = f.description.trim(), amount = amount, frequency = f.repeat, anchorDate = f.date,
                                categoryId = f.categoryId, type = type,
                            )
                        )
                    }
                }
                EditMode.TRANSFER -> repository.transfer(
                    f.accountId!!, f.toAccountId!!, amount, f.date, f.description.trim().ifEmpty { "Transferência entre contas" },
                )
                EditMode.CARD -> {
                    val shares = f.splits.filter { it.selected }.associate { it.personId to (Money.parse(it.shareText) ?: 0L) }
                    repository.savePurchase(
                        CardPurchaseEntity(
                            id = f.editingId ?: 0, cardId = f.cardId!!, description = f.description.trim(),
                            totalAmount = amount, type = if (f.refund) TxType.IN else TxType.OUT, date = f.date,
                            installments = f.installments, firstInstallment = f.firstInstallment,
                            firstInvoice = f.firstInvoice ?: YearMonth.from(f.date),
                            categoryId = f.categoryId, fitId = f.fitId, importedMemo = f.importedMemo,
                        ),
                        shares,
                    )
                }
            }
            if (andNew) {
                val s = repository.snapshot.first()
                form.value = EditForm(
                    loaded = true, mode = f.mode, date = f.date, accountId = f.accountId, toAccountId = f.toAccountId,
                    cardId = f.cardId, splits = defaultSplits(s), message = "Lançamento salvo",
                )
            } else {
                form.update { it.copy(finished = true) }
            }
        }
    }

    fun delete() {
        val f = form.value
        val id = f.editingId ?: return
        viewModelScope.launch {
            if (f.mode == EditMode.CARD) repository.deletePurchase(id) else repository.deleteAccountTransaction(id)
            form.update { it.copy(finished = true) }
        }
    }
}
