package app.bela.rhythm

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import org.json.JSONObject

/**
 * Native Android home screen widget displaying live weather, next alarm,
 * smart advice tip, next Namaz, and holiday countdown.
 */
class BelaWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_DATA, "{}") ?: "{}"
        val data = try { JSONObject(raw) } catch (_: Exception) { JSONObject() }

        val openIntent = Intent(context, MainActivity::class.java)
        val openPending = PendingIntent.getActivity(
            context,
            9001,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        for (id in appWidgetIds) {
            val views = RemoteViews(context.packageName, R.layout.widget_bela).apply {
                setTextViewText(R.id.w_weather, data.optString("weather", "Dhaka"))
                setTextViewText(R.id.w_alarm, data.optString("alarm", "Open Bela"))
                setTextViewText(R.id.w_tip, data.optString("tip", "Tap to view today's rhythm"))
                setTextViewText(R.id.w_meta, data.optString("meta", "Namaz · Holidays"))
                setOnClickPendingIntent(R.id.widget_root, openPending)
            }
            appWidgetManager.updateAppWidget(id, views)
        }
    }

    companion object {
        private const val PREFS = "bela_widget_prefs"
        private const val KEY_DATA = "widget_json"

        fun saveAndRefresh(context: Context, json: String) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(KEY_DATA, json).apply()
            val mgr = AppWidgetManager.getInstance(context)
            val cn = ComponentName(context, BelaWidgetProvider::class.java)
            val ids = mgr.getAppWidgetIds(cn)
            if (ids.isNotEmpty()) {
                val intent = Intent(context, BelaWidgetProvider::class.java).apply {
                    action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
                }
                context.sendBroadcast(intent)
            }
        }
    }
}
