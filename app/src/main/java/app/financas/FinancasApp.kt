package app.financas

import android.app.Application
import android.content.Context
import app.financas.data.AppDatabase
import app.financas.data.AppPrefs
import app.financas.data.FinanceRepository
import app.financas.pluggy.PluggyClient
import app.financas.pluggy.PluggyStore
import app.financas.reminders.Reminders
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Injeção de dependências manual: um único banco, repositório e preferências para o app inteiro. */
class AppContainer(context: Context) {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val database: AppDatabase = AppDatabase.build(context)
    val repository = FinanceRepository(database)
    val prefs = AppPrefs(context)
    val pluggy = PluggyStore(context)
    val pluggyClient = PluggyClient()
}

class FinancasApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.appScope.launch { container.repository.ensureSeed() }
        Reminders.createChannel(this)
        if (container.prefs.reminders.value) Reminders.schedule(this)
    }
}
