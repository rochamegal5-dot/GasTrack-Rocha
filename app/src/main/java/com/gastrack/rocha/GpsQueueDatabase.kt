package com.gastrack.rocha

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

data class PendingGps(val eventId: String, val payload: String)

class GpsQueueDatabase(context: Context) :
    SQLiteOpenHelper(context, "gastrack_gps_queue.db", null, 1) {

    companion object {
        private const val TABLE = "pending_gps"
        private const val MAX_PENDING = 50000
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE $TABLE (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                event_id TEXT NOT NULL UNIQUE,
                payload TEXT NOT NULL,
                created_at INTEGER NOT NULL
            )""".trimIndent()
        )
        db.execSQL("CREATE INDEX idx_pending_gps_created ON $TABLE(id)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // No destructive upgrades: queued GPS data must be preserved.
    }

    @Synchronized
    fun enqueue(eventId: String, payload: String): Boolean {
        val db = writableDatabase
        val count = db.rawQuery("SELECT COUNT(*) FROM $TABLE", null).use {
            if (it.moveToFirst()) it.getInt(0) else 0
        }
        if (count >= MAX_PENDING) return false

        val values = ContentValues().apply {
            put("event_id", eventId)
            put("payload", payload)
            put("created_at", System.currentTimeMillis())
        }
        return db.insertWithOnConflict(TABLE, null, values, SQLiteDatabase.CONFLICT_IGNORE) != -1L
    }

    @Synchronized
    fun oldest(): PendingGps? {
        return readableDatabase.rawQuery(
            "SELECT event_id, payload FROM $TABLE ORDER BY id ASC LIMIT 1",
            null
        ).use { cursor ->
            if (!cursor.moveToFirst()) null
            else PendingGps(cursor.getString(0), cursor.getString(1))
        }
    }

    @Synchronized
    fun remove(eventId: String) {
        writableDatabase.delete(TABLE, "event_id = ?", arrayOf(eventId))
    }

    @Synchronized
    fun pendingCount(): Int {
        return readableDatabase.rawQuery("SELECT COUNT(*) FROM $TABLE", null).use {
            if (it.moveToFirst()) it.getInt(0) else 0
        }
    }
}
