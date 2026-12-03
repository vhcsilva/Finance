package app.financas.ui.edit

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.financas.domain.Dates
import app.financas.domain.Frequency
import app.financas.domain.Money
import app.financas.domain.Recurrence
import app.financas.domain.TxType
import app.financas.ui.LocalSnackbar
import app.financas.ui.appViewModelFactory
import app.financas.ui.components.Avatar
import app.financas.ui.components.CategoryPickerSheet
import app.financas.ui.components.ConfirmDialog
import app.financas.ui.components.DatePickerDialogFor
import app.financas.ui.components.FormSheet
import app.financas.ui.components.IconTile
import app.financas.ui.components.PrimaryButton
import app.financas.ui.components.Segmented
import app.financas.ui.components.Stepper
import app.financas.ui.components.categoryIcon
import app.financas.ui.components.lift
import app.financas.ui.theme.C
import app.financas.ui.theme.NumberStyle
import java.time.LocalDate

private enum class Sheet { NONE, ACCOUNT, TO_ACCOUNT, CARD, CATEGORY, REPEAT, INSTALLMENTS, PEOPLE }

@Composable
fun TransactionEditScreen(onDone: () -> Unit) {
    val vm: TransactionEditViewModel = viewModel(factory = appViewModelFactory { repo, handle -> TransactionEditViewModel(repo, handle) })
    val uiState by vm.ui.collectAsStateWithLifecycle()
    val ui = uiState ?: return
    val f = ui.form
    if (!f.loaded) return

    val snackbar = LocalSnackbar.current
    LaunchedEffect(f.finished) { if (f.finished) onDone() }
    LaunchedEffect(f.message) {
        f.message?.let {
            snackbar.showSnackbar(it)
            vm.consumeMessage()
        }
    }
    var confirmDelete by remember { mutableStateOf(false) }
    var sheet by remember { mutableStateOf(Sheet.NONE) }
    var pickDate by remember { mutableStateOf(false) }
    var typing by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current

    Column(
        Modifier
            .fillMaxSize()
            .background(C.ground)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onDone) { Icon(Icons.Outlined.Close, contentDescription = "Fechar", tint = C.ink) }
            Text(
                if (ui.isEditing) "Editar lançamento" else "Novo lançamento",
                style = MaterialTheme.typography.titleLarge, color = C.ink, modifier = Modifier.weight(1f),
            )
            if (ui.isEditing) {
                IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Outlined.DeleteOutline, contentDescription = "Excluir", tint = C.danger) }
            }
        }

        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!ui.isEditing) {
                Segmented(
                    options = EditMode.entries.map { it.label },
                    selected = f.mode.ordinal,
                    onSelect = { vm.setMode(EditMode.entries[it]) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (f.mode == EditMode.CARD) {
                Segmented(listOf("Compra", "Estorno"), if (f.refund) 1 else 0, { vm.setRefund(it == 1) }, Modifier.fillMaxWidth())
            }

            Column(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    when (f.mode) {
                        EditMode.EXPENSE -> "Valor da despesa"
                        EditMode.INCOME -> "Valor da receita"
                        EditMode.CARD -> if (f.refund) "Valor do estorno" else "Valor total da compra"
                        EditMode.TRANSFER -> "Valor da transferência"
                    },
                    fontSize = 13.sp, color = C.muted,
                )
                Text(
                    Money.format(f.cents),
                    fontSize = 42.sp, fontWeight = FontWeight.Bold, style = NumberStyle,
                    color = when {
                        f.mode == EditMode.TRANSFER -> C.ink
                        ui.type == TxType.IN -> C.income
                        else -> C.out
                    },
                    modifier = Modifier.semantics { contentDescription = "Valor ${Money.format(f.cents)}" },
                )
                if (f.mode == EditMode.CARD) ui.installmentHint?.let { Text(it, fontSize = 13.sp, color = C.muted) }
            }

            OutlinedTextField(
                value = f.description,
                onValueChange = vm::setDescription,
                placeholder = {
                    Text(if (f.mode == EditMode.TRANSFER) "Descrição (opcional)" else "Descrição, ex.: Supermercado", color = C.muted)
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { focus.clearFocus() }),
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedContainerColor = C.surface, focusedContainerColor = C.surface,
                    unfocusedBorderColor = C.line, focusedBorderColor = C.accent,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { typing = it.isFocused },
            )
            ui.suggestion?.let { sg ->
                Surface(
                    onClick = { vm.applySuggestion(sg); focus.clearFocus() },
                    shape = RoundedCornerShape(12.dp),
                    color = C.accentSoft,
                ) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Outlined.History, null, tint = C.accentText, modifier = Modifier.size(16.dp))
                        val cat = sg.categoryId?.let { ui.data.categoryById[it]?.name }
                        Text(sg.description + (cat?.let { " · $it" } ?: ""), fontSize = 13.sp, color = C.accentText, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("usar", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = C.accentText)
                    }
                }
            }

            FieldsGrid(ui, onDate = { pickDate = true }, onSheet = { sheet = it })

            if (f.mode == EditMode.EXPENSE || f.mode == EditMode.INCOME) {
                OutlinedTextField(
                    value = f.notes,
                    onValueChange = vm::setNotes,
                    placeholder = { Text("Observação (opcional)", color = C.muted) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        unfocusedContainerColor = C.surface, focusedContainerColor = C.surface,
                        unfocusedBorderColor = C.line, focusedBorderColor = C.accent,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { if (it.isFocused) typing = true },
                )
            }

            f.error?.let { Text(it, color = C.danger, style = MaterialTheme.typography.bodyMedium) }
            Spacer(Modifier.height(4.dp))
        }

        if (!typing) Keypad(onKey = vm::key)
        Row(
            Modifier
                .fillMaxWidth()
                .background(if (typing) C.ground else C.track)
                .padding(start = 12.dp, end = 12.dp, bottom = 12.dp, top = if (typing) 8.dp else 0.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (!ui.isEditing) {
                Surface(onClick = { vm.save(andNew = true) }, shape = RoundedCornerShape(14.dp), color = C.surface, modifier = Modifier.height(52.dp)) {
                    Box(Modifier.padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                        Text("Salvar e novo", fontWeight = FontWeight.SemiBold, color = C.ink)
                    }
                }
            }
            val label = if (f.mode == EditMode.CARD && f.installments > 1 && !ui.isEditing) "Salvar ${f.installments} parcelas" else "Salvar"
            PrimaryButton(label, { vm.save(andNew = false) }, Modifier.weight(1f))
        }
    }

    if (pickDate) DatePickerDialogFor(f.date, onDismiss = { pickDate = false }, onPick = { vm.setDate(it); pickDate = false })

    when (sheet) {
        Sheet.NONE -> Unit
        Sheet.ACCOUNT, Sheet.TO_ACCOUNT -> OptionSheet(
            title = if (sheet == Sheet.TO_ACCOUNT) "Para qual conta" else if (f.mode == EditMode.TRANSFER) "De qual conta" else "Conta",
            options = ui.data.accounts.map { Option(it.id, it.name, it.color) },
            selected = if (sheet == Sheet.TO_ACCOUNT) f.toAccountId else f.accountId,
            empty = "Nenhuma conta cadastrada. Cadastre em Mais › Contas.",
            onPick = { id -> if (sheet == Sheet.TO_ACCOUNT) vm.setToAccount(id) else vm.setAccount(id); sheet = Sheet.NONE },
            onDismiss = { sheet = Sheet.NONE },
        )
        Sheet.CARD -> OptionSheet(
            title = "Cartão",
            options = ui.data.cards.map { Option(it.id, it.name, it.color) },
            selected = f.cardId,
            empty = "Nenhum cartão cadastrado. Cadastre em Mais › Cartões.",
            onPick = { vm.setCard(it); sheet = Sheet.NONE },
            onDismiss = { sheet = Sheet.NONE },
        )
        Sheet.CATEGORY -> CategoryPickerSheet(
            title = "Categoria",
            categories = ui.categories,
            selectedId = f.categoryId,
            onPick = { vm.setCategory(it); sheet = Sheet.NONE },
            onDismiss = { sheet = Sheet.NONE },
        )
        Sheet.REPEAT -> FormSheet("Repetir", { sheet = Sheet.NONE }) {
            val options = listOf<Frequency?>(null, Frequency.WEEKLY, Frequency.MONTHLY, Frequency.YEARLY)
            options.forEach { freq ->
                Surface(onClick = { vm.setRepeat(freq); sheet = Sheet.NONE }, color = Color.Transparent, shape = RoundedCornerShape(12.dp)) {
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = f.repeat == freq, onClick = { vm.setRepeat(freq); sheet = Sheet.NONE })
                        Column {
                            Text(repeatLabel(freq), fontWeight = FontWeight.SemiBold, color = C.ink)
                            if (freq != null) Text(Recurrence.describe(f.date, freq) + " · vira uma recorrente", fontSize = 12.sp, color = C.muted)
                        }
                    }
                }
            }
        }
        Sheet.INSTALLMENTS -> FormSheet("Parcelamento", { sheet = Sheet.NONE }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("${f.installments}×", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = C.ink, style = NumberStyle)
                    ui.installmentHint?.let { Text(it, fontSize = 13.sp, color = C.muted) }
                }
                Stepper(f.installments, vm::setInstallments, min = maxOf(1, f.firstInstallment), max = 72)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1, 2, 3, 6, 10, 12).forEach { n ->
                    app.financas.ui.components.Pill("${n}×", f.installments == n, { vm.setInstallments(n) })
                }
            }
            PrimaryButton("Pronto", { sheet = Sheet.NONE }, Modifier.fillMaxWidth())
        }
        Sheet.PEOPLE -> FormSheet("Quem vai pagar", { sheet = Sheet.NONE }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Marque quem divide esta compra", fontSize = 13.sp, color = C.muted, modifier = Modifier.weight(1f))
                TextButton(onClick = vm::splitEvenly) { Text("Dividir igualmente") }
            }
            Column(Modifier.clip(RoundedCornerShape(14.dp)).background(C.surfaceAlt)) {
                f.splits.forEachIndexed { i, row ->
                    val person = ui.data.personById[row.personId] ?: return@forEachIndexed
                    if (i > 0) HorizontalDivider(color = C.line)
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Checkbox(checked = row.selected, onCheckedChange = { vm.togglePerson(row.personId) })
                        Avatar(person.name, person.color, 30.dp)
                        Text(person.name, fontWeight = FontWeight.SemiBold, color = C.ink, modifier = Modifier.weight(1f))
                        if (row.selected) {
                            OutlinedTextField(
                                value = row.shareText,
                                onValueChange = { vm.setShare(row.personId, it) },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyMedium.merge(NumberStyle).copy(textAlign = TextAlign.End, color = C.ink),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.width(118.dp),
                            )
                        }
                    }
                }
            }
            if (f.customShares && f.cents > 0 && ui.sharesSum != f.cents) {
                Text("Soma das partes: ${Money.format(ui.sharesSum)} de ${Money.format(f.cents)}", color = C.out, fontSize = 13.sp)
            }
            PrimaryButton("Pronto", { sheet = Sheet.NONE }, Modifier.fillMaxWidth())
        }
    }

    if (confirmDelete) {
        ConfirmDialog(
            title = "Excluir lançamento?",
            text = if (f.mode == EditMode.CARD && f.installments > 1) "Todas as parcelas desta compra serão excluídas." else "Esta ação não pode ser desfeita.",
            onConfirm = { confirmDelete = false; vm.delete() },
            onDismiss = { confirmDelete = false },
        )
    }
}

private fun repeatLabel(f: Frequency?) = when (f) {
    null -> "Não repete"
    Frequency.WEEKLY -> "Toda semana"
    Frequency.MONTHLY -> "Todo mês"
    Frequency.YEARLY -> "Todo ano"
}

private data class Field(val label: String, val value: String, val icon: ImageVector, val tint: Color, val bg: Color, val action: () -> Unit)

@Composable
private fun FieldsGrid(ui: EditUi, onDate: () -> Unit, onSheet: (Sheet) -> Unit) {
    val f = ui.form
    val d = ui.data
    val today = LocalDate.now()
    val dateText = when (f.date) {
        today -> "Hoje, ${Dates.dayMonth(f.date)}"
        today.minusDays(1) -> "Ontem, ${Dates.dayMonth(f.date)}"
        else -> Dates.full(f.date)
    }
    val cat = f.categoryId?.let { d.categoryById[it] }
    val account = f.accountId?.let { d.accountById[it] }
    val catField = Field(
        "Categoria", cat?.name ?: "Escolher", categoryIcon(cat?.name),
        cat?.let { lift(Color(it.color)) } ?: C.warn, cat?.let { Color(it.color).copy(alpha = if (C.isDark) 0.22f else 0.12f) } ?: C.warnSoft,
    ) { onSheet(Sheet.CATEGORY) }
    val dateField = Field(if (f.mode == EditMode.CARD) "Data da compra" else "Data", dateText, Icons.Outlined.CalendarMonth, C.inkSoft, C.lineSoft, onDate)
    val fields = when (f.mode) {
        EditMode.EXPENSE, EditMode.INCOME -> listOfNotNull(
            dateField,
            Field("Conta", account?.name ?: "Escolher", Icons.Outlined.AccountBalance, account?.let { lift(Color(it.color)) } ?: C.inkSoft, C.lineSoft) { onSheet(Sheet.ACCOUNT) },
            catField,
            if (!ui.isEditing) Field("Repetir", repeatLabel(f.repeat), Icons.Outlined.Repeat, C.inkSoft, C.lineSoft) { onSheet(Sheet.REPEAT) } else null,
        )
        EditMode.CARD -> {
            val card = f.cardId?.let { d.cardById[it] }
            listOf(
                dateField,
                Field("Cartão", card?.name ?: "Escolher", Icons.Outlined.CreditCard, card?.let { lift(Color(it.color)) } ?: C.inkSoft, C.lineSoft) { onSheet(Sheet.CARD) },
                catField,
                Field("Parcelas", if (f.installments == 1) "À vista" else "${f.installments}×", Icons.Outlined.Layers, C.income, C.incomeSoft) { onSheet(Sheet.INSTALLMENTS) },
                Field("Quem paga", ui.peopleLabel, Icons.Outlined.Group, C.accentText, C.accentSoft) { onSheet(Sheet.PEOPLE) },
            )
        }
        EditMode.TRANSFER -> {
            val to = f.toAccountId?.let { d.accountById[it] }
            listOf(
                dateField,
                Field("De", account?.name ?: "Escolher", Icons.Outlined.AccountBalance, account?.let { lift(Color(it.color)) } ?: C.inkSoft, C.lineSoft) { onSheet(Sheet.ACCOUNT) },
                Field("Para", to?.name ?: "Escolher", Icons.AutoMirrored.Outlined.ArrowForward, to?.let { lift(Color(it.color)) } ?: C.inkSoft, C.lineSoft) { onSheet(Sheet.TO_ACCOUNT) },
            )
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        fields.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { field -> FieldChip(field, Modifier.weight(1f)) }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
    if (f.mode == EditMode.TRANSFER) {
        Text("Transferências entre suas contas não contam como gasto nem como entrada.", fontSize = 12.sp, color = C.muted)
    }
}

@Composable
private fun FieldChip(field: Field, modifier: Modifier) {
    Surface(onClick = field.action, shape = RoundedCornerShape(14.dp), color = C.surface, modifier = modifier.height(56.dp)) {
        Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            IconTile(field.icon, field.tint, field.bg, 32.dp, 10.dp)
            Column {
                Text(field.label, fontSize = 11.sp, color = C.muted)
                Text(field.value, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = C.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun Keypad(onKey: (String) -> Unit) {
    val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "00", "0", "del")
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
            .background(C.track)
            .padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        keys.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { k ->
                    Surface(
                        onClick = { onKey(k) },
                        shape = RoundedCornerShape(14.dp),
                        color = C.surface,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .semantics { contentDescription = if (k == "del") "Apagar" else k },
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (k == "del") Icon(Icons.AutoMirrored.Outlined.Backspace, null, tint = C.ink)
                            else Text(k, fontSize = 22.sp, fontWeight = FontWeight.Medium, color = C.ink)
                        }
                    }
                }
            }
        }
    }
}

private data class Option(val id: Long, val name: String, val color: Int)

@Composable
private fun OptionSheet(title: String, options: List<Option>, selected: Long?, empty: String, onPick: (Long) -> Unit, onDismiss: () -> Unit) {
    FormSheet(title, onDismiss) {
        if (options.isEmpty()) Text(empty, color = C.muted)
        options.forEach { o ->
            Surface(onClick = { onPick(o.id) }, color = if (o.id == selected) C.accentSoft else C.surfaceAlt, shape = RoundedCornerShape(14.dp)) {
                Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(14.dp).clip(CircleShape).background(lift(Color(o.color))))
                    Text(o.name, fontWeight = FontWeight.SemiBold, color = C.ink, modifier = Modifier.weight(1f))
                    if (o.id == selected) Icon(Icons.AutoMirrored.Outlined.Label, null, tint = C.accentText, modifier = Modifier.size(0.dp))
                }
            }
        }
    }
}
