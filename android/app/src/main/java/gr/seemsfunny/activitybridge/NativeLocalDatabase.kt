package gr.seemsfunny.activitybridge

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import org.json.JSONArray
import org.json.JSONObject

data class NativeReminder(
    val id: String,
    val title: String,
    val notes: String,
    val date: String,
    val time: String,
    val repeat: String,
    val category: String,
    val enabled: Boolean,
    val completed: Boolean,
    val lastFiredAt: Long?
)

data class NativeParkingPosition(
    val id: Long,
    val latitude: Double,
    val longitude: Double,
    val accuracy: Float,
    val savedAt: Long,
    val address: String,
    val addressLookedUp: Boolean
)

class NativeLocalDatabase private constructor(context: Context) :
    SQLiteOpenHelper(context.applicationContext, "applications-local-v1.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE reminders(
                id TEXT PRIMARY KEY NOT NULL,
                title TEXT NOT NULL,
                notes TEXT NOT NULL DEFAULT '',
                date TEXT NOT NULL,
                at_time TEXT NOT NULL,
                repeat_rule TEXT NOT NULL,
                category TEXT NOT NULL,
                enabled INTEGER NOT NULL DEFAULT 1,
                completed INTEGER NOT NULL DEFAULT 0,
                last_fired_at INTEGER
            )""".trimIndent()
        )
        db.execSQL(
            """CREATE TABLE parking_positions(
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                latitude REAL NOT NULL,
                longitude REAL NOT NULL,
                accuracy REAL NOT NULL,
                saved_at INTEGER NOT NULL,
                address TEXT NOT NULL DEFAULT '',
                address_looked_up INTEGER NOT NULL DEFAULT 0
            )""".trimIndent()
        )
        db.execSQL("CREATE INDEX reminders_date_time_idx ON reminders(date, at_time)")
        db.execSQL("CREATE INDEX parking_saved_at_idx ON parking_positions(saved_at DESC)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Additive schema migrations are required before increasing the database version.
    }

    fun reminders(): List<NativeReminder> {
        val db = readableDatabase
        return db.query(
            "reminders", null, null, null, null, null, "date ASC, at_time ASC, title COLLATE NOCASE ASC"
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(
                        NativeReminder(
                            cursor.getString(cursor.getColumnIndexOrThrow("id")),
                            cursor.getString(cursor.getColumnIndexOrThrow("title")),
                            cursor.getString(cursor.getColumnIndexOrThrow("notes")),
                            cursor.getString(cursor.getColumnIndexOrThrow("date")),
                            cursor.getString(cursor.getColumnIndexOrThrow("at_time")),
                            cursor.getString(cursor.getColumnIndexOrThrow("repeat_rule")),
                            cursor.getString(cursor.getColumnIndexOrThrow("category")),
                            cursor.getInt(cursor.getColumnIndexOrThrow("enabled")) != 0,
                            cursor.getInt(cursor.getColumnIndexOrThrow("completed")) != 0,
                            if (cursor.isNull(cursor.getColumnIndexOrThrow("last_fired_at"))) null
                            else cursor.getLong(cursor.getColumnIndexOrThrow("last_fired_at"))
                        )
                    )
                }
            }
        }
    }

    fun saveReminder(reminder: NativeReminder) {
        require(reminder.id.isNotBlank() && reminder.id.length <= 110)
        require(reminder.title.isNotBlank() && reminder.title.length <= 110)
        require(reminder.notes.length <= 500)
        require(reminder.date.matches(Regex("^\\d{4}-\\d{2}-\\d{2}$")))
        require(reminder.time.matches(Regex("^(?:[01]\\d|2[0-3]):[0-5]\\d$")))
        require(reminder.repeat in setOf("once", "daily", "weekdays", "weekly", "monthly"))
        require(reminder.category in setOf("general", "bike", "work", "home", "health"))
        val values = ContentValues().apply {
            put("id", reminder.id)
            put("title", reminder.title.trim())
            put("notes", reminder.notes)
            put("date", reminder.date)
            put("at_time", reminder.time)
            put("repeat_rule", reminder.repeat)
            put("category", reminder.category)
            put("enabled", if (reminder.enabled) 1 else 0)
            put("completed", if (reminder.completed) 1 else 0)
            if (reminder.lastFiredAt == null) putNull("last_fired_at") else put("last_fired_at", reminder.lastFiredAt)
        }
        writableDatabase.insertWithOnConflict("reminders", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun deleteReminder(id: String) {
        writableDatabase.delete("reminders", "id=?", arrayOf(id))
    }

    fun replaceReminders(items: List<NativeReminder>) {
        require(items.size <= 10000)
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("reminders", null, null)
            items.forEach { reminder ->
                val values = ContentValues().apply {
                    put("id", reminder.id); put("title", reminder.title); put("notes", reminder.notes)
                    put("date", reminder.date); put("at_time", reminder.time); put("repeat_rule", reminder.repeat)
                    put("category", reminder.category); put("enabled", if (reminder.enabled) 1 else 0)
                    put("completed", if (reminder.completed) 1 else 0)
                    if (reminder.lastFiredAt == null) putNull("last_fired_at") else put("last_fired_at", reminder.lastFiredAt)
                }
                db.insertOrThrow("reminders", null, values)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun exportReminders(): String {
        val rows = JSONArray()
        reminders().forEach { r ->
            rows.put(
                JSONObject()
                    .put("id", r.id).put("title", r.title).put("notes", r.notes)
                    .put("date", r.date).put("time", r.time).put("repeat", r.repeat)
                    .put("category", r.category).put("enabled", r.enabled)
                    .put("completed", r.completed).put("lastFiredAt", r.lastFiredAt ?: JSONObject.NULL)
            )
        }
        return JSONObject().put("version", 1).put("exportedAt", java.time.Instant.now().toString())
            .put("reminders", rows).toString(2)
    }

    fun importReminders(raw: String): Int {
        require(raw.length <= 5_000_000) { "Το αρχείο είναι πολύ μεγάλο." }
        val root = JSONObject(raw)
        require(root.optInt("version") == 1) { "Μη υποστηριζόμενη έκδοση αντιγράφου." }
        val rows = root.optJSONArray("reminders") ?: error("Δεν βρέθηκε λίστα υπενθυμίσεων.")
        require(rows.length() <= 10000) { "Υπερβολικά πολλές υπενθυμίσεις." }
        val imported = buildList {
            for (i in 0 until rows.length()) {
                val item = rows.optJSONObject(i) ?: continue
                val id = item.optString("id")
                val title = item.optString("title").trim()
                val date = item.optString("date")
                val time = item.optString("time")
                val repeat = item.optString("repeat", "once")
                val category = item.optString("category", "general")
                if (id.isBlank() || title.isBlank() || !date.matches(Regex("^\\d{4}-\\d{2}-\\d{2}$")) ||
                    !time.matches(Regex("^(?:[01]\\d|2[0-3]):[0-5]\\d$")) ||
                    repeat !in setOf("once", "daily", "weekdays", "weekly", "monthly") ||
                    category !in setOf("general", "bike", "work", "home", "health")) continue
                add(
                    NativeReminder(
                        id.take(110), title.take(110), item.optString("notes").take(500),
                        date, time, repeat, category, item.optBoolean("enabled", true),
                        item.optBoolean("completed", false),
                        if (item.isNull("lastFiredAt")) null else item.optLong("lastFiredAt")
                    )
                )
            }
        }
        replaceReminders(imported)
        return imported.size
    }

    fun parkingPositions(limit: Int = 5): List<NativeParkingPosition> {
        return readableDatabase.query(
            "parking_positions", null, null, null, null, null, "saved_at DESC", limit.coerceIn(1, 500).toString()
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(
                    NativeParkingPosition(
                        cursor.getLong(cursor.getColumnIndexOrThrow("id")),
                        cursor.getDouble(cursor.getColumnIndexOrThrow("latitude")),
                        cursor.getDouble(cursor.getColumnIndexOrThrow("longitude")),
                        cursor.getFloat(cursor.getColumnIndexOrThrow("accuracy")),
                        cursor.getLong(cursor.getColumnIndexOrThrow("saved_at")),
                        cursor.getString(cursor.getColumnIndexOrThrow("address")),
                        cursor.getInt(cursor.getColumnIndexOrThrow("address_looked_up")) != 0
                    )
                )
            }
        }
    }

    fun saveParkingPosition(latitude: Double, longitude: Double, accuracy: Float, savedAt: Long = System.currentTimeMillis(), address: String = "", addressLookedUp: Boolean = false): Long {
        require(latitude.isFinite() && latitude in -90.0..90.0)
        require(longitude.isFinite() && longitude in -180.0..180.0)
        require(accuracy.isFinite() && accuracy >= 0f)
        val values = ContentValues().apply {
            put("latitude", latitude); put("longitude", longitude)
            put("accuracy", accuracy); put("saved_at", savedAt)
            put("address", address.take(250)); put("address_looked_up", if (addressLookedUp) 1 else 0)
        }
        val id = writableDatabase.insertOrThrow("parking_positions", null, values)
        writableDatabase.execSQL(
            "DELETE FROM parking_positions WHERE id NOT IN (SELECT id FROM parking_positions ORDER BY saved_at DESC LIMIT 5)"
        )
        return id
    }

    fun updateParkingAddress(id: Long, address: String, lookedUp: Boolean) {
        writableDatabase.update(
            "parking_positions",
            ContentValues().apply {
                put("address", address.take(250))
                put("address_looked_up", if (lookedUp) 1 else 0)
            },
            "id=?",
            arrayOf(id.toString())
        )
    }

    fun deleteParkingPosition(id: Long) {
        writableDatabase.delete("parking_positions", "id=?", arrayOf(id.toString()))
    }

    companion object {
        @Volatile private var instance: NativeLocalDatabase? = null
        fun get(context: Context): NativeLocalDatabase =
            instance ?: synchronized(this) {
                instance ?: NativeLocalDatabase(context).also { instance = it }
            }
    }
}
