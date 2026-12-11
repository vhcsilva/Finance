package app.financas.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.financas.AppContainer
import app.financas.data.AccountEntity
import app.financas.data.CardEntity
import app.financas.data.InvoiceStatus
import app.financas.data.MonthOverview
import app.financas.data.Snapshot
import app.financas.data.UpcomingPayment
import app.financas.data.chargeMonth
import app.financas.data.dues
import app.financas.data.overview
import app.financas.data.upcoming
import app.financas.domain.Billing
import app.financas.domain.Reports
import app.financas.domain.TxType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

enum class AlertKind { INVOICE, UNCATEGORIZED, RECEIVABLE, BACKUP, SETUP }

data class HomeAlert(val kind: AlertKind, val title: String, val amount: Long?, val subtitle: String, val urgent: Boolean = false)

data class CategorySlice(val name: String, val color: Int, val amount: Long, val percent: Int, val deltaPercent: Int?)

data class CardInvoice(
    val card: CardEntity,
    val invoice: YearMonth,
    val total: Long,
    val status: InvoiceStatus,
    val cycle: Float,
    val due: LocalDate,
    val closing: LocalDate,
    val purchases: Int,
)

data class HomeState(
    val month: YearMonth,
    val isCurrentMonth: Boolean,
    val daysLeft: Int,
    val overview: MonthOverview,
    val balance: Long,
    val alerts: List<HomeAlert>,
    val categories: List<CategorySlice>,
    val spentTotal: Long,
    val cards: List<CardInvoice>,
    val upcoming: List<UpcomingPayment>,
    val accounts: List<Pair<AccountEntity, Long>>,
    val meName: String,
    val isEmpty: Boolean,
)

class HomeViewModel(private val container: AppContainer) : ViewModel() {
    private val month = MutableStateFlow(YearMonth.now())

    val state: StateFlow<HomeState?> = combine(container.repository.snapshot, month, container.prefs.lastBackup) { s, m, backup ->
        build(s, m, backup)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Integração Pluggy pronta para sincronizar. */
    val pluggyReady: StateFlow<Boolean> = container.pluggy.settings
        .map { it.configured && it.items.isNotEmpty() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    fun setMonth(ym: YearMonth) { month.value = ym }
    fun toggleHidden() = container.prefs.toggleHidden()

    private fun build(s: Snapshot, m: YearMonth, lastBackup: LocalDate?): HomeState {
        val today = LocalDate.now()
        val current = YearMonth.from(today)
        val ov = s.overview(m)

        // Gastos por categoria no mês, com variação em relação ao mês anterior.
        val outEntries = Reports.filter(s.entries, m.year, m.monthValue).filter { it.type == TxType.OUT }
        val prevEntries = m.minusMonths(1).let { p -> Reports.filter(s.entries, p.year, p.monthValue).filter { it.type == TxType.OUT } }
        val prevByCat = prevEntries.groupBy { it.categoryId }.mapValues { e -> e.value.sumOf { it.amount } }
        val byCat = outEntries.groupBy { it.categoryId }.map { (cat, list) -> cat to list.sumOf { it.amount } }.sortedByDescending { it.second }
        val spentTotal = byCat.sumOf { it.second }
        val top = byCat.take(4)
        val rest = byCat.drop(4).sumOf { it.second }
        val slices = top.map { (catId, amount) ->
            val cat = catId?.let { s.categoryById[it] }
            val prev = prevByCat[catId]
            CategorySlice(
                name = cat?.name ?: "Sem categoria",
                color = cat?.color ?: 0xFF98A2B3.toInt(),
                amount = amount,
                percent = Reports.percent(amount, spentTotal),
                deltaPercent = if (prev != null && prev > 0) ((amount - prev) * 100 / prev).toInt() else null,
            )
        } + if (rest > 0) listOf(CategorySlice("Outras", 0xFF98A2B3.toInt(), rest, Reports.percent(rest, spentTotal), null)) else emptyList()

        // Faturas: a fechada ainda não paga, se houver; senão a aberta.
        val cards = s.cards.map { card ->
            val open = Billing.invoiceFor(today, card.closingDay)
            val prev = open.minusMonths(1)
            val prevStatus = s.invoiceStatus(card, prev, today)
            val inv = if ((prevStatus == InvoiceStatus.CLOSED || prevStatus == InvoiceStatus.OVERDUE) && s.invoiceTotal(card.id, prev) > 0) prev else open
            val closing = Billing.closingDate(inv, card.closingDay)
            val prevClosing = Billing.closingDate(inv.minusMonths(1), card.closingDay)
            val cycleDays = ChronoUnit.DAYS.between(prevClosing, closing).coerceAtLeast(1)
            val elapsed = ChronoUnit.DAYS.between(prevClosing, today).coerceIn(0, cycleDays)
            CardInvoice(
                card = card, invoice = inv, total = s.invoiceTotal(card.id, inv), status = s.invoiceStatus(card, inv, today),
                cycle = elapsed.toFloat() / cycleDays, due = Billing.dueDate(inv, card.closingDay, card.dueDay), closing = closing,
                purchases = s.installments.count { it.cardId == card.id && it.invoice == inv },
            )
        }

        val upcoming = s.upcoming(today, 7)

        // Alertas acionáveis.
        val alerts = mutableListOf<HomeAlert>()
        if (s.accounts.isEmpty() && s.cards.isEmpty()) {
            alerts += HomeAlert(AlertKind.SETUP, "Cadastre suas contas e cartões", null, "Leva um minuto")
        }
        upcoming.filter { it.cardId != null }.minByOrNull { it.date }?.let { u ->
            val days = ChronoUnit.DAYS.between(today, u.date)
            val whenText = when {
                days < 0 -> "venceu em ${app.financas.domain.Dates.dayMonth(u.date)}"
                days == 0L -> "vence hoje"
                days == 1L -> "vence amanhã"
                else -> "vence em $days dias"
            }
            alerts += HomeAlert(AlertKind.INVOICE, "${u.name} $whenText", u.amount, "pagar até ${app.financas.domain.Dates.dayMonth(u.date)}", urgent = days <= 3)
        }
        val uncategorized = s.ledger.count { it.period == current && it.category == null }
        if (uncategorized > 0) {
            alerts += HomeAlert(AlertKind.UNCATEGORIZED, "$uncategorized lançamento${if (uncategorized == 1) "" else "s"} sem categoria", null, "Toque para revisar")
        }
        val charge = s.chargeMonth(today)
        s.dues(charge).filter { !s.isSettled(it.person.id, charge) && it.total > 0 }.firstOrNull()?.let { d ->
            alerts += HomeAlert(AlertKind.RECEIVABLE, "${d.person.name} te deve", d.total, "Faturas de ${app.financas.domain.Dates.MONTHS[charge.monthValue - 1]}")
        }
        val hasData = s.transactions.isNotEmpty() || s.purchases.isNotEmpty()
        val backupDays = lastBackup?.let { ChronoUnit.DAYS.between(it, today) }
        if (hasData && (backupDays == null || backupDays > 14)) {
            alerts += HomeAlert(AlertKind.BACKUP, "Faça um backup", null, if (backupDays == null) "Você ainda não fez nenhum" else "O último foi há $backupDays dias")
        }

        return HomeState(
            month = m,
            isCurrentMonth = m == current,
            daysLeft = if (m == current) (m.lengthOfMonth() - today.dayOfMonth) else 0,
            overview = ov,
            balance = s.totalBalance,
            alerts = alerts,
            categories = slices,
            spentTotal = spentTotal,
            cards = cards,
            upcoming = upcoming,
            accounts = s.accounts.map { it to s.accountBalance(it.id) },
            meName = s.me?.name?.takeIf { it != "Eu" } ?: "",
            isEmpty = s.accounts.isEmpty() && s.cards.isEmpty(),
        )
    }
}
