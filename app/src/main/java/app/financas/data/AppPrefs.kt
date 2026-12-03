package app.financas.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDate

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** Preferências simples do app, guardadas no aparelho. */
class AppPrefs(context: Context) {
    private val sp = context.getSharedPreferences("prefs", Context.MODE_PRIVATE)

    private val _theme = MutableStateFlow(ThemeMode.entries.getOrElse(sp.getInt(K_THEME, 0)) { ThemeMode.SYSTEM })
    val theme: StateFlow<ThemeMode> = _theme.asStateFlow()

    private val _hideOnOpen = MutableStateFlow(sp.getBoolean(K_HIDE, false))
    val hideOnOpen: StateFlow<Boolean> = _hideOnOpen.asStateFlow()

    private val _biometric = MutableStateFlow(sp.getBoolean(K_BIO, false))
    val biometric: StateFlow<Boolean> = _biometric.asStateFlow()

    private val _reminders = MutableStateFlow(sp.getBoolean(K_REMIND, false))
    val reminders: StateFlow<Boolean> = _reminders.asStateFlow()

    private val _lastBackup = MutableStateFlow(sp.getLong(K_BACKUP, -1L).takeIf { it >= 0 }?.let(LocalDate::ofEpochDay))
    val lastBackup: StateFlow<LocalDate?> = _lastBackup.asStateFlow()

    /** Valores ocultos agora (começa conforme a preferência "ocultar ao abrir"). */
    private val _hidden = MutableStateFlow(_hideOnOpen.value)
    val hidden: StateFlow<Boolean> = _hidden.asStateFlow()

    fun setTheme(mode: ThemeMode) { _theme.value = mode; sp.edit().putInt(K_THEME, mode.ordinal).apply() }
    fun setHideOnOpen(v: Boolean) { _hideOnOpen.value = v; sp.edit().putBoolean(K_HIDE, v).apply() }
    fun setBiometric(v: Boolean) { _biometric.value = v; sp.edit().putBoolean(K_BIO, v).apply() }
    fun setReminders(v: Boolean) { _reminders.value = v; sp.edit().putBoolean(K_REMIND, v).apply() }
    fun toggleHidden() { _hidden.value = !_hidden.value }
    fun markBackup(date: LocalDate = LocalDate.now()) { _lastBackup.value = date; sp.edit().putLong(K_BACKUP, date.toEpochDay()).apply() }

    var lastReminderDay: Long
        get() = sp.getLong(K_LAST_REMINDER, -1L)
        set(value) { sp.edit().putLong(K_LAST_REMINDER, value).apply() }

    private companion object {
        const val K_THEME = "theme"
        const val K_HIDE = "hide_on_open"
        const val K_BIO = "biometric"
        const val K_REMIND = "reminders"
        const val K_BACKUP = "last_backup"
        const val K_LAST_REMINDER = "last_reminder_day"
    }
}
