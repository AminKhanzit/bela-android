package app.bela.rhythm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * Receives scheduled exact alarms and skips office alarms automatically
 * on user-selected weekend days or cached government holidays.
 */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra("id", 1001)
        val title = intent.getStringExtra("title") ?: "Bela Alarm"
        val body = intent.getStringExtra("body") ?: "Time for your scheduled event."
        val channelId = intent.getStringExtra("channelId") ?: NotificationHelper.CHANNEL_ALARMS
        val skipOnOffDay = intent.getBooleanExtra("skipOnOffDay", true)

        if (skipOnOffDay && channelId == NotificationHelper.CHANNEL_ALARMS) {
            val cal = Calendar.getInstance()
            val todayIso = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
            val weekendDays = AlarmScheduler.getWeekendDays(context)
            val dow = cal.get(Calendar.DAY_OF_WEEK) // 1=Sun .. 7=Sat

            if (weekendDays.contains(dow) || HolidaySyncRepository.isHoliday(context, todayIso)) {
                return
            }
        }

        NotificationHelper.showNotification(
            context = context,
            id = id,
            channelId = channelId,
            title = title,
            body = body,
            includeMasjidAction = (channelId == NotificationHelper.CHANNEL_NAMAZ)
        )
    }
}
