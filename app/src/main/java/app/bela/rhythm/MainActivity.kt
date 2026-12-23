package app.bela.rhythm

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.media.RingtoneManager
import android.speech.RecognizerIntent
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.webkit.WebViewAssetLoader
import org.json.JSONObject
import java.util.Locale
import java.util.TimeZone

class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private lateinit var dbHelper: BelaDatabaseHelper

    private val requestPerms = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { /* Permissions handled gracefully */ }

    private val ringtoneLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode != RESULT_OK || result.data == null) return@registerForActivityResult
        val uri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
        }
        val uriStr = uri?.toString() ?: ""
        val title = try {
            if (uri != null) RingtoneManager.getRingtone(this, uri)?.getTitle(this) ?: "Selected Tone"
            else "Default Alarm"
        } catch (_: Exception) { "Default Alarm" }
        getSharedPreferences("bela_private_prefs", MODE_PRIVATE).edit()
            .putString("alarm_ringtone_uri", uriStr)
            .putString("alarm_ringtone_name", title)
            .apply()
        val qUri = JSONObject.quote(uriStr)
        val qTitle = JSONObject.quote(title)
        webView.post {
            webView.evaluateJavascript(
                "if (typeof window.onRingtonePicked === 'function') window.onRingtonePicked($qUri, $qTitle);",
                null
            )
        }
    }

    private val voiceLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode != RESULT_OK || result.data == null) {
            Toast.makeText(this, "No speech detected. Try again or type command.", Toast.LENGTH_SHORT).show()
            return@registerForActivityResult
        }
        val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
        val spoken = matches?.firstOrNull()?.trim()
        if (spoken.isNullOrEmpty()) {
            Toast.makeText(this, "Could not understand voice. Try again.", Toast.LENGTH_SHORT).show()
            return@registerForActivityResult
        }
        val quoted = JSONObject.quote(spoken)
        webView.post {
            webView.evaluateJavascript(
                "if (typeof window.onNativeVoiceResult === 'function') window.onNativeVoiceResult($quoted);",
                null
            )
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Clean standard Android system bar layout: ZERO overlap and ZERO double top padding
        WindowCompat.setDecorFitsSystemWindows(window, true)
        window.statusBarColor = Color.parseColor("#E7ECE9")
        window.navigationBarColor = Color.parseColor("#E7ECE9")
        WindowCompat.getInsetsController(window, window.decorView)?.apply {
            isAppearanceLightStatusBars = true
            isAppearanceLightNavigationBars = true
        }

        dbHelper = BelaDatabaseHelper(this)
        NotificationHelper.ensureChannels(this)
        requestRuntimePermissionsIfNeeded()

        val assetLoader = WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(this))
            .build()

        webView = WebView(this).apply {
            setBackgroundColor(Color.parseColor("#E7ECE9"))
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                databaseEnabled = true
                // Security hardening
                allowFileAccess = false
                allowContentAccess = false
                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                cacheMode = WebSettings.LOAD_CACHE_ELSE_NETWORK
            }
            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(
                    view: WebView,
                    request: WebResourceRequest
                ): WebResourceResponse? = assetLoader.shouldInterceptRequest(request.url)
            }
            addJavascriptInterface(BelaNativeBridge(), "BelaNative")
        }

        setContentView(webView)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                webView.evaluateJavascript("window.handleBack && window.handleBack()") { res ->
                    if (res != "true") {
                        isEnabled = false
                        onBackPressedDispatcher.onBackPressed()
                        isEnabled = true
                    }
                }
            }
        })

        webView.loadUrl("https://appassets.androidplatform.net/assets/index.html")
    }

    private fun requestRuntimePermissionsIfNeeded() {
        val needed = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            needed.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            needed.add(Manifest.permission.RECORD_AUDIO)
        }
        if (needed.isNotEmpty()) {
            requestPerms.launch(needed.toTypedArray())
        }
    }

    inner class BelaNativeBridge {
        @JavascriptInterface
        fun dbSaveAll(json: String): Boolean {
            return dbHelper.saveFullState(json)
        }

        @JavascriptInterface
        fun dbLoadAll(): String {
            return dbHelper.loadFullState()
        }

        @JavascriptInterface
        fun dbStats(): String {
            return dbHelper.getStatsJson()
        }

        @JavascriptInterface
        fun setSystemBarColor(hexColor: String, lightIcons: Boolean) {
            runOnUiThread {
                try {
                    val col = Color.parseColor(hexColor)
                    window.statusBarColor = col
                    window.navigationBarColor = col
                    WindowCompat.getInsetsController(window, window.decorView)?.apply {
                        isAppearanceLightStatusBars = lightIcons
                        isAppearanceLightNavigationBars = lightIcons
                    }
                } catch (_: Exception) {}
            }
        }

        @JavascriptInterface
        fun notifyNow(title: String, body: String, channel: String) {
            val ch = when (channel) {
                "namaz", "bela_namaz" -> NotificationHelper.CHANNEL_NAMAZ
                "reminder", "weather", "bela_weather", "bela_reminders" -> NotificationHelper.CHANNEL_REMINDERS
                else -> NotificationHelper.CHANNEL_ALARMS
            }
            NotificationHelper.showNotification(
                context = this@MainActivity,
                id = (System.currentTimeMillis() and 0x7FFFFFFF).toInt(),
                channelId = ch,
                title = title,
                body = body,
                includeMasjidAction = (ch == NotificationHelper.CHANNEL_NAMAZ)
            )
        }

        @JavascriptInterface
        fun scheduleExactAlarm(id: Int, triggerMs: Long, title: String, body: String, channel: String): Boolean {
            val ch = when (channel) {
                "namaz", "bela_namaz" -> NotificationHelper.CHANNEL_NAMAZ
                "reminder", "weather", "bela_weather", "bela_reminders" -> NotificationHelper.CHANNEL_REMINDERS
                else -> NotificationHelper.CHANNEL_ALARMS
            }
            return AlarmScheduler.schedule(
                context = this@MainActivity,
                requestCode = id,
                triggerAtMillis = triggerMs,
                title = title,
                body = body,
                channelId = ch,
                skipOnOffDay = false,
                repeatDaily = false
            )
        }

        @JavascriptInterface
        fun pickAlarmRingtone() {
            runOnUiThread {
                val curUri = getSharedPreferences("bela_private_prefs", MODE_PRIVATE)
                    .getString("alarm_ringtone_uri", "") ?: ""
                val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                    putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
                    putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                    putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                    putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Choose Bela Alarm Ringtone")
                    if (curUri.isNotBlank()) {
                        putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, Uri.parse(curUri))
                    }
                }
                try {
                    ringtoneLauncher.launch(intent)
                } catch (_: Exception) {
                    Toast.makeText(this@MainActivity, "Ringtone picker unavailable on this device.", Toast.LENGTH_SHORT).show()
                }
            }
        }

        @JavascriptInterface
        fun getAlarmRingtoneName(): String {
            return getSharedPreferences("bela_private_prefs", MODE_PRIVATE)
                .getString("alarm_ringtone_name", "Default Alarm") ?: "Default Alarm"
        }

        @JavascriptInterface
        fun scheduleDailyAlarm(id: Int, hour: Int, minute: Int, title: String, body: String, skipOnOffDay: Boolean): Boolean {
            val nextMs = AlarmScheduler.nextOccurrenceMillis(hour, minute)
            return AlarmScheduler.schedule(
                context = this@MainActivity,
                requestCode = id,
                triggerAtMillis = nextMs,
                title = title,
                body = body,
                channelId = NotificationHelper.CHANNEL_ALARMS,
                skipOnOffDay = skipOnOffDay,
                repeatDaily = true,
                hour = hour,
                minute = minute,
                ringtoneUri = getSharedPreferences("bela_private_prefs", MODE_PRIVATE).getString("alarm_ringtone_uri", "") ?: ""
            )
        }

        @JavascriptInterface
        fun cancelAlarm(id: Int) {
            AlarmScheduler.cancel(this@MainActivity, id)
            NotificationHelper.cancelNotification(this@MainActivity, id)
        }

        @JavascriptInterface
        fun saveWeekendDays(csv: String) {
            AlarmScheduler.saveWeekendDaysCsv(this@MainActivity, csv)
        }

        @JavascriptInterface
        fun setTourModePaused(paused: Boolean) {
            AlarmScheduler.setTourModePaused(this@MainActivity, paused)
        }

        @JavascriptInterface
        fun getPrayerTimesJson(hanafi: Boolean): String {
            return PrayerTimeEngine.getTodayTimesJson(hanafi = hanafi)
        }

        @JavascriptInterface
        fun getPrayerTimesJsonFor(lat: Double, lon: Double, hanafi: Boolean, tzId: String): String {
            val safeTz = if (tzId.isBlank()) TimeZone.getDefault().id else tzId
            return PrayerTimeEngine.getTodayTimesJson(latitude = lat, longitude = lon, hanafi = hanafi, tzId = safeTz)
        }

        @JavascriptInterface
        fun openMasjidNearMe() {
            runOnUiThread {
                try {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=masjid")))
                } catch (_: Exception) {
                    Toast.makeText(this@MainActivity, "No Maps app found on device", Toast.LENGTH_SHORT).show()
                }
            }
        }

        @JavascriptInterface
        fun openExactAlarmSettings() {
            runOnUiThread {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    try {
                        startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                            data = Uri.parse("package:$packageName")
                        })
                    } catch (_: Exception) {}
                }
            }
        }

        @JavascriptInterface
        fun startVoiceInput(langCode: String) {
            runOnUiThread {
                val targetLang = if (langCode == "bn") "bn-BD" else "en-US"
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, targetLang)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, targetLang)
                    putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, false)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                    putExtra(
                        RecognizerIntent.EXTRA_PROMPT,
                        if (langCode == "bn") "বলুন: যেমন সকাল সাতটায় এলার্ম" else "Say: Alarm at 7:30 AM wake up"
                    )
                }
                try {
                    voiceLauncher.launch(intent)
                } catch (_: Exception) {
                    Toast.makeText(this@MainActivity, "Google Voice Typing not available on this phone.", Toast.LENGTH_LONG).show()
                }
            }
        }

        @JavascriptInterface
        fun updateWidget(json: String) {
            BelaWidgetProvider.saveAndRefresh(this@MainActivity, json)
        }

        @JavascriptInterface
        fun shareText(title: String, body: String) {
            runOnUiThread {
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, title)
                    putExtra(Intent.EXTRA_TEXT, body)
                }
                startActivity(Intent.createChooser(send, title))
            }
        }

        @JavascriptInterface
        fun isDndGranted(): Boolean {
            return PrayerDndHelper.isPermissionGranted(this@MainActivity)
        }

        @JavascriptInterface
        fun openDndSettings() {
            runOnUiThread { PrayerDndHelper.openDndSettings(this@MainActivity) }
        }

        @JavascriptInterface
        fun schedulePrayerDnd(id: Int, startMs: Long, durationMins: Int, label: String): Boolean {
            return PrayerDndHelper.scheduleSilentWindow(this@MainActivity, id, startMs, durationMins, label)
        }

        @JavascriptInterface
        fun syncHolidays(countryCode: String, year: Int): Boolean {
            return HolidaySyncRepository.syncYearlyHolidays(this@MainActivity, countryCode, year).isSuccess
        }

        @JavascriptInterface
        fun getCachedHolidaysJson(countryCode: String, year: Int): String {
            return HolidaySyncRepository.readCachedJson(this@MainActivity, countryCode, year.toString()) ?: "[]"
        }
    }

    override fun onDestroy() {
        dbHelper.close()
        webView.destroy()
        super.onDestroy()
    }
}
