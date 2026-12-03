package app.financas.ui.analytics

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.financas.domain.TxType
import app.financas.ui.appViewModelFactory
import app.financas.ui.components.Block
import app.financas.ui.components.Donut
import app.financas.ui.components.DonutSlice
import app.financas.ui.components.NavRow
import app.financas.ui.components.Pill
import app.financas.ui.components.ProgressBar
import app.financas.ui.components.SectionTitle
import app.financas.ui.components.Segmented
import app.financas.ui.components.lift
import app.financas.ui.components.money
import app.financas.ui.components.moneyShort
import app.financas.ui.navigation.Routes
import app.financas.ui.theme.C
import app.financas.ui.theme.NumberStyle

@Composable
fun AnalyticsScreen(navigate: (String) -> Unit) {
    val vm: AnalyticsViewModel = viewModel(factory = appViewModelFactory { repo, _ -> AnalyticsViewModel(repo) })
    val state by vm.state.collectAsStateWithLifecycle()
    val s = state ?: return
    val f = s.filters

    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Row(
                Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(start = 20.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Análises", style = MaterialTheme.typography.headlineSmall, color = C.ink, modifier = Modifier.weight(1f))
                RoundButton("Período anterior") { vm.shift(-1) }
                Text(s.periodLabel, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = C.ink, textAlign = TextAlign.Center, modifier = Modifier.width(84.dp))
                RoundButton("Próximo período", next = true) { vm.shift(1) }
            }
        }
        item {
            Segmented(listOf("Mês", "Ano"), if (f.annual) 1 else 0, { i -> vm.update { it.copy(annual = i == 1) } }, Modifier.fillMaxWidth().padding(horizontal = 16.dp))
        }
        item {
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 12.dp)) {
                items(AnalyticsGroup.entries) { g -> Pill(g.label, f.group == g, { vm.update { it.copy(group = g) } }) }
            }
        }
        item {
            Block(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp)) {
                if (f.group == AnalyticsGroup.CATEGORY || f.group == AnalyticsGroup.ACCOUNT) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(if (f.type == TxType.OUT) "Saídas" else "Entradas", style = MaterialTheme.typography.titleMedium, color = C.ink, modifier = Modifier.weight(1f))
                        TextButton(onClick = { vm.update { it.copy(type = if (it.type == TxType.OUT) TxType.IN else TxType.OUT) } }) {
                            Text(if (f.type == TxType.OUT) "Ver entradas" else "Ver saídas", color = C.accentText)
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                }
                if (s.rows.isEmpty()) {
                    Text("Nada neste período.", color = C.muted, fontSize = 14.sp)
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                        Donut(s.rows.map { DonutSlice(it.value.toFloat(), lift(Color(it.color))) }, 140.dp, 20.dp) {
                            Text(s.totalLabel, fontSize = 11.sp, color = C.muted)
                            Text(moneyShort(s.total), fontSize = 17.sp, fontWeight = FontWeight.Bold, color = C.ink, style = NumberStyle)
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Column {
                                Text("vs. período anterior", fontSize = 12.sp, color = C.muted)
                                val d = s.deltaPercent
                                Text(
                                    if (d == null) "—" else (if (d > 0) "↑ " else if (d < 0) "↓ " else "") + kotlin.math.abs(d) + "%",
                                    fontSize = 18.sp, fontWeight = FontWeight.Bold, style = NumberStyle,
                                    color = when {
                                        d == null || d == 0 -> C.ink
                                        (d > 0) == (f.type == TxType.OUT || f.group == AnalyticsGroup.CARD || f.group == AnalyticsGroup.PERSON) -> C.danger
                                        else -> C.accentText
                                    },
                                )
                            }
                            Column {
                                Text(s.averageLabel, fontSize = 12.sp, color = C.muted)
                                Text(money(s.average), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = C.ink, style = NumberStyle)
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    s.rows.forEach { r ->
                        HorizontalDivider(color = C.lineSoft)
                        Column(Modifier.padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Box(Modifier.size(10.dp).clip(CircleShape).background(lift(Color(r.color))))
                                Text(r.name, fontSize = 14.sp, color = C.ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                r.deltaPercent?.takeIf { it != 0 }?.let { d ->
                                    Text((if (d > 0) "↑ " else "↓ ") + kotlin.math.abs(d) + "%", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = if ((d > 0) == (f.type == TxType.OUT)) C.danger else C.accentText)
                                }
                                Text(money(r.value), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = C.ink, style = NumberStyle)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                ProgressBar(r.fraction, lift(Color(r.color)), Modifier.weight(1f).padding(start = 18.dp))
                                Text("${r.percent}%", fontSize = 11.sp, color = C.muted, textAlign = TextAlign.End, modifier = Modifier.width(40.dp))
                            }
                        }
                    }
                }
            }
        }
        item {
            SectionTitle(if (f.annual) "Mês a mês em ${f.period.year}" else "Últimos 6 meses")
            Block(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Legend(C.income, "Entradas")
                    Legend(C.chartOut, "Saídas")
                }
                Spacer(Modifier.height(12.dp))
                val max = s.bars.maxOfOrNull { maxOf(it.income, it.expense) }?.coerceAtLeast(1) ?: 1
                Row(Modifier.fillMaxWidth().height(130.dp), horizontalArrangement = Arrangement.spacedBy(if (f.annual) 4.dp else 10.dp), verticalAlignment = Alignment.Bottom) {
                    s.bars.forEach { b ->
                        Row(Modifier.weight(1f).fillMaxHeight(), horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.Bottom) {
                            Bar(b.income.toFloat() / max, C.income, if (f.annual) 7 else 12)
                            Bar(b.expense.toFloat() / max, C.chartOut, if (f.annual) 7 else 12)
                        }
                    }
                }
                HorizontalDivider(color = C.line)
                Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(if (f.annual) 4.dp else 10.dp)) {
                    s.bars.forEach { b ->
                        Text(b.label, fontSize = 11.sp, color = if (b.highlight) C.ink else C.muted, fontWeight = if (b.highlight) FontWeight.Bold else FontWeight.Normal, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                    }
                }
            }
        }
        if (s.insights.isNotEmpty()) {
            item { SectionTitle("Destaques") }
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(s.insights) { i ->
                        val color = when (i.tone) { 0 -> C.out; 1 -> lift(Color(0xFF7C3AED)); 2 -> C.income; else -> C.accentText }
                        Block(Modifier.width(240.dp), padding = PaddingValues(16.dp)) {
                            Text(i.kicker, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = color)
                            Spacer(Modifier.height(6.dp))
                            Text(i.text, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = C.ink, lineHeight = 19.sp)
                        }
                    }
                }
            }
        }
        item {
            Spacer(Modifier.height(18.dp))
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(RoundedCornerShape(20.dp)).background(C.surface)) {
                NavRow(Icons.Outlined.CalendarMonth, Color.White, C.deep, "Resumo anual mês a mês", "Cartões por pessoa, recorrentes e líquido", { navigate(Routes.ANNUAL) })
                HorizontalDivider(color = C.lineSoft)
                NavRow(
                    Icons.Outlined.Group, C.income, C.incomeSoft, "A receber de outras pessoas",
                    if (s.receivable > 0) "${money(s.receivable)} pendentes" else "Nada pendente", { navigate(Routes.RECEIVABLE) },
                )
            }
        }
    }
}

@Composable
private fun RoundButton(description: String, next: Boolean = false, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = CircleShape, color = C.surface, modifier = Modifier.size(40.dp).semantics { contentDescription = description }) {
        Box(contentAlignment = Alignment.Center) {
            Icon(if (next) Icons.Outlined.ChevronRight else Icons.Outlined.ChevronLeft, null, tint = C.ink)
        }
    }
}

@Composable
private fun Legend(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(Modifier.size(8.dp).clip(RoundedCornerShape(2.dp)).background(color))
        Text(label, fontSize = 11.sp, color = C.muted)
    }
}

@Composable
private fun Bar(fraction: Float, color: Color, width: Int) {
    Box(
        Modifier
            .width(width.dp)
            .fillMaxHeight(fraction.coerceIn(0.01f, 1f))
            .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
            .background(if (fraction <= 0f) Color.Transparent else color)
    )
}
