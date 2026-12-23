package app.bela.rhythm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Restores notification channels and reschedules all persisted alarms after reboot or time change.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED ||
            intent.action == Intent.ACTION_TIME_CHANGED ||
            intent.action == Intent.ACTION_TIMEZONE_CHANGED
        ) {
            NotificationHelper.ensureChannels(context)
            AlarmScheduler.rescheduleAll(context)
        }
    }
}
