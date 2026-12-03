package app.financas.ui.transactions

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.financas.data.LedgerItem
import app.financas.data.LedgerKind
import app.financas.domain.Dates
import app.financas.domain.TxType
import app.financas.ui.appViewModelFactory
import app.financas.ui.components.Block
import app.financas.ui.components.CategoryPickerSheet
import app.financas.ui.components.ConfirmDialog
import app.financas.ui.components.FilterPill
import app.financas.ui.components.Metric
import app.financas.ui.components.Pill
import app.financas.ui.components.SwipeableLedgerRow
import app.financas.ui.components.money
import app.financas.ui.components.moneyNet
import app.financas.ui.navigation.Routes
import app.financas.ui.theme.C
import app.financas.ui.theme.NumberStyle
import java.time.YearMonth

@Composable
fun TransactionsScreen(navigate: (String) -> Unit) {
    val vm: TransactionsViewModel = viewModel(factory = appViewModelFactory { repo, handle -> TransactionsViewModel(repo, handle) })
    val state by vm.state.collectAsStateWithLifecycle()
    val s = state ?: return
    val f = s.filters
    var categorizing by remember { mutableStateOf<LedgerItem?>(null) }
    var deleting by remember { mutableStateOf<LedgerItem?>(null) }
    val monthsState = rememberLazyListState()
    LaunchedEffect(Unit) {
        val i = s.months.indexOf(f.month)
        if (i > 2) monthsState.scrollToItem(i - 2)
    }

    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Row(
                Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(start = 20.dp, end = 16.dp, top = 12.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Lançamentos", style = MaterialTheme.typography.headlineSmall, color = C.ink, modifier = Modifier.weight(1f))
                Surface(
                    onClick = { navigate(Routes.IMPORT) },
                    shape = CircleShape,
                    color = C.surface,
                    modifier = Modifier
                        .size(44.dp)
                        .semantics { contentDescription = "Importar extrato" },
                ) {
                    Box(contentAlignment = Alignment.Center) { Icon(Icons.Outlined.FileUpload, null, tint = C.ink, modifier = Modifier.size(20.dp)) }
                }
            }
        }
        item {
            OutlinedTextField(
                value = f.query,
                onValueChange = { q -> vm.update { it.copy(query = q) } },
                placeholder = { Text("Buscar descrição, valor ou categoria", color = C.muted) },
                leadingIcon = { Icon(Icons.Outlined.Search, null, tint = C.muted) },
                trailingIcon = if (f.query.isNotEmpty()) ({
                    IconButton(onClick = { vm.update { it.copy(query = "") } }) { Icon(Icons.Outlined.Close, "Limpar busca") }
                }) else null,
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedContainerColor = C.surface, focusedContainerColor = C.surface,
                    unfocusedBorderColor = C.line, focusedBorderColor = C.accent,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
            )
        }
        item {
            LazyRow(
                state = monthsState,
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 14.dp),
            ) {
                items(s.months) { ym -> MonthChip(ym, ym == f.month) { vm.update { it.copy(month = ym) } } }
            }
        }
        item {
            Block(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 14.dp),
                padding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Metric("Entradas", money(s.income), C.income, modifier = Modifier.weight(1f))
                    Metric("Saídas", money(s.expense), C.out, modifier = Modifier.weight(1f))
                    val net = s.income - s.expense
                    Metric("Resultado", moneyNet(net), if (net >= 0) C.accentText else C.out, modifier = Modifier.weight(1f))
                }
            }
        }
        item {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 12.dp),
            ) {
                item { Pill("Todos", f.quick == QuickFilter.ALL, { vm.update { it.copy(quick = QuickFilter.ALL) } }) }
                item { Pill("Contas", f.quick == QuickFilter.ACCOUNTS, { vm.update { it.copy(quick = QuickFilter.ACCOUNTS) } }) }
                item { Pill("Cartões", f.quick == QuickFilter.CARDS, { vm.update { it.copy(quick = QuickFilter.CARDS) } }) }
                item {
                    Pill(
                        "Sem categoria", f.quick == QuickFilter.UNCATEGORIZED,
                        { vm.update { it.copy(quick = if (it.quick == QuickFilter.UNCATEGORIZED) QuickFilter.ALL else QuickFilter.UNCATEGORIZED) } },
                        trailing = if (s.uncategorizedCount > 0) ({ CountBadge(s.uncategorizedCount) }) else null,
                    )
                }
                item {
                    FilterPill(
                        label = "Categoria",
                        selectedKey = f.categoryId,
                        options = s.categories.map { it.id to (it.name + if (it.type == TxType.IN) " (entrada)" else "") },
                        onSelect = { key -> vm.update { it.copy(categoryId = key) } },
                        allLabel = "Todas",
                    )
                }
                if (s.people.size > 1) {
                    item {
                        FilterPill(
                            label = "Pessoa",
                            selectedKey = f.personId,
                            options = s.people.map { it.id to it.name },
                            onSelect = { key -> vm.update { it.copy(personId = key) } },
                            allLabel = "Todas",
                        )
                    }
                }
            }
        }
        if (f.month > YearMonth.now()) {
            item {
                Text(
                    "Mês futuro: aparecem as parcelas que já caem nas próximas faturas.",
                    fontSize = 12.sp, color = C.muted, modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                )
            }
        }
        if (s.groups.isEmpty()) {
            item {
                Text(
                    if (s.hasAnyData) "Nenhum lançamento neste mês com esses filtros." else "Nenhum lançamento ainda. Toque em + para registrar o primeiro ou importe um extrato.",
                    style = MaterialTheme.typography.bodyMedium, color = C.muted,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 24.dp),
                )
            }
        }
        s.groups.forEach { g ->
            item(key = "h" + g.date) {
                Row(Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 8.dp)) {
                    Text(g.heading, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = C.muted, modifier = Modifier.weight(1f))
                    Text(moneyNet(g.total), fontSize = 13.sp, color = C.muted, style = NumberStyle)
                }
            }
            item(key = "g" + g.date) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(C.surface)
                ) {
                    g.items.forEachIndexed { i, item ->
                        if (i > 0) HorizontalDivider(color = C.lineSoft, modifier = Modifier.padding(start = 70.dp))
                        SwipeableLedgerRow(
                            item,
                            onClick = {
                                val mode = if (item.kind == LedgerKind.CARD) Routes.MODE_CARD else Routes.MODE_ACCOUNT
                                navigate(Routes.edit(mode, item.refId))
                            },
                            onCategorize = { categorizing = item },
                            onDelete = { deleting = item },
                        )
                    }
                }
            }
        }
        if (s.groups.isNotEmpty()) {
            item {
                Row(Modifier.padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, null, tint = C.muted, modifier = Modifier.size(16.dp))
                    Text("Arraste para os lados para categorizar ou excluir", fontSize = 12.sp, color = C.muted)
                }
            }
        }
    }

    categorizing?.let { item ->
        CategoryPickerSheet(
            title = "Categoria de “${item.description}”",
            categories = s.categories.filter { it.type == item.type },
            selectedId = item.category?.id,
            onPick = { id -> vm.setCategory(item, id); categorizing = null },
            onDismiss = { categorizing = null },
        )
    }
    deleting?.let { item ->
        ConfirmDialog(
            title = "Excluir lançamento?",
            text = if (item.installmentLabel != null) "“${item.description}” tem parcelas: todas serão excluídas." else "“${item.description}” será excluído.",
            onConfirm = { vm.delete(item); deleting = null },
            onDismiss = { deleting = null },
        )
    }
}

@Composable
private fun MonthChip(ym: YearMonth, selected: Boolean, onClick: () -> Unit) {
    val future = ym > YearMonth.now()
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) C.ink else C.surface,
        modifier = Modifier.height(40.dp),
    ) {
        Box(Modifier.padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
            val label = Dates.MONTHS_SHORT[ym.monthValue - 1].replaceFirstChar { it.uppercase() } +
                (if (ym.year != YearMonth.now().year) " ${ym.year % 100}" else "") + (if (future) " · prev." else "")
            Text(label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = if (selected) C.ground else C.inkSoft)
        }
    }
}

@Composable
private fun CountBadge(n: Int) {
    Box(
        Modifier
            .size(20.dp)
            .clip(CircleShape)
            .background(C.out),
        contentAlignment = Alignment.Center,
    ) { Text(n.coerceAtMost(99).toString(), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
}
