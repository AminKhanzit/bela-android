package app.bela.rhythm

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings

/**
 * Manages automatic Do-Not-Disturb (silent) windows during Namaz times
 * and cleanly restores the previous interruption filter afterwards.
 */
object PrayerDndHelper {
    private const val PREFS = "bela_dnd_prefs"
    private const val KEY_PREV_FILTER = "prev_filter"

    fun isPermissionGranted(context: Context): Boolean {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        return nm.isNotificationPolicyAccessGranted
    }

    fun openDndSettings(context: Context) {
        val intent = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        try { context.startActivity(intent) } catch (_: Exception) {}
    }

    fun scheduleSilentWindow(context: Context, id: Int, startMs: Long, durationMins: Int, label: String): Boolean {
        if (!isPermissionGranted(context) || startMs <= System.currentTimeMillis()) return false
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

        val startPi = PendingIntent.getBroadcast(
            context, id,
            Intent(context, PrayerDndReceiver::class.java).apply {
                action = ACTION_ENTER
                putExtra("label", label)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val endPi = PendingIntent.getBroadcast(
            context, id + 50,
            Intent(context, PrayerDndReceiver::class.java).apply {
                action = ACTION_EXIT
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val endMs = startMs + durationMins.coerceIn(5, 45) * 60_000L
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !am.canScheduleExactAlarms()) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, startMs, startPi)
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endMs, endPi)
            } else {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, startMs, startPi)
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endMs, endPi)
            }
            return true
        } catch (_: SecurityException) {
            return false
        }
    }

    fun enterSilent(context: Context, label: String) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (!nm.isNotificationPolicyAccessGranted) return
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!prefs.contains(KEY_PREV_FILTER)) {
            prefs.edit().putInt(KEY_PREV_FILTER, nm.currentInterruptionFilter).apply()
        }
        nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALARMS)
        NotificationHelper.showNotification(
            context, 9400, NotificationHelper.CHANNEL_NAMAZ,
            "Namaz Quiet Mode ON",
            "$label · Phone silenced briefly. Auto-restores after prayer."
        )
    }

    fun exitSilent(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (!nm.isNotificationPolicyAccessGranted) return
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val prev = prefs.getInt(KEY_PREV_FILTER, NotificationManager.INTERRUPTION_FILTER_ALL)
        nm.setInterruptionFilter(prev)
        prefs.edit().remove(KEY_PREV_FILTER).apply()
    }

    const val ACTION_ENTER = "app.bela.rhythm.DND_ENTER"
    const val ACTION_EXIT = "app.bela.rhythm.DND_EXIT"
}

class PrayerDndReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            PrayerDndHelper.ACTION_ENTER -> PrayerDndHelper.enterSilent(context, intent.getStringExtra("label") ?: "Prayer")
            PrayerDndHelper.ACTION_EXIT -> PrayerDndHelper.exitSilent(context)
        }
    }
}
