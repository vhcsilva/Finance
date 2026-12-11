package app.financas.ui.pluggy

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.financas.domain.Dates
import app.financas.domain.pluggy.PluggyPlanner
import app.financas.ui.components.BottomActions
import app.financas.ui.components.IconTile
import app.financas.ui.components.Pill
import app.financas.ui.components.PrimaryButton
import app.financas.ui.components.SecondaryButton
import app.financas.ui.components.Segmented
import app.financas.ui.components.StatusPill
import app.financas.ui.components.SwitchRow
import app.financas.ui.components.money
import app.financas.ui.containerViewModelFactory
import app.financas.ui.importer.CandidateCard
import app.financas.ui.importer.CandidateEditor
import app.financas.ui.navigation.Routes
import app.financas.ui.theme.C
import java.time.LocalDate

private val MONTHS = listOf(1, 3, 6, 12)

@Composable
fun PluggySyncScreen(onBack: () -> Unit, navigate: (String) -> Unit) {
    val vm: PluggySyncViewModel = viewModel(factory = containerViewModelFactory { c, _ -> PluggySyncViewModel(c) })
    val state by vm.ui.collectAsStateWithLifecycle()
    val ui = state ?: return
    val step = ui.form.step

    BackHandler(enabled = step == SyncStep.REVIEW) { vm.back() }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 4.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { if (step == SyncStep.REVIEW) vm.back() else onBack() }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Voltar", tint = C.ink)
            }
            Column {
                Text("Sincronizar", style = MaterialTheme.typography.titleLarge, color = C.ink)
                Text(
                    when (step) {
                        SyncStep.MAP -> "1 de 2 · Contas e cartões"
                        SyncStep.REVIEW -> "2 de 2 · Conferir lançamentos"
                        else -> "Open Finance · Pluggy"
                    },
                    fontSize = 12.sp, color = C.muted,
                )
            }
        }
        Column(Modifier.weight(1f)) {
            when (step) {
                SyncStep.LOADING, SyncStep.FETCHING, SyncStep.SAVING -> Busy(ui.form.progress)
                SyncStep.FAILED -> Failed(ui.form.error, onRetry = vm::loadAccounts, onSettings = onBack)
                SyncStep.MAP -> MapStep(ui, vm)
                SyncStep.REVIEW -> ReviewStep(ui, vm)
                SyncStep.DONE -> Done(ui, navigate)
            }
        }
        when (step) {
            SyncStep.MAP -> BottomActions {
                PrimaryButton("Buscar lançamentos", vm::fetch, Modifier.weight(1f), enabled = ui.form.sections.any { it.target != SyncTarget.Skip })
            }
            SyncStep.REVIEW -> BottomActions {
                SecondaryButton("Voltar", vm::back, Modifier.weight(0.6f))
                val n = ui.selected
                PrimaryButton(if (n == 0) "Atualizar saldos" else "Importar $n", vm::commit, Modifier.weight(1f))
            }
            else -> Unit
        }
    }

    val editingId = ui.form.editing
    if (editingId != null) {
        val section = ui.active.firstOrNull { s -> s.candidates.any { it.candidate.id == editingId } }
        val c = section?.candidates?.first { it.candidate.id == editingId }?.candidate
        if (section != null && c != null) {
            CandidateEditor(ui.data, c, section.isCard, { t -> vm.updateCandidate(editingId, t) }, { vm.edit(null) })
        }
    }
}

@Composable
private fun Busy(text: String) {
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically)) {
        CircularProgressIndicator(color = C.accent)
        Text(text, color = C.inkSoft)
    }
}

@Composable
private fun Failed(error: String?, onRetry: () -> Unit, onSettings: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
    ) {
        Icon(Icons.Outlined.CloudOff, null, tint = C.warn, modifier = Modifier.size(52.dp))
        Text("Não foi possível sincronizar", style = MaterialTheme.typography.titleLarge, color = C.ink)
        Text(error ?: "Erro desconhecido", color = C.inkSoft, textAlign = TextAlign.Center)
        PrimaryButton("Tentar de novo", onRetry, Modifier.fillMaxWidth())
        SecondaryButton("Revisar credenciais", onSettings, Modifier.fillMaxWidth())
    }
}

// ---------- Passo 1: para onde vai cada conta ----------

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MapStep(ui: SyncUi, vm: PluggySyncViewModel) {
    LazyColumn(contentPadding = PaddingValues(bottom = 16.dp)) {
        item {
            Text(
                "Escolha onde cada conta do banco vai aparecer no app. Da próxima vez isso já vem pronto.",
                fontSize = 14.sp, color = C.inkSoft, modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
            )
        }
        items(ui.form.sections, key = { it.remote.id }) { sec ->
            val r = sec.remote
            val link = PluggyPlanner.linkId(r.id)
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).clip(RoundedCornerShape(20.dp)).background(C.surface).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    IconTile(
                        if (r.isCard) Icons.Outlined.CreditCard else Icons.Outlined.AccountBalance,
                        if (r.isCard) C.out else C.accentText, if (r.isCard) C.outSoft else C.accentSoft, 40.dp, 12.dp,
                    )
                    Column(Modifier.weight(1f)) {
                        Text(PluggySyncViewModel.displayName(sec), fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = C.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            (if (r.isCard) "Cartão de crédito" else "Conta") + (r.number?.takeLast(4)?.let { " ··$it" } ?: ""),
                            fontSize = 12.sp, color = C.muted,
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(money(r.balanceCents), fontWeight = FontWeight.Bold, color = C.ink)
                        Text(if (r.isCard) "fatura atual" else "saldo", fontSize = 11.sp, color = C.muted)
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill(if (r.isCard) "Novo cartão" else "Nova conta", sec.target == SyncTarget.New, { vm.setTarget(r.id, SyncTarget.New) })
                    if (r.isCard) {
                        ui.data.cards.filter { it.ofxAccountId == null || it.ofxAccountId == link || !it.ofxAccountId.startsWith(PluggyPlanner.ID_PREFIX) }.forEach { card ->
                            Pill(card.name, sec.target == SyncTarget.Existing(card.id), { vm.setTarget(r.id, SyncTarget.Existing(card.id)) })
                        }
                    } else {
                        ui.data.accounts.filter { it.ofxAccountId == null || it.ofxAccountId == link || !it.ofxAccountId.startsWith(PluggyPlanner.ID_PREFIX) }.forEach { acc ->
                            Pill(acc.name, sec.target == SyncTarget.Existing(acc.id), { vm.setTarget(r.id, SyncTarget.Existing(acc.id)) })
                        }
                    }
                    Pill("Não importar", sec.target == SyncTarget.Skip, { vm.setTarget(r.id, SyncTarget.Skip) })
                }
            }
        }
        if (ui.hasNewLinks) {
            item { GroupTitle("Período da primeira importação") }
            item {
                Group {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Segmented(MONTHS.map { if (it == 1) "1 mês" else "$it meses" }, MONTHS.indexOf(ui.form.months), { vm.setMonths(MONTHS[it]) }, Modifier.fillMaxWidth())
                        Text("Nas próximas vezes o app busca só o que é novo.", fontSize = 12.sp, color = C.muted)
                    }
                }
            }
        }
        item { GroupTitle("Opções") }
        item {
            Group {
                SwitchRow("Saldo igual ao do banco", "Ajusta o saldo inicial das contas", ui.form.adjustBalance, vm::setAdjustBalance)
                HorizontalDivider(color = C.lineSoft)
                SwitchRow("Faturas vencidas como pagas", "Marca como paga cada fatura que já venceu", ui.form.markPaidBills, vm::setMarkPaid)
                HorizontalDivider(color = C.lineSoft)
                SwitchRow("Sugerir categorias", "Pelo seu histórico e pela categoria do banco", ui.form.suggestCategories, vm::setSuggest)
            }
        }
        ui.form.error?.let { item { Text(it, color = C.danger, modifier = Modifier.padding(20.dp)) } }
    }
}

// ---------- Passo 2: conferir ----------

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReviewStep(ui: SyncUi, vm: PluggySyncViewModel) {
    val today = LocalDate.now()
    LazyColumn(contentPadding = PaddingValues(bottom = 16.dp)) {
        item {
            Row(Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Stat(ui.selected.toString(), "Novas", C.ink, Modifier.weight(1f))
                Stat(ui.withoutCategory.toString(), "Sem categoria", C.warn, Modifier.weight(1f))
                Stat(ui.duplicates.toString(), "Já no app", C.muted, Modifier.weight(1f))
            }
        }
        ui.active.forEach { sec ->
            item(key = "h" + sec.remote.id) {
                val sel = sec.candidates.count { it.candidate.selected }
                Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 20.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (sec.isCard) Icons.Outlined.CreditCard else Icons.Outlined.AccountBalance, null, tint = C.muted, modifier = Modifier.size(18.dp))
                    Column(Modifier.weight(1f).padding(start = 8.dp)) {
                        Text(targetName(ui, sec), fontWeight = FontWeight.Bold, color = C.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("$sel de ${sec.candidates.size} selecionadas", fontSize = 12.sp, color = C.muted)
                    }
                    if (sec.candidates.isNotEmpty()) {
                        val all = sel == sec.candidates.count { it.candidate.ignoredReason == null && !it.candidate.duplicate }
                        TextButton(onClick = { vm.setSectionSelected(sec.remote.id, !all) }) {
                            Text(if (all) "Desmarcar" else "Marcar todas", color = C.accentText)
                        }
                    }
                }
            }
            item(key = "s" + sec.remote.id) { SectionSummary(ui, sec, vm.paidInvoices(sec, today), today) }
            if (sec.error != null) {
                item(key = "e" + sec.remote.id) { Text(sec.error, color = C.danger, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) }
            } else if (sec.candidates.isEmpty()) {
                item(key = "z" + sec.remote.id) { Text("Nenhum lançamento novo no período.", color = C.muted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) }
            }
            items(sec.candidates.sortedByDescending { it.candidate.date }, key = { "c" + it.candidate.id }) { p ->
                Column {
                    CandidateCard(ui.data, p.candidate, sec.isCard, showInstallment = true, onToggle = { vm.toggle(p.candidate.id) }, onOpen = { vm.edit(p.candidate.id) })
                    if (sec.isCard && p.invoice != null && p.candidate.selected) {
                        Text(
                            "Fatura ${Dates.monthShortYear(p.invoice)}", fontSize = 11.sp, color = C.muted,
                            modifier = Modifier.padding(start = 64.dp, bottom = 2.dp),
                        )
                    }
                }
            }
        }
        ui.form.error?.let { item { Text(it, color = C.danger, modifier = Modifier.padding(20.dp)) } }
    }
}

private fun targetName(ui: SyncUi, sec: SyncSection): String = when (val t = sec.target) {
    is SyncTarget.Existing -> if (sec.isCard) ui.data.cardById[t.id]?.name ?: "" else ui.data.accountById[t.id]?.name ?: ""
    else -> PluggySyncViewModel.displayName(sec) + if (sec.isCard) " (novo cartão)" else " (nova conta)"
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SectionSummary(ui: SyncUi, sec: SyncSection, paid: Map<java.time.YearMonth, LocalDate>, today: LocalDate) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).clip(RoundedCornerShape(16.dp)).background(C.surfaceAlt).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (!sec.isCard) {
            val local = (sec.target as? SyncTarget.Existing)?.let { ui.data.accountBalance(it.id) }
            Line("Saldo no banco", money(sec.remote.balanceCents))
            if (local != null) Line("Saldo hoje no app", money(local))
            if (ui.form.adjustBalance) Text("Depois de importar, o saldo no app fica igual ao do banco.", fontSize = 12.sp, color = C.muted)
        } else {
            Line("Fecha dia ${sec.closingDay} · vence dia ${sec.dueDay}", "")
            sec.remote.creditLimitCents?.let { limit ->
                Line("Limite", money(limit) + (sec.remote.availableLimitCents?.let { " · ${money(it)} livre" } ?: ""))
            }
            val bills = sec.bills.sortedByDescending { it.dueDate }.take(4)
            if (bills.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    bills.forEach { b ->
                        val inv = PluggyPlanner.billInvoice(b, sec.closingDay, sec.dueDay)
                        val isPaid = inv in paid && ui.form.markPaidBills
                        StatusPill(
                            "${Dates.monthShortYear(inv)} · ${money(b.total)} · " + when {
                                isPaid -> "paga"
                                b.dueDate.isBefore(today) -> "vencida"
                                else -> "vence ${Dates.dayMonth(b.dueDate)}"
                            },
                            if (isPaid) C.accentSoft else C.warnSoft,
                            if (isPaid) C.accentText else C.warn,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Line(label: String, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, fontSize = 13.sp, color = C.inkSoft, modifier = Modifier.weight(1f))
        Text(value, fontSize = 13.sp, color = C.ink, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun Stat(value: String, label: String, color: androidx.compose.ui.graphics.Color, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(16.dp)).background(C.surface).padding(horizontal = 12.dp, vertical = 10.dp)) {
        Text(value, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = color)
        Text(label, fontSize = 11.sp, color = C.muted)
    }
}

// ---------- Concluído ----------

@Composable
private fun Done(ui: SyncUi, navigate: (String) -> Unit) {
    val r = ui.form.result ?: return
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
    ) {
        Icon(Icons.Outlined.CheckCircle, null, tint = C.accent, modifier = Modifier.size(56.dp))
        Text(
            if (r.transactions == 0) "Tudo em dia" else "${r.transactions} lançamento${if (r.transactions == 1) "" else "s"} importado${if (r.transactions == 1) "" else "s"}",
            style = MaterialTheme.typography.titleLarge, color = C.ink,
        )
        val parts = buildList {
            if (r.newAccounts > 0) add("${r.newAccounts} conta${if (r.newAccounts == 1) "" else "s"} criada${if (r.newAccounts == 1) "" else "s"}")
            if (r.newCards > 0) add("${r.newCards} cart${if (r.newCards == 1) "ão criado" else "ões criados"}")
            if (r.paidInvoices > 0) add("faturas vencidas marcadas como pagas")
            if (ui.form.adjustBalance) add("saldos iguais aos do banco")
        }
        if (parts.isNotEmpty()) Text(parts.joinToString(" · ").replaceFirstChar { it.uppercase() }, color = C.muted, textAlign = TextAlign.Center)
        PrimaryButton("Ir para o início", { navigate(Routes.HOME) }, Modifier.fillMaxWidth())
        SecondaryButton("Ver cartões", { navigate(Routes.CARDS_TAB) }, Modifier.fillMaxWidth())
    }
}
