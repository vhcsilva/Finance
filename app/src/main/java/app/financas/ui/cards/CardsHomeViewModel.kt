package app.financas.ui.cards

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.financas.data.AccountEntity
import app.financas.data.CardEntity
import app.financas.data.FinanceRepository
import app.financas.data.InvoicePaymentEntity
import app.financas.data.InvoiceStatus
import app.financas.data.LedgerItem
import app.financas.data.LedgerKind
import app.financas.data.PersonEntity
import app.financas.data.Snapshot
import app.financas.domain.Billing
import app.financas.domain.TxType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

data class InvoiceTab(val invoice: YearMonth, val status: InvoiceStatus, val total: Long)

data class PersonShare(val person: PersonEntity, val amount: Long, val purchases: Int, val settled: Boolean)

data class CardSummary(val card: CardEntity, val defaultInvoice: YearMonth, val total: Long)

data class CardsState(
    val cards: List<CardSummary>,
    val selected: Int,
    val tabs: List<InvoiceTab>,
    val invoice: YearMonth?,
    val status: InvoiceStatus?,
    val total: Long,
    val closing: LocalDate?,
    val due: LocalDate?,
    val payment: InvoicePaymentEntity?,
    val people: List<PersonShare>,
    val purchases: List<LedgerItem>,
    val future: List<Pair<YearMonth, Long>>,
    val accounts: List<AccountEntity>,
    val meId: Long?,
)

class CardsHomeViewModel(private val repository: FinanceRepository) : ViewModel() {
    private val selection = MutableStateFlow<Pair<Int, YearMonth?>>(0 to null)

    val state: StateFlow<CardsState?> = combine(repository.snapshot, selection) { s, sel -> build(s, sel.first, sel.second) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun selectCard(i: Int) { selection.value = i to null }
    fun selectInvoice(ym: YearMonth) { selection.value = selection.value.first to ym }

    fun pay(card: CardEntity, invoice: YearMonth, amount: Long, accountId: Long?) = viewModelScope.launch {
        repository.payInvoice(card, invoice, amount, accountId, LocalDate.now())
    }

    fun unpay(card: CardEntity, invoice: YearMonth) = viewModelScope.launch { repository.unpayInvoice(card.id, invoice) }

    fun setSettled(personId: Long, invoice: YearMonth, settled: Boolean) = viewModelScope.launch {
        repository.setSettled(personId, invoice, settled)
    }

    private fun defaultInvoice(s: Snapshot, card: CardEntity, today: LocalDate): YearMonth {
        val open = Billing.invoiceFor(today, card.closingDay)
        val prev = open.minusMonths(1)
        val st = s.invoiceStatus(card, prev, today)
        return if ((st == InvoiceStatus.CLOSED || st == InvoiceStatus.OVERDUE) && s.invoiceTotal(card.id, prev) > 0) prev else open
    }

    private fun build(s: Snapshot, selectedIndex: Int, chosen: YearMonth?): CardsState {
        val today = LocalDate.now()
        val summaries = s.cards.map { c ->
            val inv = defaultInvoice(s, c, today)
            CardSummary(c, inv, s.invoiceTotal(c.id, inv))
        }
        val idx = selectedIndex.coerceIn(0, (summaries.size - 1).coerceAtLeast(0))
        val card = summaries.getOrNull(idx)?.card
        if (card == null) {
            return CardsState(emptyList(), 0, emptyList(), null, null, 0, null, null, null, emptyList(), emptyList(), emptyList(), s.accounts, s.me?.id)
        }
        val open = Billing.invoiceFor(today, card.closingDay)
        val invoice = chosen ?: summaries[idx].defaultInvoice
        val tabs = (-6..3).map { open.plusMonths(it.toLong()) }
            .map { InvoiceTab(it, s.invoiceStatus(card, it, today), s.invoiceTotal(card.id, it)) }
            .filter { it.total != 0L || it.invoice == open || it.invoice == invoice }

        // Parte de cada pessoa nesta fatura.
        val perPerson = mutableMapOf<Long, Long>()
        val perPersonCount = mutableMapOf<Long, MutableSet<Long>>()
        s.installments.filter { it.cardId == card.id && it.invoice == invoice }.forEach { inst ->
            val p = s.purchaseById[inst.purchaseId] ?: return@forEach
            val sign = if (p.type == TxType.IN) -1 else 1
            s.sharesFor(p.id, inst.amount).forEach { (person, v) ->
                perPerson[person] = (perPerson[person] ?: 0L) + sign * v
                perPersonCount.getOrPut(person) { mutableSetOf() } += p.id
            }
        }
        val people = perPerson.mapNotNull { (id, v) ->
            val person = s.personById[id] ?: return@mapNotNull null
            PersonShare(person, v, perPersonCount[id]?.size ?: 0, s.isSettled(id, invoice))
        }.sortedWith(compareByDescending<PersonShare> { it.person.isMe }.thenByDescending { it.amount })

        val purchases = s.ledger.filter { it.kind == LedgerKind.CARD && it.sourceId == card.id && it.period == invoice }
        val future = (1..6).map { open.plusMonths(it.toLong()) }.map { it to s.invoiceTotal(card.id, it) }

        return CardsState(
            cards = summaries,
            selected = idx,
            tabs = tabs,
            invoice = invoice,
            status = s.invoiceStatus(card, invoice, today),
            total = s.invoiceTotal(card.id, invoice),
            closing = Billing.closingDate(invoice, card.closingDay),
            due = Billing.dueDate(invoice, card.closingDay, card.dueDay),
            payment = s.invoicePayment(card.id, invoice),
            people = people,
            purchases = purchases,
            future = future,
            accounts = s.accounts,
            meId = s.me?.id,
        )
    }
}
