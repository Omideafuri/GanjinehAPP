package ir.ganjineh.app.core.notifications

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
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import ir.ganjineh.app.MainActivity

object GanjinehNotificationHelper {
    const val CHANNEL_ID = "ganjineh_property_alerts"
    const val EXTRA_PROPERTY_ID = "ganjineh_property_id"
    const val EXTRA_NOTIFICATION_ID = "ganjineh_notification_id"

    fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "اطلاع‌رسانی املاک گنجینه",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "اعلان آگهی‌های جدید، کاهش قیمت و جستجوهای ذخیره‌شده"
            }
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            manager?.createNotificationChannel(channel)
        }
    }

    fun showPropertyNotification(
        context: Context,
        title: String,
        body: String,
        propertyId: String?,
        notificationId: String?,
    ) {
        if (!hasNotificationPermission(context)) return
        ensureChannel(context)

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (!propertyId.isNullOrBlank()) putExtra(EXTRA_PROPERTY_ID, propertyId)
            if (!notificationId.isNullOrBlank()) putExtra(EXTRA_NOTIFICATION_ID, notificationId)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            (notificationId ?: title).hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(body)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        try {
            NotificationManagerCompat.from(context).notify((notificationId ?: title).hashCode(), notification)
        } catch (_: SecurityException) {
            // Ignored if permission was revoked concurrently.
        }
    }
}

class GanjinehMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        // Token registration with /api/v1/devices/register is triggered when an authenticated session is active.
        getSharedPreferences("ganjineh_fcm", Context.MODE_PRIVATE)
            .edit()
            .putString("pending_fcm_token", token)
            .apply()
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val title = message.notification?.title ?: message.data["title"] ?: "گنجینه"
        val body = message.notification?.body ?: message.data["body"] ?: return
        val propertyId = message.data["propertyId"]
        val notificationId = message.data["notificationId"]

        GanjinehNotificationHelper.showPropertyNotification(
            context = applicationContext,
            title = title,
            body = body,
            propertyId = propertyId,
            notificationId = notificationId,
        )
    }
}
