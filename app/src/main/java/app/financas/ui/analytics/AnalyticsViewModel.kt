package app.financas.ui.analytics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.financas.data.FinanceRepository
import app.financas.data.Snapshot
import app.financas.data.chargeMonth
import app.financas.data.dues
import app.financas.domain.Dates
import app.financas.domain.Entry
import app.financas.domain.Grouping
import app.financas.domain.Money
import app.financas.domain.Reports
import app.financas.domain.TxType
import app.financas.domain.ofx.ImportHeuristics
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import java.time.LocalDate
import java.time.YearMonth

enum class AnalyticsGroup(val label: String) { CATEGORY("Categoria"), ACCOUNT("Conta"), CARD("Cartão"), PERSON("Pessoa") }

data class AnalyticsFilters(
    val annual: Boolean = false,
    val period: YearMonth = YearMonth.now(),
    val group: AnalyticsGroup = AnalyticsGroup.CATEGORY,
    val type: TxType = TxType.OUT,
)

data class AnalyticsRow(val name: String, val color: Int, val value: Long, val fraction: Float, val percent: Int, val deltaPercent: Int?)

data class BarMonth(val label: String, val income: Long, val expense: Long, val highlight: Boolean)

data class Insight(val kicker: String, val text: String, val tone: Int)

data class AnalyticsState(
    val filters: AnalyticsFilters,
    val periodLabel: String,
    val rows: List<AnalyticsRow>,
    val total: Long,
    val totalLabel: String,
    val deltaPercent: Int?,
    val average: Long,
    val averageLabel: String,
    val bars: List<BarMonth>,
    val insights: List<Insight>,
    val receivable: Long,
)

class AnalyticsViewModel(repository: FinanceRepository) : ViewModel() {
    private val filters = MutableStateFlow(AnalyticsFilters())

    val state: StateFlow<AnalyticsState?> = combine(repository.snapshot, filters) { s, f -> build(s, f) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun update(transform: (AnalyticsFilters) -> AnalyticsFilters) = filters.update(transform)
    fun shift(delta: Long) = filters.update { it.copy(period = if (it.annual) it.period.plusYears(delta) else it.period.plusMonths(delta)) }

    private fun periodEntries(s: Snapshot, f: AnalyticsFilters, period: YearMonth): List<Entry> =
        Reports.filter(s.entries, period.year, if (f.annual) null else period.monthValue)

    /** Valor por grupo (id → centavos) para o tipo escolhido. */
    private fun grouped(s: Snapshot, f: AnalyticsFilters, entries: List<Entry>): Map<Long?, Long> = when (f.group) {
        AnalyticsGroup.PERSON -> Reports.byPerson(entries).associate { it.key to (it.expense - it.income) }
        AnalyticsGroup.CATEGORY -> Reports.group(entries.filter { it.type == f.type }, Grouping.CATEGORY)
            .associate { it.key to if (f.type == TxType.OUT) it.expense else it.income }
        AnalyticsGroup.ACCOUNT -> Reports.group(entries.filter { it.type == f.type }, Grouping.ACCOUNT)
            .associate { it.key to if (f.type == TxType.OUT) it.expense else it.income }
        AnalyticsGroup.CARD -> Reports.group(entries, Grouping.CARD).associate { it.key to (it.expense - it.income) }
    }

    private fun build(s: Snapshot, f: AnalyticsFilters): AnalyticsState {
        val today = LocalDate.now()
        val prevPeriod = if (f.annual) f.period.minusYears(1) else f.period.minusMonths(1)
        val current = grouped(s, f, periodEntries(s, f, f.period)).filter { it.value > 0 }
        val previous = grouped(s, f, periodEntries(s, f, prevPeriod))
        val total = current.values.sum()
        val prevTotal = previous.values.filter { it > 0 }.sum()
        val max = current.values.maxOrNull() ?: 1L

        fun nameAndColor(key: Long?): Pair<String, Int> = when (f.group) {
            AnalyticsGroup.CATEGORY -> key?.let { s.categoryById[it] }?.let { it.name to it.color } ?: ("Sem categoria" to 0xFF98A2B3.toInt())
            AnalyticsGroup.ACCOUNT -> key?.let { s.accountById[it] }?.let { it.name to it.color } ?: ("Conta removida" to 0xFF98A2B3.toInt())
            AnalyticsGroup.CARD -> key?.let { s.cardById[it] }?.let { it.name to it.color } ?: ("Cartão removido" to 0xFF98A2B3.toInt())
            AnalyticsGroup.PERSON -> key?.let { s.personById[it] }?.let { it.name to it.color } ?: ("Pessoa removida" to 0xFF98A2B3.toInt())
        }

        val rows = current.entries.sortedByDescending { it.value }.map { (key, v) ->
            val (name, color) = nameAndColor(key)
            val prev = previous[key]
            AnalyticsRow(
                name, color, v, v.toFloat() / max, Reports.percent(v, total),
                if (prev != null && prev > 0) ((v - prev) * 100 / prev).toInt() else null,
            )
        }

        // Média diária (mês) ou mensal (ano).
        val (average, averageLabel) = if (f.annual) {
            val months = if (f.period.year == today.year) today.monthValue else 12
            (total / months) to "Média mensal"
        } else {
            val days = if (f.period == YearMonth.from(today)) today.dayOfMonth else f.period.lengthOfMonth()
            (total / days.coerceAtLeast(1)) to "Média diária"
        }

        // Barras: 6 meses até o período (mês) ou os 12 meses do ano.
        val barMonths = if (f.annual) (1..12).map { YearMonth.of(f.period.year, it) } else (5 downTo 0).map { f.period.minusMonths(it.toLong()) }
        val bars = barMonths.map { ym ->
            val e = Reports.filter(s.entries, ym.year, ym.monthValue)
            val t = Reports.totals(e)
            BarMonth(
                if (f.annual) Dates.MONTH_INITIALS[ym.monthValue - 1] else Dates.MONTHS_SHORT[ym.monthValue - 1].replaceFirstChar { it.uppercase() },
                t.income, t.expense, ym == YearMonth.from(today),
            )
        }

        val totalLabel = when (f.group) {
            AnalyticsGroup.PERSON, AnalyticsGroup.CARD -> "nos cartões"
            else -> if (f.type == TxType.OUT) "gasto" else "recebido"
        }

        val charge = s.chargeMonth(today)
        val receivable = s.dues(charge).filter { !s.isSettled(it.person.id, charge) }.sumOf { it.total }

        return AnalyticsState(
            filters = f,
            periodLabel = if (f.annual) f.period.year.toString() else Dates.monthChip(f.period),
            rows = rows,
            total = total,
            totalLabel = totalLabel,
            deltaPercent = if (prevTotal > 0) ((total - prevTotal) * 100 / prevTotal).toInt() else null,
            average = average,
            averageLabel = averageLabel,
            bars = bars,
            insights = insights(s, f, today),
            receivable = receivable,
        )
    }

    private fun insights(s: Snapshot, f: AnalyticsFilters, today: LocalDate): List<Insight> {
        val out = mutableListOf<Insight>()
        if (!f.annual) {
            // Categoria que mais subiu em relação à média dos 3 meses anteriores.
            val cur = Reports.filter(s.entries, f.period.year, f.period.monthValue).filter { it.type == TxType.OUT }
                .groupBy { it.categoryId }.mapValues { e -> e.value.sumOf { it.amount } }
            val avg = (1..3).flatMap { back ->
                val p = f.period.minusMonths(back.toLong())
                Reports.filter(s.entries, p.year, p.monthValue).filter { it.type == TxType.OUT }
            }.groupBy { it.categoryId }.mapValues { e -> e.value.sumOf { it.amount } / 3 }
            cur.filterKeys { it != null }.map { (k, v) -> k to v - (avg[k] ?: 0L) }
                .filter { (k, diff) -> diff > 5_000 && (avg[k] ?: 0L) > 0 }
                .maxByOrNull { it.second }
                ?.let { (k, diff) ->
                    val name = k?.let { s.categoryById[it]?.name } ?: return@let
                    out += Insight(name, "Você gastou ${Money.format(diff)} a mais que a média dos últimos 3 meses.", 0)
                }
            // Estabelecimento mais frequente no mês.
            s.ledger.filter { it.period == f.period && it.type == TxType.OUT && !it.ignored }
                .groupBy { ImportHeuristics.normalize(it.description).split(" ").take(2).joinToString(" ") }
                .filterKeys { it.length >= 3 }
                .maxByOrNull { it.value.size }
                ?.takeIf { it.value.size >= 3 }
                ?.let { (_, list) ->
                    out += Insight("Frequência", "${list.size} lançamentos em ${list.first().description}, somando ${Money.format(list.sumOf { it.amount })}.", 1)
                }
        }
        // Parcelas que caem nos próximos meses.
        val open = YearMonth.from(today)
        val committed = (1..6).map { open.plusMonths(it.toLong()) }.map { ym -> ym to s.cards.sumOf { s.invoiceTotal(it.id, ym) } }
        val first = committed.firstOrNull()?.second ?: 0L
        committed.drop(1).firstOrNull { first > 0 && it.second <= first / 2 }?.let { (ym, v) ->
            out += Insight("Parcelas", "Em ${Dates.MONTHS[ym.monthValue - 1]} as parcelas já lançadas caem para ${Money.format(v)}, menos da metade de ${Money.format(first)}.", 2)
        }
        if (out.isEmpty()) out += Insight("Dica", "Quanto mais lançamentos categorizados, melhores ficam as análises e as sugestões.", 3)
        return out
    }
}
