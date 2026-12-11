package app.financas.ui.home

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.RocketLaunch
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.financas.data.InvoiceStatus
import app.financas.data.UpcomingPayment
import app.financas.domain.Dates
import app.financas.ui.components.Block
import app.financas.ui.components.Donut
import app.financas.ui.components.DonutSlice
import app.financas.ui.components.IconTile
import app.financas.ui.components.LocalHideValues
import app.financas.ui.components.Metric
import app.financas.ui.components.ProgressBar
import app.financas.ui.components.SectionTitle
import app.financas.ui.components.StatusPill
import app.financas.ui.components.lift
import app.financas.ui.components.money
import app.financas.ui.components.moneyNet
import app.financas.ui.components.moneyShort
import app.financas.ui.containerViewModelFactory
import app.financas.ui.navigation.Routes
import app.financas.ui.theme.C
import app.financas.ui.theme.NumberStyle
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun HomeScreen(navigate: (String) -> Unit) {
    val vm: HomeViewModel = viewModel(factory = containerViewModelFactory { c, _ -> HomeViewModel(c) })
    val state by vm.state.collectAsStateWithLifecycle()
    val s = state ?: return
    val hidden = LocalHideValues.current
    val pluggyReady by vm.pluggyReady.collectAsStateWithLifecycle()

    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
        item { Header(s, hidden, onMonth = vm::setMonth, onToggle = vm::toggleHidden, onMore = { navigate(Routes.MORE) }) }
        item { Hero(s) }
        if (s.alerts.isNotEmpty()) {
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(top = 14.dp),
                ) {
                    items(s.alerts) { a -> AlertCard(a) { navigate(alertRoute(a.kind)) } }
                }
            }
        }
        item { Shortcuts(navigate, pluggyReady) }
        item { SpendingCard(s) { navigate(Routes.ANALYTICS) } }
        if (s.cards.isNotEmpty()) {
            item { SectionTitle("Faturas", "Ver cartões", { navigate(Routes.CARDS_TAB) }) }
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(s.cards, key = { it.card.id }) { c -> InvoiceCard(c) { navigate(Routes.CARDS_TAB) } }
                }
            }
        }
        item { SectionTitle("Próximos pagamentos", trailing = "7 dias") }
        item {
            Block(Modifier.fillMaxWidth().padding(horizontal = 16.dp), padding = PaddingValues(vertical = 6.dp)) {
                if (s.upcoming.isEmpty()) {
                    Text(
                        "Nada vencendo nos próximos 7 dias.",
                        style = MaterialTheme.typography.bodyMedium, color = C.muted,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    )
                }
                s.upcoming.forEach { u ->
                    UpcomingRow(u) {
                        if (u.recurringId != null) navigate(Routes.edit(recurringId = u.recurringId)) else navigate(Routes.CARDS_TAB)
                    }
                }
            }
        }
        if (s.accounts.isNotEmpty()) {
            item { SectionTitle("Contas", "Gerenciar", { navigate(Routes.ACCOUNTS) }) }
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(s.accounts, key = { it.first.id }) { (acc, bal) ->
                        Block(Modifier.width(150.dp), padding = PaddingValues(14.dp), onClick = { navigate(Routes.ACCOUNTS) }) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Box(Modifier.size(8.dp).clip(CircleShape).background(lift(Color(acc.color))))
                                Text(acc.name, fontSize = 12.sp, color = C.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(money(bal), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = C.ink, style = NumberStyle, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

private fun alertRoute(kind: AlertKind) = when (kind) {
    AlertKind.INVOICE -> Routes.CARDS_TAB
    AlertKind.UNCATEGORIZED -> Routes.TRANSACTIONS_UNCATEGORIZED
    AlertKind.RECEIVABLE -> Routes.RECEIVABLE
    AlertKind.BACKUP -> Routes.MORE
    AlertKind.SETUP -> Routes.ACCOUNTS
}

@Composable
private fun Header(s: HomeState, hidden: Boolean, onMonth: (YearMonth) -> Unit, onToggle: () -> Unit, onMore: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(start = 20.dp, end = 16.dp, top = 12.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(if (s.meName.isBlank()) "Olá!" else "Olá, ${s.meName}", fontSize = 13.sp, color = C.muted)
            Box {
                Surface(onClick = { menu = true }, color = Color.Transparent, shape = RoundedCornerShape(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(Dates.monthTitle(s.month), fontSize = 21.sp, fontWeight = FontWeight.Bold, color = C.ink)
                        Icon(Icons.Outlined.KeyboardArrowDown, "Trocar mês", tint = C.ink)
                    }
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    val now = YearMonth.now()
                    (-11..2).map { now.plusMonths(it.toLong()) }.reversed().forEach { ym ->
                        DropdownMenuItem(
                            text = { Text(Dates.monthTitle(ym), fontWeight = if (ym == s.month) FontWeight.Bold else FontWeight.Normal) },
                            onClick = { menu = false; onMonth(ym) },
                        )
                    }
                }
            }
        }
        Surface(
            onClick = onToggle,
            shape = CircleShape,
            color = C.surface,
            modifier = Modifier
                .size(44.dp)
                .semantics { contentDescription = if (hidden) "Mostrar valores" else "Ocultar valores" },
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(if (hidden) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility, null, tint = C.ink, modifier = Modifier.size(20.dp))
            }
        }
        Surface(
            onClick = onMore,
            shape = CircleShape,
            color = C.deep,
            modifier = Modifier
                .size(44.dp)
                .semantics { contentDescription = "Mais opções" },
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (s.meName.isBlank()) Icon(Icons.Outlined.Person, null, tint = Color.White, modifier = Modifier.size(22.dp))
                else Text(s.meName.take(1).uppercase(), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
        }
    }
}

@Composable
private fun Hero(s: HomeState) {
    val ov = s.overview
    val income = ov.income.coerceAtLeast(1)
    val spentFrac = (ov.spent.toFloat() / income).coerceIn(0f, 1f)
    val payFrac = (ov.toPay.toFloat() / income).coerceIn(0f, 1f - spentFrac)
    val used = if (ov.income > 0) ((ov.spent + ov.toPay) * 100 / ov.income).toInt() else 0
    Surface(
        color = C.deep,
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Text(
                        if (s.isCurrentMonth) "Sobra prevista em ${Dates.MONTHS[s.month.monthValue - 1]}" else "Resultado de ${Dates.MONTHS[s.month.monthValue - 1]}",
                        fontSize = 13.sp, color = C.deepMuted,
                    )
                    Text(moneyNet(ov.left), fontSize = 32.sp, fontWeight = FontWeight.Bold, color = Color.White, style = NumberStyle, maxLines = 1)
                }
                val ok = ov.left >= 0
                StatusPill(if (ok) "no azul" else "no vermelho", Color.White.copy(alpha = 0.12f), if (ok) Color(0xFFD5F5E8) else C.outOnDeep)
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(Color.White.copy(alpha = 0.14f))
                ) {
                    if (spentFrac > 0f) Box(Modifier.weight(spentFrac).height(10.dp).background(C.outOnDeep))
                    if (payFrac > 0f) Box(Modifier.weight(payFrac).height(10.dp).background(Color(0xFFF9E1CF)))
                    val rest = 1f - spentFrac - payFrac
                    if (rest > 0f) Spacer(Modifier.weight(rest))
                }
                Text(
                    if (ov.income > 0) "$used% das entradas já comprometidos" + (if (s.isCurrentMonth) " · faltam ${s.daysLeft} dias" else "")
                    else "Nenhuma entrada lançada ou prevista neste mês",
                    fontSize = 12.sp, color = C.deepMuted,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Metric("Entradas", money(ov.income), C.incomeOnDeep, C.deepMuted, Modifier.weight(1f))
                Metric("Gastos", money(ov.spent), Color.White, C.deepMuted, Modifier.weight(1f))
                Metric("A pagar", money(ov.toPay), Color.White, C.deepMuted, Modifier.weight(1f))
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.12f)))
            Row {
                Text("Saldo em contas", fontSize = 13.sp, color = C.deepMuted, modifier = Modifier.weight(1f))
                Text(money(s.balance), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White, style = NumberStyle)
            }
        }
    }
}

@Composable
private fun AlertCard(a: HomeAlert, onClick: () -> Unit) {
    val (icon, tint, bg) = when (a.kind) {
        AlertKind.INVOICE -> Triple(Icons.Outlined.CreditCard, C.out, C.outSoft)
        AlertKind.UNCATEGORIZED -> Triple(Icons.AutoMirrored.Outlined.Label, C.warn, C.warnSoft)
        AlertKind.RECEIVABLE -> Triple(Icons.Outlined.Group, C.income, C.incomeSoft)
        AlertKind.BACKUP -> Triple(Icons.Outlined.Backup, C.warn, C.warnSoft)
        AlertKind.SETUP -> Triple(Icons.Outlined.RocketLaunch, C.accentText, C.accentSoft)
    }
    Block(
        Modifier.width(250.dp),
        onClick = onClick,
        padding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        border = if (a.urgent) androidx.compose.foundation.BorderStroke(1.dp, C.out.copy(alpha = 0.4f)) else null,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconTile(icon, tint, bg, 38.dp, 12.dp)
            Column {
                Text(a.title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = C.ink, maxLines = 2)
                Text(
                    (a.amount?.let { money(it) + " · " } ?: "") + a.subtitle,
                    fontSize = 12.sp, color = C.muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private data class Shortcut(val label: String, val icon: ImageVector, val route: String)

@Composable
private fun Shortcuts(navigate: (String) -> Unit, pluggyReady: Boolean) {
    val list = listOf(
        if (pluggyReady) Shortcut("Sincronizar bancos", Icons.Outlined.Sync, Routes.PLUGGY_SYNC)
        else Shortcut("Importar extrato", Icons.Outlined.FileUpload, Routes.IMPORT),
        Shortcut("A receber", Icons.Outlined.Group, Routes.RECEIVABLE),
        Shortcut("Resumo anual", Icons.Outlined.CalendarMonth, Routes.ANNUAL),
        Shortcut("Recorrentes", Icons.Outlined.Repeat, Routes.RECURRING),
    )
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 12.dp, top = 18.dp),
    ) {
        list.forEach { sc ->
            Surface(onClick = { navigate(sc.route) }, color = Color.Transparent, shape = RoundedCornerShape(16.dp), modifier = Modifier.weight(1f)) {
                Column(Modifier.padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        Modifier
                            .size(54.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(C.surface),
                        contentAlignment = Alignment.Center,
                    ) { Icon(sc.icon, null, tint = C.accentText, modifier = Modifier.size(24.dp)) }
                    Text(sc.label, fontSize = 12.sp, color = C.ink, textAlign = TextAlign.Center, lineHeight = 14.sp, maxLines = 2)
                }
            }
        }
    }
}

@Composable
private fun SpendingCard(s: HomeState, onOpen: () -> Unit) {
    SectionTitle("Para onde foi o dinheiro", "Análises", onOpen)
    Block(Modifier.fillMaxWidth().padding(horizontal = 16.dp), onClick = onOpen) {
        if (s.categories.isEmpty()) {
            Text("Ainda não há gastos neste mês.", style = MaterialTheme.typography.bodyMedium, color = C.muted)
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                Donut(s.categories.map { DonutSlice(it.amount.toFloat(), lift(Color(it.color))) }, 124.dp, 16.dp) {
                    Text("gasto", fontSize = 10.sp, color = C.muted)
                    Text(moneyShort(s.spentTotal), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = C.ink, style = NumberStyle)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    s.categories.forEach { c ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(Modifier.size(8.dp).clip(CircleShape).background(lift(Color(c.color))))
                            Text(c.name, fontSize = 13.sp, color = C.ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            c.deltaPercent?.takeIf { it != 0 }?.let { d ->
                                Text(
                                    (if (d > 0) "↑ " else "↓ ") + kotlin.math.abs(d) + "%",
                                    fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                                    color = if (d > 0) C.danger else C.accentText,
                                )
                            }
                            Text("${c.percent}%", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = C.ink, style = NumberStyle)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InvoiceCard(c: CardInvoice, onClick: () -> Unit) {
    val (label, bg, fg) = statusStyle(c.status, c.due)
    Block(Modifier.width(260.dp), onClick = onClick, padding = PaddingValues(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(34.dp, 24.dp).clip(RoundedCornerShape(6.dp)).background(Color(c.card.color)))
            Text(c.card.name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = C.ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            StatusPill(label, bg, fg)
        }
        Spacer(Modifier.height(12.dp))
        Text(money(c.total), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = C.ink, style = NumberStyle)
        Spacer(Modifier.height(12.dp))
        ProgressBar(if (c.status == InvoiceStatus.OPEN) c.cycle else 1f, lift(Color(c.card.color)))
        Spacer(Modifier.height(6.dp))
        Text(
            if (c.status == InvoiceStatus.OPEN) {
                val days = java.time.temporal.ChronoUnit.DAYS.between(LocalDate.now(), c.closing)
                "Fecha em $days dia${if (days == 1L) "" else "s"} · vence ${Dates.dayMonth(c.due)}"
            } else "Vence ${Dates.dayMonth(c.due)} · ${c.purchases} lançamento${if (c.purchases == 1) "" else "s"}",
            fontSize = 12.sp, color = C.muted,
        )
    }
}

@Composable
fun statusStyle(status: InvoiceStatus, due: LocalDate): Triple<String, Color, Color> {
    val days = java.time.temporal.ChronoUnit.DAYS.between(LocalDate.now(), due)
    return when (status) {
        InvoiceStatus.PAID -> Triple("Paga", C.accentSoft, C.accentText)
        InvoiceStatus.OVERDUE -> Triple("Vencida", C.outSoft, C.danger)
        InvoiceStatus.CLOSED -> Triple(if (days <= 5) "Vence em $days d" else "Fechada", C.outSoft, C.warn)
        InvoiceStatus.OPEN -> Triple("Aberta", C.lineSoft, C.inkSoft)
        InvoiceStatus.FUTURE -> Triple("Futura", C.lineSoft, C.muted)
    }
}

@Composable
private fun UpcomingRow(u: UpcomingPayment, onClick: () -> Unit) {
    val today = LocalDate.now()
    val soon = u.overdue || !u.date.isAfter(today.plusDays(2))
    val weekday = listOf("SEG", "TER", "QUA", "QUI", "SEX", "SÁB", "DOM")[u.date.dayOfWeek.value - 1]
    Surface(onClick = onClick, color = Color.Transparent) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(
                Modifier
                    .width(46.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (soon) C.outSoft else C.ground)
                    .padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(weekday, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = if (soon) C.warn else C.muted)
                Text(u.date.dayOfMonth.toString().padStart(2, '0'), fontSize = 17.sp, fontWeight = FontWeight.Bold, color = if (soon) C.warn else C.ink, style = NumberStyle)
            }
            Column(Modifier.weight(1f)) {
                Text(u.name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = C.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(u.detail + if (u.recurringId != null) " · toque para lançar" else "", fontSize = 12.sp, color = if (u.overdue) C.danger else C.muted, maxLines = 1)
            }
            Text(money(u.amount), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = C.ink, style = NumberStyle)
        }
    }
}
