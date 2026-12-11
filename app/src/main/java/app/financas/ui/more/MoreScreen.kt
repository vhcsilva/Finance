package app.financas.ui.more

import android.Manifest
import android.content.Context
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import app.financas.AppContainer
import app.financas.data.Backup
import app.financas.data.Snapshot
import app.financas.data.ThemeMode
import app.financas.domain.Money
import app.financas.domain.Recurrence
import app.financas.domain.TxType
import app.financas.reminders.Reminders
import app.financas.ui.LocalSnackbar
import app.financas.ui.components.ConfirmDialog
import app.financas.ui.components.NavRow
import app.financas.ui.components.Segmented
import app.financas.ui.components.SwitchRow
import app.financas.ui.containerViewModelFactory
import app.financas.ui.navigation.Routes
import app.financas.ui.pluggy.statusLine
import app.financas.ui.theme.C
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.temporal.ChronoUnit

class MoreViewModel(val container: AppContainer) : ViewModel() {
    val data: StateFlow<Snapshot?> = container.repository.snapshot.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val prefs = container.prefs
    val pluggy = container.pluggy.settings

    fun backupJson(): String? = data.value?.let(Backup::toJson)

    suspend fun restore(json: String): String = try {
        container.repository.replaceAll(Backup.fromJson(json))
        container.repository.ensureSeed()
        "Backup restaurado"
    } catch (e: Exception) {
        e.message ?: "Não foi possível restaurar"
    }

    fun clearAll(onDone: () -> Unit) = viewModelScope.launch {
        container.repository.clearAll()
        container.pluggy.clear()
        onDone()
    }
}

@Composable
fun MoreScreen(onBack: () -> Unit, navigate: (String) -> Unit) {
    val vm: MoreViewModel = viewModel(factory = containerViewModelFactory { c, _ -> MoreViewModel(c) })
    val dataState by vm.data.collectAsStateWithLifecycle()
    val data = dataState ?: return
    val theme by vm.prefs.theme.collectAsStateWithLifecycle()
    val hideOnOpen by vm.prefs.hideOnOpen.collectAsStateWithLifecycle()
    val biometric by vm.prefs.biometric.collectAsStateWithLifecycle()
    val reminders by vm.prefs.reminders.collectAsStateWithLifecycle()
    val lastBackup by vm.prefs.lastBackup.collectAsStateWithLifecycle()
    val pluggy by vm.pluggy.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = LocalSnackbar.current
    var pendingRestore by remember { mutableStateOf<String?>(null) }
    var confirmClear by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(message) {
        message?.let { snackbar.showSnackbar(it); message = null }
    }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val json = vm.backupJson()
        if (uri != null && json != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    runCatching { context.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray(Charsets.UTF_8)) } }.isSuccess
                }
                if (ok) vm.prefs.markBackup()
                message = if (ok) "Backup salvo" else "Não foi possível salvar o backup"
            }
        }
    }
    val restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val text = withContext(Dispatchers.IO) {
                    runCatching { context.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) } }.getOrNull()
                }
                if (text == null) message = "Não foi possível ler o arquivo" else pendingRestore = text
            }
        }
    }
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            vm.prefs.setReminders(true)
            Reminders.schedule(context)
        } else {
            message = "Sem permissão de notificação, os lembretes não aparecem"
        }
    }

    val me = data.me
    val monthly = data.recurring.filter { it.type == TxType.OUT }.sumOf { Recurrence.monthlyEstimate(it.amount, it.frequency) }
    val backupDays = lastBackup?.let { ChronoUnit.DAYS.between(it, LocalDate.now()) }

    LazyColumn(contentPadding = PaddingValues(bottom = 32.dp)) {
        item {
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 4.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Voltar", tint = C.ink) }
                Text("Mais", style = MaterialTheme.typography.titleLarge, color = C.ink)
            }
        }
        item {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(RoundedCornerShape(20.dp)).background(C.surface).padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(Modifier.size(52.dp).clip(CircleShape).background(C.deep), contentAlignment = Alignment.Center) {
                    Text((me?.name ?: "Eu").take(1).uppercase(), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                }
                Column(Modifier.weight(1f)) {
                    Text(me?.name ?: "Eu", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = C.ink)
                    Text("Seus dados ficam só neste aparelho", fontSize = 12.sp, color = C.muted)
                }
                TextButton(onClick = { navigate(Routes.PEOPLE) }) { Text("Editar", color = C.accentText) }
            }
        }
        item { GroupTitle("Cadastros") }
        item {
            Group {
                NavRow(Icons.Outlined.AccountBalance, Color(0xFF8B5CF6), Color(0xFF8B5CF6).copy(alpha = 0.14f), "Contas",
                    "${data.accounts.size} conta${if (data.accounts.size == 1) "" else "s"} · ${Money.format(data.totalBalance)}", { navigate(Routes.ACCOUNTS) })
                Divider()
                NavRow(Icons.Outlined.CreditCard, C.inkSoft, C.lineSoft, "Cartões", "${data.cards.size} cart${if (data.cards.size == 1) "ão" else "ões"}", { navigate(Routes.CARDS) })
                Divider()
                NavRow(Icons.Outlined.Repeat, C.warn, C.outSoft, "Recorrentes",
                    "${data.recurring.size} ativa${if (data.recurring.size == 1) "" else "s"}" + if (monthly > 0) " · ${Money.compact(monthly)}/mês em contas" else "", { navigate(Routes.RECURRING) })
                Divider()
                NavRow(Icons.AutoMirrored.Outlined.Label, C.accentText, C.accentSoft, "Categorias", "${data.categories.size} categorias", { navigate(Routes.CATEGORIES) })
                Divider()
                NavRow(Icons.Outlined.Group, C.income, C.incomeSoft, "Pessoas", data.people.joinToString(", ") { it.name }, { navigate(Routes.PEOPLE) })
            }
        }
        item { GroupTitle("Open Finance") }
        item {
            Group {
                NavRow(
                    Icons.Outlined.Sync, C.accentText, C.accentSoft, "Integração Pluggy", statusLine(pluggy),
                    { navigate(Routes.PLUGGY) },
                )
                if (pluggy.configured && pluggy.items.isNotEmpty()) {
                    Divider()
                    NavRow(Icons.Outlined.CloudDownload, C.income, C.incomeSoft, "Sincronizar agora", "Contas, saldos, cartões e faturas", { navigate(Routes.PLUGGY_SYNC) })
                }
            }
        }
        item { GroupTitle("Dados") }
        item {
            Group {
                NavRow(Icons.Outlined.FileUpload, C.inkSoft, C.lineSoft, "Importar extrato", "OFX ou CSV de conta e cartão", { navigate(Routes.IMPORT) })
                Divider()
                NavRow(
                    Icons.Outlined.FileDownload, C.warn, C.outSoft, "Fazer backup agora",
                    when {
                        backupDays == null -> "Você ainda não fez nenhum backup"
                        backupDays == 0L -> "Último backup hoje"
                        else -> "Último backup há $backupDays dia${if (backupDays == 1L) "" else "s"}"
                    },
                    { exportLauncher.launch("financas-backup-${LocalDate.now()}.json") },
                    subtitleColor = if (backupDays == null || backupDays > 14) C.warn else C.muted,
                )
                Divider()
                NavRow(Icons.Outlined.Restore, C.inkSoft, C.lineSoft, "Restaurar backup", "Substitui os dados atuais", {
                    restoreLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
                })
                Divider()
                NavRow(Icons.Outlined.DeleteForever, C.danger, C.outSoft, "Apagar todos os dados", "Contas, cartões, lançamentos e cadastros", { confirmClear = true })
            }
        }
        item { GroupTitle("Preferências") }
        item {
            Group {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Tema", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = C.ink)
                    Segmented(listOf("Sistema", "Claro", "Escuro"), theme.ordinal, { vm.prefs.setTheme(ThemeMode.entries[it]) }, Modifier.fillMaxWidth())
                }
                Divider()
                SwitchRow("Ocultar valores ao abrir", "Mostra R$ •••• até você tocar no olho", hideOnOpen) { vm.prefs.setHideOnOpen(it) }
                Divider()
                val canBio = remember { canUseBiometric(context) }
                SwitchRow(
                    "Bloquear com digital",
                    if (canBio) "Pede digital ou bloqueio de tela ao abrir" else "Configure um bloqueio de tela no aparelho para usar",
                    biometric && canBio,
                ) { on -> if (canBio) vm.prefs.setBiometric(on) }
                Divider()
                SwitchRow("Lembrar vencimentos", "Aviso 3 dias antes de faturas e recorrentes", reminders) { on ->
                    if (!on) {
                        vm.prefs.setReminders(false)
                        Reminders.cancel(context)
                    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !Reminders.canNotify(context)) {
                        notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        vm.prefs.setReminders(true)
                        Reminders.schedule(context)
                    }
                }
            }
        }
        item {
            Text("Finanças 2.1 · dados guardados apenas neste aparelho", fontSize = 12.sp, color = C.muted, modifier = Modifier.padding(horizontal = 24.dp, vertical = 18.dp))
        }
    }

    pendingRestore?.let { text ->
        ConfirmDialog(
            title = "Restaurar backup?",
            text = "Todos os dados atuais serão substituídos pelos do arquivo.",
            confirmLabel = "Restaurar",
            onConfirm = {
                pendingRestore = null
                scope.launch { message = vm.restore(text) }
            },
            onDismiss = { pendingRestore = null },
        )
    }
    if (confirmClear) {
        ClearDataDialog(
            onBackup = { confirmClear = false; exportLauncher.launch("financas-backup-${LocalDate.now()}.json") },
            onConfirm = { confirmClear = false; vm.clearAll { message = "Todos os dados foram apagados" } },
            onDismiss = { confirmClear = false },
        )
    }
}

private fun canUseBiometric(context: Context): Boolean =
    BiometricManager.from(context).canAuthenticate(
        BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL
    ) == BiometricManager.BIOMETRIC_SUCCESS

@Composable
private fun ClearDataDialog(onBackup: () -> Unit, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    var typed by remember { mutableStateOf("") }
    val ok = typed.trim().equals("APAGAR", ignoreCase = true)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = C.surface,
        title = { Text("Apagar todos os dados?", color = C.ink) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Contas, cartões, lançamentos, recorrentes, categorias, pessoas e a integração Open Finance serão apagados deste aparelho. Isso não pode ser desfeito.",
                    color = C.inkSoft,
                )
                TextButton(onClick = onBackup, contentPadding = PaddingValues(0.dp)) { Text("Fazer um backup antes", color = C.accentText) }
                Text("Para confirmar, digite APAGAR:", fontSize = 13.sp, color = C.muted)
                OutlinedTextField(value = typed, onValueChange = { typed = it }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = { TextButton(onClick = onConfirm, enabled = ok) { Text("Apagar tudo", color = if (ok) C.danger else C.muted) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar", color = C.ink) } },
    )
}

@Composable
private fun GroupTitle(text: String) {
    Text(
        text.uppercase(), fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp, color = C.muted,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 8.dp),
    )
}

@Composable
private fun Group(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(RoundedCornerShape(20.dp)).background(C.surface)) { content() }
}

@Composable
private fun Divider() = HorizontalDivider(color = C.lineSoft, modifier = Modifier.padding(start = 66.dp))
