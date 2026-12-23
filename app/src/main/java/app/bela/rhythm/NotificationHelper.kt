package app.bela.rhythm

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat

/**
 * Manages native Android notification channels with real alarm ringtone audio,
 * heads-up banners, lock-screen alerts, and action buttons.
 */
object NotificationHelper {
    const val CHANNEL_ALARMS = "bela_alarms_v2"
    const val CHANNEL_NAMAZ = "bela_namaz_v2"
    const val CHANNEL_REMINDERS = "bela_reminders_v2"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val alarmSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
        val alarmAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val alarms = NotificationChannel(
            CHANNEL_ALARMS,
            "Bela Alarms & Wake-Up",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Exact wake-up alarms with sound and morning weather tips"
            enableVibration(true)
            setShowBadge(true)
            setSound(alarmSound, alarmAttrs)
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
            "Bela Tasks, Weather & Holidays",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Scheduled task reminders, smart weather advice, and bridge holiday alerts"
            enableVibration(true)
        }

        nm.createNotificationChannels(listOf(alarms, namaz, reminders))
    }

    fun showNotification(
        context: Context,
        id: Int,
        channelId: String,
        title: String,
        body: String,
        includeMasjidAction: Boolean = false,
        fullScreenAlarm: Boolean = false
    ) {
        ensureChannels(context)
        val openIntent = if (fullScreenAlarm) {
            Intent(context, AlarmRingActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("id", id)
                putExtra("title", title)
                putExtra("body", body)
            }
        } else {
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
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
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(
                if (channelId == CHANNEL_ALARMS) NotificationCompat.CATEGORY_ALARM
                else NotificationCompat.CATEGORY_REMINDER
            )
            .setAutoCancel(!fullScreenAlarm)
            .setOngoing(fullScreenAlarm)
            .setContentIntent(contentPending)

        if (fullScreenAlarm) {
            builder.setFullScreenIntent(contentPending, true)
            val stopIntent = Intent(context, AlarmStopReceiver::class.java).apply {
                action = AlarmStopReceiver.ACTION_STOP
                putExtra("id", id)
            }
            val stopPending = PendingIntent.getBroadcast(
                context,
                id + 700,
                stopIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val snoozeIntent = Intent(context, AlarmStopReceiver::class.java).apply {
                action = AlarmStopReceiver.ACTION_SNOOZE
                putExtra("id", id)
                putExtra("title", title)
                putExtra("body", body)
            }
            val snoozePending = PendingIntent.getBroadcast(
                context,
                id + 800,
                snoozeIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(0, "Stop", stopPending)
            builder.addAction(0, "Snooze 5m", snoozePending)
        }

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

    fun cancelNotification(context: Context, id: Int) {
        NotificationManagerCompat.from(context).cancel(id)
    }
}
