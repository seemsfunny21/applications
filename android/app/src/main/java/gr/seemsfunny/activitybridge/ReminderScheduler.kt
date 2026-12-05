package gr.seemsfunny.activitybridge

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
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.concurrent.TimeUnit

object ReminderScheduler {
    private const val CHANNEL_ID = "native-reminders-v1"

    fun scheduleAll(context: Context) {
        NativeLocalDatabase.get(context).reminders().forEach { scheduleInternal(context, it, ExistingWorkPolicy.KEEP) }
    }

    fun schedule(context: Context, reminder: NativeReminder) {
        scheduleInternal(context, reminder, ExistingWorkPolicy.REPLACE)
    }

    private fun scheduleInternal(context: Context, reminder: NativeReminder, policy: ExistingWorkPolicy) {
        val workName = workName(reminder.id)
        if (!reminder.enabled || reminder.completed) {
            WorkManager.getInstance(context).cancelUniqueWork(workName)
            return
        }
        val next = nextOccurrenceAt(reminder, System.currentTimeMillis()) ?: run {
            WorkManager.getInstance(context).cancelUniqueWork(workName)
            return
        }
        val delay = (next - System.currentTimeMillis()).coerceAtLeast(0L)
        val request = OneTimeWorkRequestBuilder<ReminderNotificationWorker>()
            .setInputData(workDataOf("reminderId" to reminder.id))
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .addTag("native-reminder")
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(workName, policy, request)
    }

    fun cancel(context: Context, id: String) {
        WorkManager.getInstance(context).cancelUniqueWork(workName(id))
    }

    internal fun fire(context: Context, id: String) {
        val database = NativeLocalDatabase.get(context)
        val reminder = database.reminders().firstOrNull { it.id == id } ?: return
        if (!reminder.enabled || reminder.completed) return
        ensureChannel(context)
        val permitted = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (permitted) {
            val intent = Intent(context, NativeApplicationActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("open_module", "reminder")
            }
            val pending = PendingIntent.getActivity(
                context, id.hashCode(), intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val icon = when (reminder.category) {
                "bike" -> "🚴 "
                "work" -> "💼 "
                "home" -> "🏠 "
                "health" -> "✨ "
                else -> "🔔 "
            }
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(icon + reminder.title)
                .setContentText(reminder.notes.ifBlank { reminder.time })
                .setStyle(NotificationCompat.BigTextStyle().bigText(reminder.notes.ifBlank { reminder.time }))
                .setContentIntent(pending)
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .build()
            runCatching { NotificationManagerCompat.from(context).notify(id.hashCode(), notification) }
        }
        val updated = reminder.copy(lastFiredAt = System.currentTimeMillis())
        database.saveReminder(updated)
        schedule(context, updated)
    }

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Υπενθυμίσεις", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Προγραμματισμένες προσωπικές υπενθυμίσεις"
                }
            )
        }
    }

    fun nextOccurrenceAt(reminder: NativeReminder, nowMillis: Long = System.currentTimeMillis()): Long? {
        val start = runCatching { LocalDate.parse(reminder.date) }.getOrNull() ?: return null
        val time = runCatching { LocalTime.parse(reminder.time) }.getOrNull() ?: return null
        val zone = ZoneId.systemDefault()
        val now = java.time.Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDateTime()
        var day = maxOf(start, now.toLocalDate())
        repeat(370) {
            if (day >= start && matches(reminder.repeat, start, day)) {
                val candidate = LocalDateTime.of(day, time).atZone(zone).toInstant().toEpochMilli()
                if (candidate > nowMillis && candidate > (reminder.lastFiredAt ?: Long.MIN_VALUE)) return candidate
            }
            day = day.plusDays(1)
        }
        return null
    }

    fun occurrenceOn(reminder: NativeReminder, date: LocalDate): Long? {
        val start = runCatching { LocalDate.parse(reminder.date) }.getOrNull() ?: return null
        val time = runCatching { LocalTime.parse(reminder.time) }.getOrNull() ?: return null
        if (!matches(reminder.repeat, start, date)) return null
        return LocalDateTime.of(date, time).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }

    fun isPastOneTime(reminder: NativeReminder, nowMillis: Long = System.currentTimeMillis()): Boolean {
        if (!reminder.enabled || reminder.completed || reminder.repeat != "once") return false
        val start = runCatching { LocalDate.parse(reminder.date) }.getOrNull() ?: return false
        val time = runCatching { LocalTime.parse(reminder.time) }.getOrNull() ?: return false
        return LocalDateTime.of(start, time).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli() <= nowMillis
    }

    private fun matches(rule: String, start: LocalDate, day: LocalDate): Boolean {
        if (day < start) return false
        return when (rule) {
            "once" -> day == start
            "daily" -> true
            "weekdays" -> day.dayOfWeek.value in 1..5
            "weekly" -> day.dayOfWeek == start.dayOfWeek
            "monthly" -> day.dayOfMonth == minOf(start.dayOfMonth, day.lengthOfMonth())
            else -> false
        }
    }

    private fun workName(id: String) = "native-reminder-$id"
}

class ReminderNotificationWorker(context: Context, params: WorkerParameters) :
    CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val id = inputData.getString("reminderId") ?: return Result.failure()
        return try {
            ReminderScheduler.fire(applicationContext, id)
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }
}
