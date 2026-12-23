package app.bela.rhythm

import android.app.Activity
import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.Gravity
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable

/**
 * Full-screen wake-up alarm screen that plays the real device alarm ringtone,
 * vibrates, and provides Stop and Snooze (5 min) actions.
 */
class AlarmRingActivity : Activity() {
    private var player: MediaPlayer? = null
    private var vibrator: Vibrator? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        window.addFlags(
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_ALLOW_LOCK_WHILE_SCREEN_ON
        )

        val alarmId = intent.getIntExtra("id", 1001)
        val title = intent.getStringExtra("title") ?: "Bela Alarm"
        val body = intent.getStringExtra("body") ?: "Time to wake up!"
        val customRingtone = intent.getStringExtra("ringtoneUri") ?: ""

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#0B2620"))
            setPadding(64, 96, 64, 96)
        }

        val badge = TextView(this).apply {
            text = "BELA ALARM"
            textSize = 13f
            setTextColor(Color.parseColor("#86EFAC"))
            letterSpacing = 0.16f
            gravity = Gravity.CENTER
            typeface = Typeface.DEFAULT_BOLD
        }

        val titleView = TextView(this).apply {
            text = title
            textSize = 30f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 28, 0, 14)
        }

        val bodyView = TextView(this).apply {
            text = body
            textSize = 16f
            setTextColor(Color.parseColor("#D1FAE5"))
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 64)
        }

        val stopBtn = Button(this).apply {
            text = "STOP ALARM"
            textSize = 16f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#0B6B52"))
                cornerRadius = 999f
            }
            setPadding(72, 36, 72, 36)
            setOnClickListener {
                NotificationHelper.cancelNotification(this@AlarmRingActivity, alarmId)
                stopAlarmAndFinish()
            }
        }

        val snoozeBtn = Button(this).apply {
            text = "Snooze 5 min"
            textSize = 14f
            setTextColor(Color.parseColor("#E2E8F0"))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#1F3B34"))
                cornerRadius = 999f
            }
            setPadding(64, 28, 64, 28)
            setOnClickListener {
                val fiveMinLater = System.currentTimeMillis() + 5L * 60L * 1000L
                AlarmScheduler.schedule(
                    context = this@AlarmRingActivity,
                    requestCode = alarmId,
                    triggerAtMillis = fiveMinLater,
                    title = title,
                    body = "Snoozed · $body",
                    channelId = NotificationHelper.CHANNEL_ALARMS,
                    skipOnOffDay = false,
                    repeatDaily = false,
                    persist = false
                )
                NotificationHelper.cancelNotification(this@AlarmRingActivity, alarmId)
                stopAlarmAndFinish()
            }
        }

        val btnLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { setMargins(0, 16, 0, 16) }

        root.addView(badge)
        root.addView(titleView)
        root.addView(bodyView)
        root.addView(stopBtn, btnLp)
        root.addView(snoozeBtn, btnLp)
        setContentView(root)

        startAlarmSoundAndVibration(customRingtone)
    }

    private fun startAlarmSoundAndVibration(customRingtone: String) {
        try {
            val uri = (if (customRingtone.isNotBlank()) android.net.Uri.parse(customRingtone) else null)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                setDataSource(this@AlarmRingActivity, uri)
                isLooping = true
                prepare()
                start()
            }
        } catch (_: Exception) {
        }

        try {
            vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            val pattern = longArrayOf(0, 600, 400, 600, 400)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator?.vibrate(VibrationEffect.createWaveform(pattern, 0))
            } else {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(pattern, 0)
            }
        } catch (_: Exception) {
        }
    }

    private fun stopAlarmAndFinish() {
        try { player?.stop() } catch (_: Exception) {}
        try { player?.release() } catch (_: Exception) {}
        player = null
        try { vibrator?.cancel() } catch (_: Exception) {}
        finish()
    }

    override fun onDestroy() {
        stopAlarmAndFinish()
        super.onDestroy()
    }
}
