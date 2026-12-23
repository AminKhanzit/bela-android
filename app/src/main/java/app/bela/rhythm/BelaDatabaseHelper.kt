package app.bela.rhythm

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import org.json.JSONArray
import org.json.JSONObject

/**
 * Local, private, offline-first SQLite database (bela_app.db) storing all user data
 * across normalized tables: alarms, tasks, notes, habits, custom_holidays, tours, kv_settings.
 */
class BelaDatabaseHelper(context: Context) : SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS alarms (
                id INTEGER PRIMARY KEY,
                payload TEXT NOT NULL
            )
        """.trimIndent())
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS tasks (
                id INTEGER PRIMARY KEY,
                payload TEXT NOT NULL
            )
        """.trimIndent())
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS notes (
                id INTEGER PRIMARY KEY,
                payload TEXT NOT NULL
            )
        """.trimIndent())
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS habits (
                id INTEGER PRIMARY KEY,
                payload TEXT NOT NULL
            )
        """.trimIndent())
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS custom_holidays (
                id TEXT PRIMARY KEY,
                payload TEXT NOT NULL
            )
        """.trimIndent())
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS tours (
                id TEXT PRIMARY KEY,
                payload TEXT NOT NULL
            )
        """.trimIndent())
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS kv_settings (
                k TEXT PRIMARY KEY,
                v TEXT NOT NULL
            )
        """.trimIndent())
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        onCreate(db)
    }

    fun saveFullState(jsonString: String): Boolean {
        return try {
            val root = JSONObject(jsonString)
            val db = writableDatabase
            db.beginTransaction()
            try {
                // Save normalized list tables
                syncTable(db, "alarms", root.optJSONArray("alarms"), numericId = true)
                syncTable(db, "tasks", root.optJSONArray("tasks"), numericId = true)
                syncTable(db, "notes", root.optJSONArray("notes"), numericId = true)
                syncTable(db, "habits", root.optJSONArray("habits"), numericId = true)
                syncTable(db, "custom_holidays", root.optJSONArray("customHolidays"), numericId = false)
                syncTable(db, "tours", root.optJSONArray("tours"), numericId = false)

                // Store full snapshot & scalar settings in kv_settings
                val cv = ContentValues().apply {
                    put("k", "full_state_json")
                    put("v", jsonString)
                }
                db.insertWithOnConflict("kv_settings", null, cv, SQLiteDatabase.CONFLICT_REPLACE)

                val meta = ContentValues().apply {
                    put("k", "last_saved_ms")
                    put("v", System.currentTimeMillis().toString())
                }
                db.insertWithOnConflict("kv_settings", null, meta, SQLiteDatabase.CONFLICT_REPLACE)

                db.setTransactionSuccessful()
                true
            } finally {
                db.endTransaction()
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun syncTable(db: SQLiteDatabase, table: String, arr: JSONArray?, numericId: Boolean) {
        if (arr == null) return
        db.delete(table, null, null)
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val cv = ContentValues()
            if (numericId) {
                val id = obj.optLong("id", (i + 1).toLong())
                cv.put("id", id)
            } else {
                val id = obj.optString("id", "item_$i")
                cv.put("id", id)
            }
            cv.put("payload", obj.toString())
            db.insertWithOnConflict(table, null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        }
    }

    fun loadFullState(): String {
        return try {
            val db = readableDatabase
            val cursor = db.rawQuery("SELECT v FROM kv_settings WHERE k = ? LIMIT 1", arrayOf("full_state_json"))
            cursor.use {
                if (it.moveToFirst()) it.getString(0) ?: "" else ""
            }
        } catch (_: Exception) {
            ""
        }
    }

    fun getStatsJson(): String {
        val db = readableDatabase
        fun count(table: String): Int {
            val c = db.rawQuery("SELECT COUNT(*) FROM $table", null)
            return c.use { if (it.moveToFirst()) it.getInt(0) else 0 }
        }
        return JSONObject().apply {
            put("engine", "SQLite")
            put("dbName", DB_NAME)
            put("alarms", count("alarms"))
            put("tasks", count("tasks"))
            put("notes", count("notes"))
            put("habits", count("habits"))
            put("tours", count("tours"))
            put("holidays", count("custom_holidays"))
        }.toString()
    }

    companion object {
        const val DB_NAME = "bela_app.db"
        const val DB_VERSION = 1
    }
}
