package app.financas.ui.transactions

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.financas.data.CategoryEntity
import app.financas.data.FinanceRepository
import app.financas.data.LedgerItem
import app.financas.data.LedgerKind
import app.financas.data.PersonEntity
import app.financas.data.Snapshot
import app.financas.domain.Dates
import app.financas.domain.TxType
import app.financas.domain.ofx.ImportHeuristics
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

enum class QuickFilter { ALL, ACCOUNTS, CARDS, UNCATEGORIZED }

data class TxFilters(
    val month: YearMonth = YearMonth.now(),
    val quick: QuickFilter = QuickFilter.ALL,
    val categoryId: Long? = null,
    val personId: Long? = null,
    val query: String = "",
)

data class DayGroup(val date: LocalDate, val heading: String, val total: Long, val items: List<LedgerItem>)

data class TransactionsState(
    val filters: TxFilters,
    val months: List<YearMonth>,
    val groups: List<DayGroup>,
    val income: Long,
    val expense: Long,
    val uncategorizedCount: Int,
    val categories: List<CategoryEntity>,
    val people: List<PersonEntity>,
    val hasAnyData: Boolean,
)

class TransactionsViewModel(private val repository: FinanceRepository, handle: SavedStateHandle) : ViewModel() {
    private val filters = MutableStateFlow(
        TxFilters(quick = if (handle.get<String>("filter") == "uncategorized") QuickFilter.UNCATEGORIZED else QuickFilter.ALL)
    )

    val state: StateFlow<TransactionsState?> = combine(repository.snapshot, filters) { s, f -> build(s, f) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun update(transform: (TxFilters) -> TxFilters) = filters.update(transform)

    fun delete(item: LedgerItem) = viewModelScope.launch {
        if (item.kind == LedgerKind.ACCOUNT) repository.deleteAccountTransaction(item.refId) else repository.deletePurchase(item.refId)
    }

    fun setCategory(item: LedgerItem, categoryId: Long?) = viewModelScope.launch {
        if (item.kind == LedgerKind.ACCOUNT) repository.setTransactionCategory(item.refId, categoryId)
        else repository.setPurchaseCategory(item.refId, categoryId)
    }

    private fun build(s: Snapshot, f: TxFilters): TransactionsState {
        val today = LocalDate.now()
        val q = ImportHeuristics.normalize(f.query)
        val inMonth = s.ledger.filter { it.period == f.month }
        val items = inMonth.filter { item ->
            when (f.quick) {
                QuickFilter.ALL -> true
                QuickFilter.ACCOUNTS -> item.kind == LedgerKind.ACCOUNT
                QuickFilter.CARDS -> item.kind == LedgerKind.CARD
                QuickFilter.UNCATEGORIZED -> item.category == null
            } &&
                (f.categoryId == null || item.category?.id == f.categoryId) &&
                (f.personId == null || f.personId in item.personIds) &&
                (q.isEmpty() || ImportHeuristics.normalize(item.description).contains(q) ||
                    item.category?.name?.let { ImportHeuristics.normalize(it).contains(q) } == true ||
                    app.financas.domain.Money.plain(item.amount).contains(f.query.trim()))
        }
        val counted = items.filterNot { it.ignored }
        val groups = items.groupBy { it.date }.entries.sortedByDescending { it.key }.map { (date, list) ->
            DayGroup(
                date = date,
                heading = Dates.dayHeading(date, today),
                total = list.filterNot { it.ignored }.sumOf { if (it.type == TxType.IN) it.amount else -it.amount },
                items = list,
            )
        }
        val current = YearMonth.from(today)
        return TransactionsState(
            filters = f,
            months = (-12..3).map { current.plusMonths(it.toLong()) },
            groups = groups,
            income = counted.filter { it.type == TxType.IN }.sumOf { it.amount },
            expense = counted.filter { it.type == TxType.OUT }.sumOf { it.amount },
            uncategorizedCount = inMonth.count { it.category == null },
            categories = s.categories,
            people = s.people,
            hasAnyData = s.ledger.isNotEmpty(),
        )
    }
}
