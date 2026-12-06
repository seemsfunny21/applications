package gr.seemsfunny.activitybridge

import android.Manifest
import android.app.NotificationChannel
import android.app.AlarmManager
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
    private const val PREFS = "native-reminder-notification-preferences-v1"

    fun notificationKindEnabled(context: Context, kind: String): Boolean {
        require(kind == "once" || kind == "recurring")
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(kind, true)
    }

    fun setNotificationKindEnabled(context: Context, kind: String, enabled: Boolean) {
        require(kind == "once" || kind == "recurring")
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(kind, enabled).apply()
    }

    fun sendTestNotification(context: Context) {
        ensureChannel(context)
        val permitted = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (!permitted || !NotificationManagerCompat.from(context).areNotificationsEnabled()) return
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Δοκιμή υπενθυμίσεων")
            .setContentText("Οι ειδοποιήσεις της εφαρμογής λειτουργούν.")
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        NotificationManagerCompat.from(context).notify(0x524D, notification)
    }

    fun exactAlarmAvailable(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < 31) return true
        return runCatching {
            (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).canScheduleExactAlarms()
        }.getOrDefault(false)
    }

    fun scheduleAll(context: Context) {
        NativeLocalDatabase.get(context).reminders().forEach { scheduleInternal(context, it, ExistingWorkPolicy.REPLACE) }
    }

    fun schedule(context: Context, reminder: NativeReminder) {
        scheduleInternal(context, reminder, ExistingWorkPolicy.REPLACE)
    }

    private fun alarmPendingIntent(context: Context, id: String): PendingIntent =
        PendingIntent.getBroadcast(
            context, id.hashCode(),
            Intent(context, ReminderAlarmReceiver::class.java).putExtra("reminderId", id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    private fun cancelAlarm(context: Context, id: String) {
        val manager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        manager.cancel(alarmPendingIntent(context, id))
    }

    private fun scheduleInternal(context: Context, reminder: NativeReminder, policy: ExistingWorkPolicy) {
        val workName = workName(reminder.id)
        val workManager = WorkManager.getInstance(context)
        if (!reminder.enabled || reminder.completed) {
            workManager.cancelUniqueWork(workName)
            cancelAlarm(context, reminder.id)
            return
        }
        val next = nextOccurrenceAt(reminder, System.currentTimeMillis()) ?: run {
            workManager.cancelUniqueWork(workName)
            cancelAlarm(context, reminder.id)
            return
        }
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val exactScheduled = if (exactAlarmAvailable(context)) {
            val pending = alarmPendingIntent(context, reminder.id)
            runCatching {
                if (Build.VERSION.SDK_INT >= 23) {
                    alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pending)
                } else {
                    alarmManager.setExact(AlarmManager.RTC_WAKEUP, next, pending)
                }
            }.isSuccess
        } else false
        if (exactScheduled) {
            workManager.cancelUniqueWork(workName)
        } else {
            cancelAlarm(context, reminder.id)
            val delay = (next - System.currentTimeMillis()).coerceAtLeast(0L)
            val request = OneTimeWorkRequestBuilder<ReminderNotificationWorker>()
                .setInputData(workDataOf("reminderId" to reminder.id))
                .setInitialDelay(delay, TimeUnit.MILLISECONDS)
                .addTag("native-reminder")
                .build()
            workManager.enqueueUniqueWork(workName, policy, request)
        }
    }

    fun cancel(context: Context, id: String) {
        WorkManager.getInstance(context).cancelUniqueWork(workName(id))
        cancelAlarm(context, id)
    }

    internal fun fire(context: Context, id: String) {
        val database = NativeLocalDatabase.get(context)
        val reminder = database.reminders().firstOrNull { it.id == id } ?: return
        if (!reminder.enabled || reminder.completed) return
        ensureChannel(context)
        val permitted = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        val kindEnabled = notificationKindEnabled(context, if (reminder.repeat == "once") "once" else "recurring")
        if (permitted && kindEnabled && NotificationManagerCompat.from(context).areNotificationsEnabled()) {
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
        if (!reminder.enabled || reminder.completed) return null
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
