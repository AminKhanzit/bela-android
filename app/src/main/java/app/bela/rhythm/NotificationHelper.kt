package app.bela.rhythm

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat

/**
 * Manages native Android notification channels so Bela alerts arrive
 * as genuine heads-up banners, lock-screen alerts, and shade notifications.
 */
object NotificationHelper {
    const val CHANNEL_ALARMS = "bela_alarms"
    const val CHANNEL_NAMAZ = "bela_namaz"
    const val CHANNEL_REMINDERS = "bela_reminders"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val alarms = NotificationChannel(
            CHANNEL_ALARMS,
            "Bela Alarms & Wake-Up",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Exact wake-up alarms and morning weather tips"
            enableVibration(true)
            setShowBadge(true)
        }

        val namaz = NotificationChannel(
            CHANNEL_NAMAZ,
            "Bela Namaz Reminders",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Offline prayer time notifications and quiet mode"
            enableVibration(true)
        }

        val reminders = NotificationChannel(
            CHANNEL_REMINDERS,
            "Bela Tasks & Holidays",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Scheduled task reminders and bridge holiday tips"
        }

        nm.createNotificationChannels(listOf(alarms, namaz, reminders))
    }

    fun showNotification(
        context: Context,
        id: Int,
        channelId: String,
        title: String,
        body: String,
        includeMasjidAction: Boolean = false
    ) {
        ensureChannels(context)
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPending = PendingIntent.getActivity(
            context,
            id,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(
                if (channelId == CHANNEL_REMINDERS) NotificationCompat.PRIORITY_DEFAULT
                else NotificationCompat.PRIORITY_HIGH
            )
            .setCategory(
                if (channelId == CHANNEL_ALARMS) NotificationCompat.CATEGORY_ALARM
                else NotificationCompat.CATEGORY_REMINDER
            )
            .setAutoCancel(true)
            .setContentIntent(contentPending)

        if (includeMasjidAction) {
            val mapIntent = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=masjid"))
            val mapPending = PendingIntent.getActivity(
                context,
                id + 500,
                mapIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(0, "Masjid Near Me", mapPending)
        }

        try {
            NotificationManagerCompat.from(context).notify(id, builder.build())
        } catch (_: SecurityException) {
            // POST_NOTIFICATIONS not yet granted on Android 13+
        }
    }
}
