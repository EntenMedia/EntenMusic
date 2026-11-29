package de.entenmedia.entenmusic.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

data class LibraryTrack(
    val id: Long,
    val uri: String,
    val title: String,
    val mimeType: String?,
    val addedAt: Long,
    val lastPlayedAt: Long?,
    val playCount: Int
)

/**
 * On-device catalogue for user-selected audio documents.
 * Audio files stay at their original locations; only metadata and document
 * URIs are stored here. Call database methods from Dispatchers.IO.
 */
class TrackDatabase(context: Context) : SQLiteOpenHelper(
    context.applicationContext,
    DATABASE_NAME,
    null,
    DATABASE_VERSION
) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE $TABLE_TRACKS (
                $COLUMN_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COLUMN_URI TEXT NOT NULL UNIQUE,
                $COLUMN_TITLE TEXT NOT NULL,
                $COLUMN_MIME TEXT,
                $COLUMN_ADDED_AT INTEGER NOT NULL,
                $COLUMN_LAST_PLAYED_AT INTEGER,
                $COLUMN_PLAY_COUNT INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX index_tracks_title ON $TABLE_TRACKS($COLUMN_TITLE COLLATE NOCASE)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Add explicit, incremental migrations when the schema changes.
    }

    fun addTrack(uri: String, title: String, mimeType: String?): Long {
        val values = ContentValues().apply {
            put(COLUMN_URI, uri)
            put(COLUMN_TITLE, title)
            put(COLUMN_MIME, mimeType)
            put(COLUMN_ADDED_AT, System.currentTimeMillis())
        }
        val inserted = writableDatabase.insertWithOnConflict(
            TABLE_TRACKS,
            null,
            values,
            SQLiteDatabase.CONFLICT_IGNORE
        )
        if (inserted != -1L) return inserted

        val update = ContentValues().apply {
            put(COLUMN_TITLE, title)
            put(COLUMN_MIME, mimeType)
        }
        writableDatabase.update(TABLE_TRACKS, update, "$COLUMN_URI = ?", arrayOf(uri))
        return findTrackId(uri)
    }

    fun markPlayed(uri: String) {
        writableDatabase.execSQL(
            """
            UPDATE $TABLE_TRACKS
            SET $COLUMN_LAST_PLAYED_AT = ?,
                $COLUMN_PLAY_COUNT = $COLUMN_PLAY_COUNT + 1
            WHERE $COLUMN_URI = ?
            """.trimIndent(),
            arrayOf(System.currentTimeMillis(), uri)
        )
    }

    fun getTracks(): List<LibraryTrack> {
        val tracks = mutableListOf<LibraryTrack>()
        readableDatabase.query(
            TABLE_TRACKS,
            arrayOf(
                COLUMN_ID,
                COLUMN_URI,
                COLUMN_TITLE,
                COLUMN_MIME,
                COLUMN_ADDED_AT,
                COLUMN_LAST_PLAYED_AT,
                COLUMN_PLAY_COUNT
            ),
            null,
            null,
            null,
            null,
            "$COLUMN_TITLE COLLATE NOCASE ASC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                tracks += LibraryTrack(
                    id = cursor.getLong(0),
                    uri = cursor.getString(1),
                    title = cursor.getString(2),
                    mimeType = cursor.getString(3),
                    addedAt = cursor.getLong(4),
                    lastPlayedAt = if (cursor.isNull(5)) null else cursor.getLong(5),
                    playCount = cursor.getInt(6)
                )
            }
        }
        return tracks
    }

    private fun findTrackId(uri: String): Long {
        readableDatabase.query(
            TABLE_TRACKS,
            arrayOf(COLUMN_ID),
            "$COLUMN_URI = ?",
            arrayOf(uri),
            null,
            null,
            null
        ).use { cursor ->
            return if (cursor.moveToFirst()) cursor.getLong(0) else -1L
        }
    }

    companion object {
        private const val DATABASE_NAME = "entenmusic-library.db"
        private const val DATABASE_VERSION = 1
        private const val TABLE_TRACKS = "library_tracks"
        private const val COLUMN_ID = "id"
        private const val COLUMN_URI = "uri"
        private const val COLUMN_TITLE = "title"
        private const val COLUMN_MIME = "mime_type"
        private const val COLUMN_ADDED_AT = "added_at"
        private const val COLUMN_LAST_PLAYED_AT = "last_played_at"
        private const val COLUMN_PLAY_COUNT = "play_count"
    }
}
