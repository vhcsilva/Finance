package app.financas.ui.receivable

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import app.financas.data.FinanceRepository
import app.financas.data.PersonDue
import app.financas.data.chargeMonth
import app.financas.data.dues
import app.financas.domain.Dates
import app.financas.ui.appViewModelFactory
import app.financas.ui.components.Avatar
import app.financas.ui.components.Block
import app.financas.ui.components.Segmented
import app.financas.ui.components.SectionTitle
import app.financas.ui.components.chargeMessage
import app.financas.ui.components.lift
import app.financas.ui.components.money
import app.financas.ui.components.shareText
import app.financas.ui.theme.C
import app.financas.ui.theme.NumberStyle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

data class DueItem(val due: PersonDue, val settled: Boolean)

data class ReceivableState(
    val month: YearMonth,
    val items: List<DueItem>,
    val pendingTotal: Long,
    val history: List<DueItem>,
)

class ReceivableViewModel(private val repository: FinanceRepository) : ViewModel() {
    private val month = MutableStateFlow<YearMonth?>(null)

    val state: StateFlow<ReceivableState?> = combine(repository.snapshot, month) { s, chosen ->
        val m = chosen ?: s.chargeMonth(LocalDate.now())
        val items = s.dues(m).map { DueItem(it, s.isSettled(it.person.id, m)) }
        val history = (1..6).flatMap { back ->
            val p = m.minusMonths(back.toLong())
            s.dues(p).filter { s.isSettled(it.person.id, p) }.map { DueItem(it, true) }
        }
        ReceivableState(m, items, items.filter { !it.settled }.sumOf { it.due.total }, history)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun shift(delta: Long) { month.value = (state.value?.month ?: YearMonth.now()).plusMonths(delta) }

    fun setSettled(personId: Long, invoice: YearMonth, settled: Boolean) = viewModelScope.launch {
        repository.setSettled(personId, invoice, settled)
    }
}

@Composable
fun ReceivableScreen(onBack: () -> Unit) {
    val vm: ReceivableViewModel = viewModel(factory = appViewModelFactory { repo, _ -> ReceivableViewModel(repo) })
    val state by vm.state.collectAsStateWithLifecycle()
    val s = state ?: return
    val context = LocalContext.current
    var tab by remember { mutableIntStateOf(0) }
    val visible = s.items.filter { it.settled == (tab == 1) }

    LazyColumn(contentPadding = PaddingValues(bottom = 32.dp)) {
        item {
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 4.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Voltar", tint = C.ink) }
                Text("A receber", style = MaterialTheme.typography.titleLarge, color = C.ink, modifier = Modifier.weight(1f))
                IconButton(onClick = { vm.shift(-1) }) { Icon(Icons.Outlined.ChevronLeft, "Mês anterior", tint = C.ink) }
                Text(Dates.monthChip(s.month), fontWeight = FontWeight.SemiBold, color = C.ink)
                IconButton(onClick = { vm.shift(1) }) { Icon(Icons.Outlined.ChevronRight, "Próximo mês", tint = C.ink) }
            }
        }
        item {
            Block(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                Text("Outras pessoas te devem", fontSize = 13.sp, color = C.muted)
                Text(money(s.pendingTotal), fontSize = 32.sp, fontWeight = FontWeight.Bold, color = C.income, style = NumberStyle)
                Text(
                    "Parte delas nas faturas de ${Dates.MONTHS[s.month.monthValue - 1]} · ${s.items.count { !it.settled }} pessoa${if (s.items.count { !it.settled } == 1) "" else "s"}",
                    fontSize = 13.sp, color = C.muted,
                )
            }
        }
        item {
            Segmented(listOf("Pendentes", "Recebidos"), tab, { tab = it }, Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp))
        }
        if (visible.isEmpty()) {
            item {
                Text(
                    if (tab == 0) "Ninguém te deve nas faturas deste mês. Para dividir uma compra, use “Quem paga” ao lançar no cartão." else "Nenhum pagamento recebido neste mês.",
                    color = C.muted, fontSize = 14.sp, modifier = Modifier.padding(24.dp),
                )
            }
        }
        items(visible, key = { it.due.person.id }) { item ->
            val d = item.due
            val message = chargeMessage(d.person.name, s.month, d.byCard.map { it.first.name to it.second })
            Block(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Avatar(d.person.name, d.person.color, 44.dp)
                    Column(Modifier.weight(1f)) {
                        Text(d.person.name, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = C.ink)
                        Text(if (item.settled) "Recebido" else "${d.count} lançamento${if (d.count == 1) "" else "s"} em ${Dates.MONTHS[s.month.monthValue - 1]}", fontSize = 12.sp, color = if (item.settled) C.accentText else C.muted)
                    }
                    Text(money(d.total), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = C.ink, style = NumberStyle)
                }
                Spacer(Modifier.height(12.dp))
                Column(Modifier.clip(RoundedCornerShape(14.dp)).background(C.surfaceAlt)) {
                    d.byCard.forEachIndexed { i, (card, v) ->
                        if (i > 0) HorizontalDivider(color = C.line)
                        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Box(Modifier.size(20.dp, 14.dp).clip(RoundedCornerShape(3.dp)).background(Color(card.color)))
                            Text(card.name, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = C.ink, modifier = Modifier.weight(1f))
                            Text(money(v), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = C.ink, style = NumberStyle)
                        }
                    }
                }
                if (!item.settled) {
                    Spacer(Modifier.height(12.dp))
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                        Text(
                            message,
                            fontSize = 13.sp, color = if (C.isDark) Color(0xFFE5F7EE) else C.ink, lineHeight = 18.sp,
                            modifier = Modifier
                                .widthIn(max = 290.dp)
                                .clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp, bottomStart = 14.dp, bottomEnd = 4.dp))
                                .background(if (C.isDark) Color(0xFF1E4A38) else Color(0xFFDCF8E7))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!item.settled) {
                        Surface(onClick = { shareText(context, message) }, shape = RoundedCornerShape(14.dp), color = C.surfaceAlt, modifier = Modifier.weight(1f).height(46.dp)) {
                            Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.AutoMirrored.Outlined.Send, null, tint = C.ink, modifier = Modifier.size(18.dp))
                                Text("  Enviar cobrança", fontWeight = FontWeight.SemiBold, color = C.ink)
                            }
                        }
                    }
                    Surface(
                        onClick = { vm.setSettled(d.person.id, s.month, !item.settled) },
                        shape = RoundedCornerShape(14.dp),
                        color = if (item.settled) C.accentSoft else C.accent,
                        modifier = Modifier.weight(1f).height(46.dp),
                    ) {
                        Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                            if (item.settled) Icon(Icons.Outlined.Check, null, tint = C.accentText, modifier = Modifier.size(18.dp))
                            Text(if (item.settled) "  Desfazer" else "Marcar como pago", fontWeight = FontWeight.SemiBold, color = if (item.settled) C.accentText else C.onAccent)
                        }
                    }
                }
            }
        }
        if (s.history.isNotEmpty()) {
            item { SectionTitle("Recebidos nos meses anteriores") }
            item {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(RoundedCornerShape(20.dp)).background(C.surface)) {
                    s.history.forEachIndexed { i, h ->
                        if (i > 0) HorizontalDivider(color = C.lineSoft)
                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Box(Modifier.size(32.dp).clip(CircleShape).background(C.accentSoft), contentAlignment = Alignment.Center) {
                                Icon(Icons.Outlined.Check, null, tint = C.accentText, modifier = Modifier.size(16.dp))
                            }
                            Column(Modifier.weight(1f)) {
                                Text(h.due.person.name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = C.ink)
                                Text("Faturas de ${Dates.monthShortYear(h.due.invoice)}", fontSize = 12.sp, color = C.muted)
                            }
                            Text(money(h.due.total), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = lift(C.accentText), style = NumberStyle)
                        }
                    }
                }
            }
        }
    }
}
