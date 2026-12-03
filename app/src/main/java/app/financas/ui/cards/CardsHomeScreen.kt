package app.financas.ui.cards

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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.financas.data.CardEntity
import app.financas.data.InvoiceStatus
import app.financas.domain.Dates
import app.financas.ui.appViewModelFactory
import app.financas.ui.components.Avatar
import app.financas.ui.components.Block
import app.financas.ui.components.FormSheet
import app.financas.ui.components.LedgerRow
import app.financas.ui.components.Metric
import app.financas.ui.components.PrimaryButton
import app.financas.ui.components.SectionTitle
import app.financas.ui.components.StackedBar
import app.financas.ui.components.StatusPill
import app.financas.ui.components.chargeMessage
import app.financas.ui.components.lift
import app.financas.ui.components.money
import app.financas.ui.components.moneyShort
import app.financas.ui.components.shareText
import app.financas.ui.home.statusStyle
import app.financas.ui.navigation.Routes
import app.financas.ui.theme.C
import app.financas.ui.theme.NumberStyle
import java.time.YearMonth

@Composable
fun CardsHomeScreen(navigate: (String) -> Unit) {
    val vm: CardsHomeViewModel = viewModel(factory = appViewModelFactory { repo, _ -> CardsHomeViewModel(repo) })
    val state by vm.state.collectAsStateWithLifecycle()
    val s = state ?: return
    val context = LocalContext.current
    var paying by remember { mutableStateOf(false) }

    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Row(
                Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(start = 20.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Cartões", style = MaterialTheme.typography.headlineSmall, color = C.ink, modifier = Modifier.weight(1f))
                Surface(
                    onClick = { navigate(Routes.CARDS) },
                    shape = CircleShape, color = C.surface,
                    modifier = Modifier.size(44.dp).semantics { contentDescription = "Gerenciar cartões" },
                ) { Box(contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Add, null, tint = C.ink) } }
            }
        }
        if (s.cards.isEmpty()) {
            item {
                Block(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                    Text("Nenhum cartão cadastrado", style = MaterialTheme.typography.titleMedium, color = C.ink)
                    Spacer(Modifier.height(6.dp))
                    Text("Cadastre o dia de fechamento e de vencimento para o app calcular as faturas.", color = C.muted, fontSize = 14.sp)
                    Spacer(Modifier.height(14.dp))
                    PrimaryButton("Cadastrar cartão", { navigate(Routes.CARDS) }, Modifier.fillMaxWidth())
                }
            }
            return@LazyColumn
        }
        item {
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                itemsIndexed(s.cards, key = { _, c -> c.card.id }) { i, c ->
                    CardFace(c.card, c.total, c.defaultInvoice, i == s.selected) { vm.selectCard(i) }
                }
            }
        }
        item {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 16.dp),
            ) {
                items(s.tabs, key = { it.invoice.toString() }) { t ->
                    val sel = t.invoice == s.invoice
                    Surface(
                        onClick = { vm.selectInvoice(t.invoice) },
                        shape = RoundedCornerShape(12.dp),
                        color = if (sel) C.ink else C.surface,
                    ) {
                        Column(Modifier.padding(horizontal = 14.dp, vertical = 7.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                Dates.MONTHS_SHORT[t.invoice.monthValue - 1].replaceFirstChar { it.uppercase() } + "/" + (t.invoice.year % 100),
                                fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (sel) C.ground else C.ink,
                            )
                            Text(statusWord(t.status), fontSize = 11.sp, color = if (sel) C.ground.copy(alpha = 0.8f) else statusColor(t.status))
                        }
                    }
                }
            }
        }
        val card = s.cards[s.selected].card
        val invoice = s.invoice ?: return@LazyColumn
        item {
            Block(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp)) {
                Row(verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f)) {
                        Text("Fatura de ${Dates.MONTHS[invoice.monthValue - 1]}", fontSize = 13.sp, color = C.muted)
                        Text(money(s.total), fontSize = 30.sp, fontWeight = FontWeight.Bold, color = C.ink, style = NumberStyle)
                    }
                    s.status?.let { st ->
                        val (label, bg, fg) = statusStyle(st, s.due ?: java.time.LocalDate.now())
                        StatusPill(label, bg, fg)
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Metric("Fechamento", s.closing?.let(Dates::dayMonth) ?: "—", C.ink, modifier = Modifier.weight(1f), size = 14)
                    Metric("Vencimento", s.due?.let(Dates::dayMonth) ?: "—", C.ink, modifier = Modifier.weight(1f), size = 14)
                    Metric("Lançamentos", s.purchases.size.toString(), C.ink, modifier = Modifier.weight(1f), size = 14)
                }
                when {
                    s.payment != null -> {
                        Spacer(Modifier.height(14.dp))
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(C.accentSoft).padding(start = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Outlined.Check, null, tint = C.accentText, modifier = Modifier.size(18.dp))
                            Text("Paga em ${Dates.dayMonth(s.payment.paidOn)}", color = C.accentText, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, modifier = Modifier.weight(1f).padding(start = 8.dp))
                            TextButton(onClick = { vm.unpay(card, invoice) }) { Text("Desfazer", color = C.accentText) }
                        }
                    }
                    s.status == InvoiceStatus.CLOSED || s.status == InvoiceStatus.OVERDUE || (s.status == InvoiceStatus.OPEN && s.total > 0) -> {
                        Spacer(Modifier.height(14.dp))
                        PrimaryButton("Registrar pagamento da fatura", { paying = true }, Modifier.fillMaxWidth())
                    }
                }
            }
        }
        if (s.people.size > 1 || s.people.any { !it.person.isMe }) {
            item {
                SectionTitle("Quem paga esta fatura", "A receber", { navigate(Routes.RECEIVABLE) })
                Block(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                    StackedBar(s.people.map { it.amount.toFloat().coerceAtLeast(0f) to lift(Color(it.person.color)) })
                    Spacer(Modifier.height(12.dp))
                    s.people.forEachIndexed { i, p ->
                        if (i > 0) Spacer(Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Avatar(p.person.name, p.person.color, 36.dp)
                            Column(Modifier.weight(1f)) {
                                Text(p.person.name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = C.ink)
                                val sub = "${p.purchases} lançamento${if (p.purchases == 1) "" else "s"}" +
                                    if (p.person.isMe) "" else if (p.settled) " · recebido" else " · a receber"
                                Text(sub, fontSize = 12.sp, color = if (p.settled) C.accentText else C.muted)
                            }
                            Text(money(p.amount), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = C.ink, style = NumberStyle)
                            if (!p.person.isMe) {
                                Surface(
                                    onClick = { shareText(context, chargeMessage(p.person.name, invoice, listOf(card.name to p.amount))) },
                                    shape = RoundedCornerShape(12.dp), color = C.incomeSoft,
                                    modifier = Modifier.size(40.dp).semantics { contentDescription = "Cobrar ${p.person.name}" },
                                ) { Box(contentAlignment = Alignment.Center) { Icon(Icons.AutoMirrored.Outlined.Send, null, tint = C.income, modifier = Modifier.size(18.dp)) } }
                            }
                        }
                    }
                }
            }
        }
        item { SectionTitle("Lançamentos da fatura", trailing = "${s.purchases.size}") }
        item {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(C.surface)
            ) {
                if (s.purchases.isEmpty()) {
                    Text("Nenhum lançamento nesta fatura.", color = C.muted, fontSize = 14.sp, modifier = Modifier.padding(16.dp))
                }
                s.purchases.forEachIndexed { i, item ->
                    if (i > 0) HorizontalDivider(color = C.lineSoft, modifier = Modifier.padding(start = 70.dp))
                    LedgerRow(item) { navigate(Routes.edit(Routes.MODE_CARD, item.refId)) }
                }
            }
        }
        if (s.future.any { it.second > 0 }) {
            item {
                SectionTitle("Parcelas já comprometidas")
                Block(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                    Text("Quanto das próximas faturas já está ocupado", fontSize = 12.sp, color = C.muted)
                    Spacer(Modifier.height(12.dp))
                    val max = s.future.maxOf { it.second }.coerceAtLeast(1)
                    Row(Modifier.fillMaxWidth().height(120.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom) {
                        s.future.forEachIndexed { i, (ym, v) ->
                            Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                                Text(if (v > 0) moneyShort(v).removePrefix("R$ ") else "—", fontSize = 10.sp, color = C.inkSoft, maxLines = 1)
                                Spacer(Modifier.height(4.dp))
                                val frac = (v.toFloat() / max).coerceIn(0.03f, 1f)
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .fillMaxHeight(frac * 0.72f)
                                        .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 4.dp, bottomEnd = 4.dp))
                                        .background(lift(Color(card.color)).copy(alpha = if (i == 0) 1f else 0.45f))
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(Dates.MONTHS_SHORT[ym.monthValue - 1].replaceFirstChar { it.uppercase() }, fontSize = 11.sp, color = C.muted)
                            }
                        }
                    }
                }
            }
        }
    }

    if (paying) {
        val card = s.cards[s.selected].card
        val invoice = s.invoice
        if (invoice != null) {
            PaySheet(card, invoice, s.total, s.accounts.map { it.id to it.name }, onPay = { acc ->
                vm.pay(card, invoice, s.total, acc); paying = false
            }, onDismiss = { paying = false })
        }
    }
}

@Composable
private fun CardFace(card: CardEntity, total: Long, invoice: YearMonth, selected: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        color = Color(card.color),
        modifier = Modifier
            .width(if (selected) 300.dp else 260.dp)
            .height(172.dp)
            .alpha(if (selected) 1f else 0.55f),
    ) {
        Box {
            Box(
                Modifier
                    .size(170.dp)
                    .offset(x = 170.dp, y = (-50).dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.07f))
            )
            Column(Modifier.fillMaxHeight().padding(18.dp), verticalArrangement = Arrangement.SpaceBetween) {
                Text(card.name, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Column {
                    Text("Fatura de ${Dates.MONTHS[invoice.monthValue - 1]}", fontSize = 12.sp, color = Color.White.copy(alpha = 0.8f))
                    Text(money(total), fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Color.White, style = NumberStyle)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    Text("Fecha dia ${card.closingDay}", fontSize = 12.sp, color = Color.White.copy(alpha = 0.9f))
                    Text("Vence dia ${card.dueDay}", fontSize = 12.sp, color = Color.White.copy(alpha = 0.9f))
                }
            }
        }
    }
}

private fun statusWord(s: InvoiceStatus) = when (s) {
    InvoiceStatus.PAID -> "Paga"
    InvoiceStatus.CLOSED -> "Fechada"
    InvoiceStatus.OVERDUE -> "Vencida"
    InvoiceStatus.OPEN -> "Aberta"
    InvoiceStatus.FUTURE -> "Futura"
}

@Composable
private fun statusColor(s: InvoiceStatus) = when (s) {
    InvoiceStatus.PAID -> C.accentText
    InvoiceStatus.CLOSED -> C.warn
    InvoiceStatus.OVERDUE -> C.danger
    else -> C.muted
}

@Composable
private fun PaySheet(card: CardEntity, invoice: YearMonth, total: Long, accounts: List<Pair<Long, String>>, onPay: (Long?) -> Unit, onDismiss: () -> Unit) {
    var choice by remember { mutableStateOf(accounts.firstOrNull()?.first) }
    FormSheet("Pagar fatura de ${Dates.MONTHS[invoice.monthValue - 1]}", onDismiss) {
        Text("${card.name} · ${money(total)}", color = C.inkSoft)
        Text("Pago com qual conta?", fontSize = 13.sp, color = C.muted)
        Column(Modifier.clip(RoundedCornerShape(14.dp)).background(C.surfaceAlt)) {
            (accounts.map { Pair<Long?, String>(it.first, it.second) } + listOf(Pair<Long?, String>(null, "Só marcar como paga"))).forEach { (id, name) ->
                Surface(onClick = { choice = id }, color = Color.Transparent) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = choice == id, onClick = { choice = id })
                        Text(name, color = C.ink, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
        Text(
            if (choice != null) "O pagamento entra como saída da conta, com a categoria “Pagamento de fatura”, que não conta como gasto (as compras já contam)."
            else "Nada é lançado na conta.",
            fontSize = 12.sp, color = C.muted,
        )
        PrimaryButton("Confirmar pagamento", { onPay(choice) }, Modifier.fillMaxWidth())
    }
}
