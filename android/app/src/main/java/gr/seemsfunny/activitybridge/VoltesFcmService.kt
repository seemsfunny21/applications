package gr.seemsfunny.activitybridge

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class VoltesFcmService : FirebaseMessagingService() {
    override fun onNewToken(token: String) {
        super.onNewToken(token)
        if (!NativeVoltesRepository.isMemberSignedIn(this)) return
        CoroutineScope(Dispatchers.IO).launch {
            runCatching { NativeVoltesRepository.fcm(this@VoltesFcmService, "register", token, true) }
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val data = message.data
        val module = data["module"]?.lowercase()?.takeIf {
            it in setOf("voltes", "activity", "douleia", "apothiki", "adeies", "staff", "predictions", "reminder", "admin")
        } ?: "voltes"
        val moduleTitle = when (module) {
            "activity" -> "Δραστηριότητα"
            "douleia" -> "Δρομολόγια"
            "apothiki" -> "Αποθήκη"
            "adeies" -> "Άδειες"
            "staff" -> "Προσωπικό"
            "predictions" -> "Προβλέψεις"
            "reminder" -> "Υπενθυμίσεις"
            "admin" -> "Admin"
            else -> "Ποδηλασία"
        }
        val title = data["title"] ?: message.notification?.title ?: moduleTitle
        val body = data["body"] ?: message.notification?.body ?: data["message"].orEmpty()
        if (body.isBlank()) return
        val channelId = "applications_$module"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(channelId, moduleTitle, NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Ειδοποιήσεις " + moduleTitle
            }
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        val open = Intent(this, NativeApplicationActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("open_module", module)
        }
        val pending = PendingIntent.getActivity(
            this, (System.currentTimeMillis() % Int.MAX_VALUE).toInt(), open,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setContentIntent(pending)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        runCatching {
            NotificationManagerCompat.from(this).notify((System.currentTimeMillis() % Int.MAX_VALUE).toInt(), notification)
        }
    }
}
