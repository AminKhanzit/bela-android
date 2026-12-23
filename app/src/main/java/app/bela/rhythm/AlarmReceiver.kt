package app.bela.rhythm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * Receives exact alarms and reminders, skips office alarms on weekend/holiday/Tour Mode,
 * reschedules repeating daily alarms, and launches AlarmRingActivity for wake-up alarms.
 */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val wakeLock = pm.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "bela:alarm_wakelock"
        ).apply { acquire(15_000L) }

        try {
            val id = intent.getIntExtra("id", 1001)
            val title = intent.getStringExtra("title") ?: "Bela Alarm"
            val body = intent.getStringExtra("body") ?: "Time for your scheduled event."
            val channelId = intent.getStringExtra("channelId") ?: NotificationHelper.CHANNEL_ALARMS
            val skipOnOffDay = intent.getBooleanExtra("skipOnOffDay", false)
            val repeatDaily = intent.getBooleanExtra("repeatDaily", false)
            val hour = intent.getIntExtra("hour", -1)
            val minute = intent.getIntExtra("minute", -1)
            val ringtoneUri = intent.getStringExtra("ringtoneUri") ?: ""

            // Re-schedule next day's occurrence before checking today's skip conditions
            if (repeatDaily && hour in 0..23 && minute in 0..59) {
                val nextMs = AlarmScheduler.nextOccurrenceMillis(hour, minute)
                AlarmScheduler.schedule(
                    context = context,
                    requestCode = id,
                    triggerAtMillis = nextMs,
                    title = title,
                    body = body,
                    channelId = channelId,
                    skipOnOffDay = skipOnOffDay,
                    repeatDaily = true,
                    hour = hour,
                    minute = minute,
                    ringtoneUri = ringtoneUri,
                    persist = true
                )
            } else {
                AlarmScheduler.cancel(context, id)
            }

            if (skipOnOffDay && channelId == NotificationHelper.CHANNEL_ALARMS) {
                val cal = Calendar.getInstance()
                val todayIso = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
                val weekendDays = AlarmScheduler.getWeekendDays(context)
                val dow = cal.get(Calendar.DAY_OF_WEEK) // 1=Sun .. 7=Sat

                if (AlarmScheduler.isTourModePaused(context) ||
                    weekendDays.contains(dow) ||
                    HolidaySyncRepository.isHoliday(context, todayIso)
                ) {
                    return
                }
            }

            val isAlarm = channelId == NotificationHelper.CHANNEL_ALARMS
            NotificationHelper.showNotification(
                context = context,
                id = id,
                channelId = channelId,
                title = title,
                body = body,
                includeMasjidAction = (channelId == NotificationHelper.CHANNEL_NAMAZ),
                fullScreenAlarm = isAlarm
            )

            if (isAlarm) {
                try {
                    val ringIntent = Intent(context, AlarmRingActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                        putExtra("id", id)
                        putExtra("title", title)
                        putExtra("body", body)
                        putExtra("ringtoneUri", ringtoneUri)
                    }
                    context.startActivity(ringIntent)
                } catch (_: Exception) {
                }
            }
        } finally {
            if (wakeLock.isHeld) wakeLock.release()
        }
    }
}
