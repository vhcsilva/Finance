package app.financas

import android.graphics.Color
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.financas.ui.LockScreen
import app.financas.ui.components.LocalHideValues
import app.financas.ui.navigation.FinancasNavHost
import app.financas.ui.theme.FinancasTheme
import app.financas.ui.theme.LocalAppColors

class MainActivity : FragmentActivity() {

    private val locked = mutableStateOf(false)
    private var stoppedAt = 0L
    private var prompting = false

    private val prefs get() = (application as FinancasApp).container.prefs

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null && prefs.biometric.value && canAuthenticate()) locked.value = true
        setContent {
            val theme by prefs.theme.collectAsStateWithLifecycle()
            val hidden by prefs.hidden.collectAsStateWithLifecycle()
            FinancasTheme(theme) {
                val dark = LocalAppColors.current.isDark
                DisposableEffect(dark) {
                    val style = if (dark) SystemBarStyle.dark(Color.TRANSPARENT)
                    else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                    onDispose { }
                }
                CompositionLocalProvider(LocalHideValues provides hidden) {
                    if (locked.value) LockScreen(onUnlock = ::authenticate) else FinancasNavHost()
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        // Volta a pedir a digital se o app ficou mais de 30 s em segundo plano.
        if (stoppedAt > 0 && prefs.biometric.value && SystemClock.elapsedRealtime() - stoppedAt > 30_000 && canAuthenticate()) {
            locked.value = true
        }
        stoppedAt = 0
    }

    override fun onResume() {
        super.onResume()
        if (locked.value && !prompting) authenticate()
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) stoppedAt = SystemClock.elapsedRealtime()
    }

    private fun canAuthenticate(): Boolean =
        BiometricManager.from(this).canAuthenticate(BIOMETRIC_WEAK or DEVICE_CREDENTIAL) == BiometricManager.BIOMETRIC_SUCCESS

    private fun authenticate() {
        if (!canAuthenticate()) {
            locked.value = false
            return
        }
        prompting = true
        val prompt = BiometricPrompt(this, ContextCompat.getMainExecutor(this), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                prompting = false
                locked.value = false
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                prompting = false
            }
        })
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle("Desbloquear Finanças")
                .setSubtitle("Use a digital, o rosto ou o bloqueio de tela")
                .setAllowedAuthenticators(BIOMETRIC_WEAK or DEVICE_CREDENTIAL)
                .build()
        )
    }
}
