package app.financas.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.financas.AppContainer
import app.financas.FinancasApp
import app.financas.data.FinanceRepository
import app.financas.ui.components.PrimaryButton
import app.financas.ui.theme.C

/** Cria ViewModels recebendo o repositório do app e os argumentos de navegação. */
inline fun <reified VM : ViewModel> appViewModelFactory(
    crossinline create: (FinanceRepository, SavedStateHandle) -> VM,
): ViewModelProvider.Factory = viewModelFactory {
    initializer {
        val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as FinancasApp
        create(app.container.repository, createSavedStateHandle())
    }
}

/** Como [appViewModelFactory], mas entrega o contêiner inteiro (repositório, preferências...). */
inline fun <reified VM : ViewModel> containerViewModelFactory(
    crossinline create: (AppContainer, SavedStateHandle) -> VM,
): ViewModelProvider.Factory = viewModelFactory {
    initializer {
        val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as FinancasApp
        create(app.container, createSavedStateHandle())
    }
}

/** Snackbar compartilhado por todas as telas. */
val LocalSnackbar = staticCompositionLocalOf<SnackbarHostState> { error("SnackbarHostState não fornecido") }

/** Tela exibida enquanto o app está bloqueado pela digital. */
@Composable
fun LockScreen(onUnlock: () -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Box(
                Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(24.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Outlined.Lock, null, tint = C.accentText, modifier = Modifier.size(40.dp))
            }
            Text("Finanças bloqueado", style = MaterialTheme.typography.titleLarge, color = C.ink)
            Text("Toque para desbloquear com a digital ou o bloqueio de tela.", style = MaterialTheme.typography.bodyMedium, color = C.muted)
            PrimaryButton("Desbloquear", onUnlock, Modifier.fillMaxWidth())
        }
    }
}
