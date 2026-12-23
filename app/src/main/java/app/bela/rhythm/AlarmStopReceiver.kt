package app.bela.rhythm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Handles Stop and Snooze button taps directly from alarm notifications.
 */
class AlarmStopReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra("id", 1001)
        val action = intent.action ?: return
        NotificationHelper.cancelNotification(context, id)
        if (action == ACTION_SNOOZE) {
            val title = intent.getStringExtra("title") ?: "Bela Alarm"
            val body = intent.getStringExtra("body") ?: "Snoozed alarm"
            AlarmScheduler.schedule(
                context = context,
                requestCode = id,
                triggerAtMillis = System.currentTimeMillis() + 5L * 60L * 1000L,
                title = title,
                body = body,
                channelId = NotificationHelper.CHANNEL_ALARMS,
                skipOnOffDay = false,
                repeatDaily = false,
                persist = false
            )
        }
    }

    companion object {
        const val ACTION_STOP = "app.bela.rhythm.ACTION_STOP_ALARM"
        const val ACTION_SNOOZE = "app.bela.rhythm.ACTION_SNOOZE_ALARM"
    }
}
