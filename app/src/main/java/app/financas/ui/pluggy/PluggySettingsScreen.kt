package app.financas.ui.pluggy

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import app.financas.AppContainer
import app.financas.pluggy.PluggyAccount
import app.financas.pluggy.PluggyClient
import app.financas.pluggy.PluggyException
import app.financas.pluggy.PluggyItem
import app.financas.pluggy.PluggySettings
import app.financas.ui.LocalSnackbar
import app.financas.ui.components.ConfirmDialog
import app.financas.ui.components.IconTile
import app.financas.ui.components.PrimaryButton
import app.financas.ui.components.SecondaryButton
import app.financas.ui.components.StatusPill
import app.financas.ui.components.money
import app.financas.ui.containerViewModelFactory
import app.financas.ui.navigation.Routes
import app.financas.ui.theme.C
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PluggyForm(
    val clientId: String = "",
    val clientSecret: String = "",
    val items: List<PluggyItem> = emptyList(),
    val newItem: String = "",
    val newItemError: String? = null,
    val testing: Boolean = false,
    val error: String? = null,
    val accounts: Map<String, List<PluggyAccount>> = emptyMap(),
    val itemErrors: Map<String, String> = emptyMap(),
    val dirty: Boolean = false,
)

class PluggySettingsViewModel(private val container: AppContainer) : ViewModel() {
    private val store = container.pluggy
    private val client = container.pluggyClient
    val saved: StateFlow<PluggySettings> = store.settings

    private val _form = MutableStateFlow(store.settings.value.let { PluggyForm(it.clientId, it.clientSecret, it.items) })
    val form: StateFlow<PluggyForm> = _form.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()
    fun messageShown() { _message.value = null }

    fun setClientId(v: String) = _form.update { it.copy(clientId = v.trim(), dirty = true, error = null) }
    fun setSecret(v: String) = _form.update { it.copy(clientSecret = v.trim(), dirty = true, error = null) }
    fun setNewItem(v: String) = _form.update { it.copy(newItem = v, newItemError = null) }

    /** Aceita um ou vários IDs colados de uma vez (separados por vírgula, espaço ou linha). */
    fun addItems() = _form.update { f ->
        val parts = f.newItem.split(Regex("[,;\\s]+")).map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.isEmpty()) return@update f
        val invalid = parts.filterNot(PluggyClient::isItemId)
        if (invalid.isNotEmpty()) return@update f.copy(newItemError = "Item ID inválido. Ele tem o formato 8-4-4-4-12, ex.: 1a2b3c4d-…")
        val existing = f.items.map { it.id.lowercase() }.toSet()
        val added = parts.map { it.lowercase() }.distinct().filter { it !in existing }.map { PluggyItem(it) }
        f.copy(items = f.items + added, newItem = "", newItemError = null, dirty = true)
    }

    fun removeItem(id: String) = _form.update { f ->
        f.copy(items = f.items.filterNot { it.id == id }, accounts = f.accounts - id, itemErrors = f.itemErrors - id, dirty = true)
    }

    private fun persist(f: PluggyForm) = store.update { it.copy(clientId = f.clientId, clientSecret = f.clientSecret, items = f.items) }

    fun save() {
        val f = _form.value
        if (f.clientId.isBlank() || f.clientSecret.isBlank()) {
            _form.update { it.copy(error = "Informe o Client ID e o Client Secret.") }
            return
        }
        persist(f)
        _form.update { it.copy(dirty = false) }
        _message.value = "Integração salva"
    }

    /** Salva, autentica e consulta cada banco conectado. */
    fun test() {
        val f = _form.value
        if (f.clientId.isBlank() || f.clientSecret.isBlank()) {
            _form.update { it.copy(error = "Informe o Client ID e o Client Secret.") }
            return
        }
        persist(f)
        _form.update { it.copy(testing = true, error = null, dirty = false, itemErrors = emptyMap()) }
        viewModelScope.launch {
            val apiKey = try {
                client.authenticate(f.clientId, f.clientSecret)
            } catch (e: PluggyException) {
                _form.update { it.copy(testing = false, error = e.message) }
                return@launch
            }
            val accounts = mutableMapOf<String, List<PluggyAccount>>()
            val errors = mutableMapOf<String, String>()
            val items = f.items.map { item ->
                try {
                    val info = client.item(apiKey, item.id)
                    accounts[item.id] = client.accounts(apiKey, item.id)
                    item.copy(name = info.connectorName ?: item.name, status = info.status)
                } catch (e: PluggyException) {
                    errors[item.id] = e.message ?: "Erro"
                    item.copy(status = "ERROR")
                }
            }
            store.update { it.copy(items = items, lastTestOk = if (errors.isEmpty()) System.currentTimeMillis() else it.lastTestOk) }
            _form.update { it.copy(testing = false, items = items, accounts = accounts, itemErrors = errors) }
            _message.value = when {
                items.isEmpty() -> "Credenciais OK. Agora adicione o Item ID dos seus bancos."
                errors.isEmpty() -> "Conexão OK com ${items.size} banco${if (items.size == 1) "" else "s"}"
                else -> "${errors.size} banco${if (errors.size == 1) "" else "s"} com problema"
            }
        }
    }

    fun removeIntegration() {
        store.clear()
        _form.value = PluggyForm()
        _message.value = "Integração removida deste aparelho"
    }
}

@Composable
fun PluggySettingsScreen(onBack: () -> Unit, navigate: (String) -> Unit) {
    val vm: PluggySettingsViewModel = viewModel(factory = containerViewModelFactory { c, _ -> PluggySettingsViewModel(c) })
    val f by vm.form.collectAsStateWithLifecycle()
    val saved by vm.saved.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val snackbar = LocalSnackbar.current
    val uri = LocalUriHandler.current
    var showSecret by remember { mutableStateOf(false) }
    var confirmRemove by remember { mutableStateOf(false) }

    LaunchedEffect(message) { message?.let { snackbar.showSnackbar(it); vm.messageShown() } }

    val canSync = saved.configured && saved.items.isNotEmpty() && !f.dirty

    LazyColumn(contentPadding = PaddingValues(bottom = 32.dp)) {
        item {
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 4.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Voltar", tint = C.ink) }
                Text("Open Finance", style = MaterialTheme.typography.titleLarge, color = C.ink)
            }
        }

        // Situação
        item {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(RoundedCornerShape(22.dp)).background(C.deep).padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(42.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                        Icon(Icons.Outlined.Sync, null, tint = Color.White)
                    }
                    Column(Modifier.weight(1f)) {
                        Text("Pluggy · Meu Pluggy", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                        Text(statusLine(saved), color = C.deepMuted, fontSize = 13.sp)
                    }
                }
                if (canSync) {
                    PrimaryButton("Sincronizar agora", { navigate(Routes.PLUGGY_SYNC) }, Modifier.fillMaxWidth())
                } else {
                    Text(
                        if (!saved.configured) "Informe as credenciais da sua aplicação Pluggy e os bancos conectados no Meu Pluggy."
                        else if (saved.items.isEmpty()) "Adicione o Item ID de ao menos um banco para sincronizar."
                        else "Salve as alterações para sincronizar.",
                        color = C.deepMuted, fontSize = 13.sp,
                    )
                }
            }
        }

        // Como conectar
        if (!saved.configured) {
            item { GroupTitle("Como conectar") }
            item {
                Group {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        StepLine(1, "Conecte seus bancos e cartões no Meu Pluggy.")
                        StepLine(2, "No painel da Pluggy, abra sua aplicação e copie o Client ID e o Client Secret.")
                        StepLine(3, "No Meu Pluggy, em cada banco, use ⋮ › Copiar Item ID e cole aqui.")
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            LinkButton("Meu Pluggy") { uri.openUri("https://meu.pluggy.ai") }
                            LinkButton("Painel Pluggy") { uri.openUri("https://dashboard.pluggy.ai") }
                        }
                    }
                }
            }
        }

        // Credenciais
        item { GroupTitle("Credenciais da aplicação") }
        item {
            Group {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Field("Client ID", f.clientId, vm::setClientId, placeholder = "xxxxxxxx-xxxx-…", mono = true)
                    Field(
                        "Client Secret", f.clientSecret, vm::setSecret, placeholder = "Cole o Client Secret", mono = true,
                        hidden = !showSecret,
                        trailing = {
                            IconButton(onClick = { showSecret = !showSecret }) {
                                Icon(if (showSecret) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility, if (showSecret) "Ocultar" else "Mostrar", tint = C.muted)
                            }
                        },
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Outlined.Lock, null, tint = C.muted, modifier = Modifier.size(14.dp))
                        Text("Guardadas criptografadas neste aparelho. Não entram no backup.", fontSize = 12.sp, color = C.muted)
                    }
                }
            }
        }

        // Bancos
        item { GroupTitle("Bancos conectados") }
        item {
            Group {
                f.items.forEachIndexed { i, item ->
                    if (i > 0) HorizontalDivider(color = C.lineSoft, modifier = Modifier.padding(start = 66.dp))
                    ItemRow(item, f.accounts[item.id], f.itemErrors[item.id]) { vm.removeItem(item.id) }
                }
                if (f.items.isNotEmpty()) HorizontalDivider(color = C.lineSoft)
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.weight(1f)) {
                            Field("Item ID", f.newItem, vm::setNewItem, placeholder = "Cole o Item ID do Meu Pluggy", mono = true, error = f.newItemError)
                        }
                    }
                    SecondaryButton("Adicionar banco", vm::addItems, Modifier.fillMaxWidth(), color = C.accentText)
                }
            }
        }

        f.error?.let { err ->
            item { Text(err, color = C.danger, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp)) }
        }

        item {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (f.testing) {
                    Row(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp, color = C.accent)
                        Text("  Testando conexão…", color = C.inkSoft)
                    }
                } else {
                    PrimaryButton("Salvar e testar conexão", vm::test, Modifier.fillMaxWidth())
                    if (f.dirty) SecondaryButton("Só salvar", vm::save, Modifier.fillMaxWidth())
                }
            }
        }

        if (saved.configured) {
            item {
                TextButton(onClick = { confirmRemove = true }, modifier = Modifier.padding(horizontal = 12.dp)) {
                    Icon(Icons.Outlined.DeleteOutline, null, tint = C.danger, modifier = Modifier.size(18.dp))
                    Text("  Remover integração", color = C.danger)
                }
            }
        }
        item {
            Text(
                "Os dados são lidos pela API da Pluggy só quando você sincroniza. Nada é enviado para outros lugares.",
                fontSize = 12.sp, color = C.muted, modifier = Modifier.padding(horizontal = 24.dp, vertical = 6.dp),
            )
        }
    }

    if (confirmRemove) {
        ConfirmDialog(
            title = "Remover integração?",
            text = "As credenciais e os Item IDs serão apagados deste aparelho. As contas, cartões e lançamentos já importados continuam.",
            confirmLabel = "Remover",
            onConfirm = { confirmRemove = false; vm.removeIntegration() },
            onDismiss = { confirmRemove = false },
        )
    }
}

internal fun statusLine(s: PluggySettings): String = when {
    !s.configured -> "Não configurado"
    s.items.isEmpty() -> "Credenciais salvas · nenhum banco"
    else -> {
        val banks = "${s.items.size} banco${if (s.items.size == 1) "" else "s"}"
        val sync = s.lastSyncAt?.let { "sincronizado ${relative(it)}" } ?: "nunca sincronizado"
        "$banks · $sync"
    }
}

internal fun relative(millis: Long): String {
    val minutes = (System.currentTimeMillis() - millis) / 60_000
    return when {
        minutes < 1 -> "agora"
        minutes < 60 -> "há $minutes min"
        minutes < 60 * 24 -> "há ${minutes / 60} h"
        else -> "há ${minutes / (60 * 24)} dia${if (minutes / (60 * 24) == 1L) "" else "s"}"
    }
}

@Composable
private fun ItemRow(item: PluggyItem, accounts: List<PluggyAccount>?, error: String?, onRemove: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 10.dp, bottom = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconTile(Icons.Outlined.AccountBalance, C.accentText, C.accentSoft, 38.dp, 12.dp)
            Column(Modifier.weight(1f)) {
                Text(item.name ?: "Banco (ainda não testado)", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = C.ink)
                Text(item.id, fontSize = 11.sp, color = C.muted, fontFamily = FontFamily.Monospace, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = onRemove) { Icon(Icons.Outlined.DeleteOutline, "Remover banco", tint = C.muted) }
        }
        val ok = PluggyClient.statusOk(item.status)
        Row(Modifier.padding(start = 50.dp, top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            when {
                error != null -> StatusPill(error, C.outSoft, C.danger)
                item.status != null -> StatusPill(PluggyClient.statusLabel(item.status), if (ok) C.accentSoft else C.warnSoft, if (ok) C.accentText else C.warn)
            }
        }
        accounts?.forEach { a ->
            Row(Modifier.padding(start = 50.dp, top = 6.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(if (a.isCard) Icons.Outlined.CreditCard else Icons.Outlined.AccountBalance, null, tint = C.muted, modifier = Modifier.size(16.dp))
                Text("  " + a.name + (a.number?.takeLast(4)?.let { " ··$it" } ?: ""), fontSize = 13.sp, color = C.inkSoft, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(if (a.isCard) "fatura ${money(a.balanceCents)}" else money(a.balanceCents), fontSize = 13.sp, color = C.ink, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun StepLine(n: Int, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(22.dp).clip(CircleShape).background(C.accentSoft), contentAlignment = Alignment.Center) {
            Text("$n", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = C.accentText)
        }
        Text(text, fontSize = 14.sp, color = C.inkSoft, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun LinkButton(label: String, onClick: () -> Unit) {
    TextButton(onClick = onClick, contentPadding = PaddingValues(horizontal = 8.dp)) {
        Text(label, color = C.accentText, fontWeight = FontWeight.SemiBold)
        Icon(Icons.AutoMirrored.Outlined.OpenInNew, null, tint = C.accentText, modifier = Modifier.padding(start = 4.dp).size(14.dp))
    }
}

@Composable
private fun Field(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
    mono: Boolean = false,
    hidden: Boolean = false,
    error: String? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Column {
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = C.muted, modifier = Modifier.padding(bottom = 6.dp))
        OutlinedTextField(
            value = value,
            onValueChange = onChange,
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            placeholder = { Text(placeholder, color = C.muted) },
            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default, color = C.ink),
            visualTransformation = if (hidden) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false),
            isError = error != null,
            supportingText = error?.let { { Text(it) } },
            trailingIcon = trailing,
            colors = OutlinedTextFieldDefaults.colors(
                unfocusedBorderColor = C.border,
                focusedBorderColor = C.accent,
                unfocusedContainerColor = C.surface,
                focusedContainerColor = C.surface,
            ),
        )
    }
}

@Composable
internal fun GroupTitle(text: String) {
    Text(
        text.uppercase(), fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp, color = C.muted,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 8.dp),
    )
}

@Composable
internal fun Group(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(RoundedCornerShape(20.dp)).background(C.surface)) { content() }
}
