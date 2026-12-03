package app.financas.reminders

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.financas.FinancasApp
import app.financas.MainActivity
import app.financas.R
import app.financas.data.upcoming
import app.financas.domain.Dates
import app.financas.domain.Money
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import java.util.concurrent.TimeUnit

/** Lembretes de vencimento: faturas e contas recorrentes nos próximos 3 dias. */
object Reminders {
    const val CHANNEL = "vencimentos"
    private const val WORK = "lembretes-vencimento"

    fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL, "Vencimentos", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Avisos de faturas e contas que vencem em breve"
            }
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    fun schedule(context: Context) {
        val request = PeriodicWorkRequestBuilder<ReminderWorker>(12, TimeUnit.HOURS).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(WORK)
    }

    fun canNotify(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
}

class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as FinancasApp
        val prefs = app.container.prefs
        val today = LocalDate.now()
        if (!prefs.reminders.value || prefs.lastReminderDay == today.toEpochDay()) return Result.success()
        if (!Reminders.canNotify(applicationContext)) return Result.success()

        val items = app.container.repository.snapshot.first().upcoming(today, 3)
        if (items.isEmpty()) return Result.success()

        val title = if (items.size == 1) "${items[0].name} vence em breve" else "${items.size} pagamentos nos próximos 3 dias"
        val lines = items.take(5).map { "${Dates.dayMonth(it.date)} · ${it.name} · ${Money.format(it.amount)}" }
        val open = PendingIntent.getActivity(
            applicationContext, 0,
            Intent(applicationContext, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val style = NotificationCompat.InboxStyle().also { s -> lines.forEach { s.addLine(it) } }
        val notification = NotificationCompat.Builder(applicationContext, Reminders.CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(lines.first())
            .setStyle(style)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(applicationContext).notify(1001, notification)
            prefs.lastReminderDay = today.toEpochDay()
        } catch (e: SecurityException) {
            // Permissão retirada pelo usuário: ignora.
        }
        return Result.success()
    }
}
