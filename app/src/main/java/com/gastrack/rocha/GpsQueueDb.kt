package com.gastrack.rocha

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/**
 * Cola persistente de ubicaciones. Los registros solo se eliminan después
 * de recibir HTTP 2xx y una respuesta JSON con ok=true.
 */
class GpsQueueDb(context: Context) : SQLiteOpenHelper(
    context.applicationContext,
    "gastrack_gps_queue.db",
    null,
    1
) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE gps_queue (
                event_id TEXT PRIMARY KEY NOT NULL,
                payload TEXT NOT NULL,
                created_at INTEGER NOT NULL
            )""".trimIndent()
        )
        db.execSQL("CREATE INDEX gps_queue_created_idx ON gps_queue(created_at)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // No se descartan eventos existentes al actualizar.
    }

    @Synchronized
    fun enqueue(eventId: String, payload: String) {
        val values = ContentValues().apply {
            put("event_id", eventId)
            put("payload", payload)
            put("created_at", System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict(
            "gps_queue",
            null,
            values,
            SQLiteDatabase.CONFLICT_IGNORE
        )
    }

    @Synchronized
    fun oldest(): Pair<String, String>? {
        readableDatabase.rawQuery(
            "SELECT event_id, payload FROM gps_queue ORDER BY created_at ASC LIMIT 1",
            null
        ).use { cursor ->
            if (!cursor.moveToFirst()) return null
            return cursor.getString(0) to cursor.getString(1)
        }
    }

    @Synchronized
    fun remove(eventId: String) {
        writableDatabase.delete("gps_queue", "event_id = ?", arrayOf(eventId))
    }

    @Synchronized
    fun pendingCount(): Int {
        readableDatabase.rawQuery("SELECT COUNT(*) FROM gps_queue", null).use { cursor ->
            return if (cursor.moveToFirst()) cursor.getInt(0) else 0
        }
    }
}
