package app.bela.rhythm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Ensures notification channels are initialized immediately after device reboot.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            NotificationHelper.ensureChannels(context)
        }
    }
}
