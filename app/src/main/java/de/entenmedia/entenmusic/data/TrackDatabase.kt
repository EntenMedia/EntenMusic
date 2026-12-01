package de.entenmedia.entenmusic.data

import de.entenmedia.entenmusic.MediaLibrarySearch

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

data class TrackImport(
    val uri: String,
    val title: String,
    val mimeType: String?,
    val artist: String?,
    val album: String?,
    val genre: String?,
    val durationMs: Long?
)

data class LibraryTrack(
    val id: Long, val uri: String, val title: String, val mimeType: String?,
    val addedAt: Long, val lastPlayedAt: Long?, val playCount: Int
)

data class PlaylistSummary(
    val id: Long, val name: String, val trackIds: Set<Long>, val coverUri: String?,
    val rejectedSuggestionIds: Set<Long> = emptySet()
) {
    val trackCount: Int get() = trackIds.size
}

data class ListeningSummary(val trackId: Long, val uri: String, val title: String, val playCount: Int, val lastPlayedAt: Long)

data class GenreListeningSummary(val genre: String, val playCount: Int, val lastPlayedAt: Long)
data class MetadataListeningSummary(val name: String, val playCount: Int, val lastPlayedAt: Long)

data class AnnualRecap(
    val year: Int,
    val createdAt: Long,
    val totalMusicListeningMs: Long,
    val mostActiveMonth: Int?,
    val topTrackTitle: String?,
    val topArtist: String?,
    val topAlbum: String?,
    val topGenre: String?,
    val topTracksJson: String,
    val genreTopTracksJson: String,
    val radioSummaryJson: String,
    val monthlyListeningJson: String = "[]"
)

/** Local media catalogue. Call all database methods from Dispatchers.IO. */
class TrackDatabase(context: Context, profileId: String, useLegacyDatabase: Boolean) : SQLiteOpenHelper(
    context.applicationContext,
    if (useLegacyDatabase) DATABASE_NAME else DATABASE_NAME.removeSuffix(".db") + "-" + profileId + ".db",
    null,
    DATABASE_VERSION
) {
    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        createTrackTable(db)
        createPlaylistTables(db)
        createListeningHistoryTable(db)
        createRejectedSuggestionTable(db)
        createAnnualRecapTable(db)
        createPlaybackPositionTable(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) createPlaylistTables(db)
        if (oldVersion == 2) db.execSQL("ALTER TABLE $TABLE_PLAYLISTS ADD COLUMN $COLUMN_COVER_URI TEXT")
        if (oldVersion < 4) createListeningHistoryTable(db)
        if (oldVersion < 5) createRejectedSuggestionTable(db)
        if (oldVersion < 6) {
            db.execSQL("DROP INDEX IF EXISTS index_listening_history_played_at")
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS index_listening_history_played_track " +
                    "ON $TABLE_LISTENING_HISTORY($COLUMN_PLAYED_AT, $COLUMN_HISTORY_TRACK_ID)"
            )
        }
        if (oldVersion < 7) addTrackMetadataColumns(db)
        if (oldVersion < 8) db.execSQL("ALTER TABLE $TABLE_LISTENING_HISTORY ADD COLUMN $COLUMN_LISTENING_DURATION_MS INTEGER NOT NULL DEFAULT 0")
        if (oldVersion < 9) createAnnualRecapTable(db)
        if (oldVersion < 10) db.execSQL("ALTER TABLE $TABLE_ANNUAL_RECAPS ADD COLUMN monthly_listening_json TEXT NOT NULL DEFAULT '[]'")
        if (oldVersion < 11) createListeningHistoryTrackIndex(db)
        if (oldVersion < 12) {
            db.execSQL("CREATE INDEX IF NOT EXISTS index_tracks_genre ON $TABLE_TRACKS($COLUMN_GENRE COLLATE NOCASE)")
        }
        if (oldVersion < 13) createPlaybackPositionTable(db)
    }

    private fun createPlaybackPositionTable(db: SQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS $TABLE_PLAYBACK_POSITIONS (
                media_key TEXT PRIMARY KEY,
                title TEXT NOT NULL,
                artist TEXT,
                album TEXT,
                duration_ms INTEGER,
                position_ms INTEGER NOT NULL,
                updated_at INTEGER NOT NULL,
                device_id TEXT NOT NULL,
                syncable INTEGER NOT NULL DEFAULT 0
            )
        """.trimIndent())
        db.execSQL("CREATE INDEX IF NOT EXISTS index_playback_positions_sync ON $TABLE_PLAYBACK_POSITIONS(syncable, updated_at DESC)")
    }

    private fun addTrackMetadataColumns(db: SQLiteDatabase) {
        db.execSQL("ALTER TABLE $TABLE_TRACKS ADD COLUMN $COLUMN_ARTIST TEXT")
        db.execSQL("ALTER TABLE $TABLE_TRACKS ADD COLUMN $COLUMN_ALBUM TEXT")
        db.execSQL("ALTER TABLE $TABLE_TRACKS ADD COLUMN $COLUMN_GENRE TEXT")
        db.execSQL("ALTER TABLE $TABLE_TRACKS ADD COLUMN $COLUMN_DURATION_MS INTEGER")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_tracks_genre ON $TABLE_TRACKS($COLUMN_GENRE COLLATE NOCASE)")
    }

    private fun createTrackTable(db: SQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE $TABLE_TRACKS (
                $COLUMN_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COLUMN_URI TEXT NOT NULL UNIQUE,
                $COLUMN_TITLE TEXT NOT NULL,
                $COLUMN_MIME TEXT,
                $COLUMN_ADDED_AT INTEGER NOT NULL,
                $COLUMN_LAST_PLAYED_AT INTEGER,
                $COLUMN_PLAY_COUNT INTEGER NOT NULL DEFAULT 0,
                $COLUMN_ARTIST TEXT,
                $COLUMN_ALBUM TEXT,
                $COLUMN_GENRE TEXT,
                $COLUMN_DURATION_MS INTEGER
            )
        """.trimIndent())
        db.execSQL("CREATE INDEX index_tracks_title ON $TABLE_TRACKS($COLUMN_TITLE COLLATE NOCASE)")
        db.execSQL("CREATE INDEX index_tracks_genre ON $TABLE_TRACKS($COLUMN_GENRE COLLATE NOCASE)")
    }

    private fun createListeningHistoryTable(db: SQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS $TABLE_LISTENING_HISTORY (
                $COLUMN_HISTORY_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COLUMN_HISTORY_TRACK_ID INTEGER NOT NULL,
                $COLUMN_PLAYED_AT INTEGER NOT NULL,
                $COLUMN_LISTENING_DURATION_MS INTEGER NOT NULL DEFAULT 0,
                FOREIGN KEY ($COLUMN_HISTORY_TRACK_ID) REFERENCES $TABLE_TRACKS($COLUMN_ID) ON DELETE CASCADE
            )
        """.trimIndent())
        db.execSQL("CREATE INDEX IF NOT EXISTS index_listening_history_played_track ON $TABLE_LISTENING_HISTORY($COLUMN_PLAYED_AT, $COLUMN_HISTORY_TRACK_ID)")
        createListeningHistoryTrackIndex(db)
    }

    /** Speeds up per-track recent-history lookups without changing retained history. */
    private fun createListeningHistoryTrackIndex(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS index_listening_history_track_played " +
                "ON $TABLE_LISTENING_HISTORY($COLUMN_HISTORY_TRACK_ID, $COLUMN_PLAYED_AT DESC, $COLUMN_HISTORY_ID DESC)"
        )
    }

    private fun createPlaylistTables(db: SQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS $TABLE_PLAYLISTS (
                $COLUMN_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COLUMN_PLAYLIST_NAME TEXT NOT NULL,
                $COLUMN_PLAYLIST_CREATED_AT INTEGER NOT NULL,
                $COLUMN_COVER_URI TEXT
            )
        """.trimIndent())
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS $TABLE_PLAYLIST_TRACKS (
                $COLUMN_PLAYLIST_ID INTEGER NOT NULL,
                $COLUMN_TRACK_ID INTEGER NOT NULL,
                $COLUMN_POSITION INTEGER NOT NULL DEFAULT 0,
                PRIMARY KEY ($COLUMN_PLAYLIST_ID, $COLUMN_TRACK_ID),
                FOREIGN KEY ($COLUMN_PLAYLIST_ID) REFERENCES $TABLE_PLAYLISTS($COLUMN_ID) ON DELETE CASCADE,
                FOREIGN KEY ($COLUMN_TRACK_ID) REFERENCES $TABLE_TRACKS($COLUMN_ID) ON DELETE CASCADE
            )
        """.trimIndent())
        db.execSQL("CREATE INDEX IF NOT EXISTS index_playlist_tracks_order ON $TABLE_PLAYLIST_TRACKS($COLUMN_PLAYLIST_ID, $COLUMN_POSITION)")
    }

    private fun createAnnualRecapTable(db: SQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS $TABLE_ANNUAL_RECAPS (
                year INTEGER PRIMARY KEY,
                created_at INTEGER NOT NULL,
                total_music_listening_ms INTEGER NOT NULL DEFAULT 0,
                most_active_month INTEGER,
                top_track_title TEXT,
                top_artist TEXT,
                top_album TEXT,
                top_genre TEXT,
                top_tracks_json TEXT NOT NULL DEFAULT '[]',
                genre_top_tracks_json TEXT NOT NULL DEFAULT '{}',
                radio_summary_json TEXT NOT NULL DEFAULT '{}',
                monthly_listening_json TEXT NOT NULL DEFAULT '[]'
            )
        """.trimIndent())
    }

    private fun createRejectedSuggestionTable(db: SQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS $TABLE_REJECTED_SUGGESTIONS (
                $COLUMN_PLAYLIST_ID INTEGER NOT NULL,
                $COLUMN_TRACK_ID INTEGER NOT NULL,
                PRIMARY KEY ($COLUMN_PLAYLIST_ID, $COLUMN_TRACK_ID),
                FOREIGN KEY ($COLUMN_PLAYLIST_ID) REFERENCES $TABLE_PLAYLISTS($COLUMN_ID) ON DELETE CASCADE,
                FOREIGN KEY ($COLUMN_TRACK_ID) REFERENCES $TABLE_TRACKS($COLUMN_ID) ON DELETE CASCADE
            )
        """.trimIndent())
    }

    /** Store a completed calendar-year recap. Existing years are replaced atomically. */
    fun saveAnnualRecap(recap: AnnualRecap) {
        require(recap.year in 2000..9999) { "Invalid recap year." }
        val values = ContentValues().apply {
            put("year", recap.year)
            put("created_at", recap.createdAt)
            put("total_music_listening_ms", recap.totalMusicListeningMs.coerceAtLeast(0L))
            if (recap.mostActiveMonth == null) putNull("most_active_month")
            else put("most_active_month", recap.mostActiveMonth.coerceIn(1, 12))
            put("top_track_title", recap.topTrackTitle)
            put("top_artist", recap.topArtist)
            put("top_album", recap.topAlbum)
            put("top_genre", recap.topGenre)
            put("top_tracks_json", recap.topTracksJson)
            put("genre_top_tracks_json", recap.genreTopTracksJson)
            put("radio_summary_json", recap.radioSummaryJson)
            put("monthly_listening_json", recap.monthlyListeningJson)
        }
        writableDatabase.insertWithOnConflict(
            TABLE_ANNUAL_RECAPS, null, values, SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    /** Newest annual recaps first; radio summary is stored separately from music rankings. */
    fun getAnnualRecaps(limit: Int = 20): List<AnnualRecap> {
        val result = mutableListOf<AnnualRecap>()
        readableDatabase.query(
            TABLE_ANNUAL_RECAPS,
            arrayOf(
                "year", "created_at", "total_music_listening_ms", "most_active_month",
                "top_track_title", "top_artist", "top_album", "top_genre",
                "top_tracks_json", "genre_top_tracks_json", "radio_summary_json", "monthly_listening_json"
            ),
            null, null, null, null, "year DESC", limit.coerceIn(1, 100).toString()
        ).use { cursor ->
            while (cursor.moveToNext()) result += cursorToAnnualRecap(cursor)
        }
        return result
    }

    fun getAnnualRecap(year: Int): AnnualRecap? =
        readableDatabase.query(
            TABLE_ANNUAL_RECAPS,
            arrayOf(
                "year", "created_at", "total_music_listening_ms", "most_active_month",
                "top_track_title", "top_artist", "top_album", "top_genre",
                "top_tracks_json", "genre_top_tracks_json", "radio_summary_json", "monthly_listening_json"
            ),
            "year = ?", arrayOf(year.toString()), null, null, null
        ).use { cursor -> if (cursor.moveToFirst()) cursorToAnnualRecap(cursor) else null }

    private fun cursorToAnnualRecap(cursor: android.database.Cursor) = AnnualRecap(
        year = cursor.getInt(0),
        createdAt = cursor.getLong(1),
        totalMusicListeningMs = cursor.getLong(2),
        mostActiveMonth = if (cursor.isNull(3)) null else cursor.getInt(3),
        topTrackTitle = if (cursor.isNull(4)) null else cursor.getString(4),
        topArtist = if (cursor.isNull(5)) null else cursor.getString(5),
        topAlbum = if (cursor.isNull(6)) null else cursor.getString(6),
        topGenre = if (cursor.isNull(7)) null else cursor.getString(7),
        topTracksJson = cursor.getString(8),
        genreTopTracksJson = cursor.getString(9),
        radioSummaryJson = cursor.getString(10),
        monthlyListeningJson = cursor.getString(11)
    )

    /**
     * Imports a selected group of local audio files in one SQLite transaction.
     * This avoids a separate durable commit for every metadata field and track.
     * Call from Dispatchers.IO.
     */
    fun addTracks(tracks: List<TrackImport>) {
        if (tracks.isEmpty()) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            tracks.forEach { track ->
                addTrack(track.uri, track.title, track.mimeType)
                updateTrackMetadata(
                    track.uri,
                    track.artist,
                    track.album,
                    track.genre,
                    track.durationMs
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun addTrack(uri: String, title: String, mimeType: String?): Long {
        val values = ContentValues().apply {
            put(COLUMN_URI, uri); put(COLUMN_TITLE, title); put(COLUMN_MIME, mimeType)
            put(COLUMN_ADDED_AT, System.currentTimeMillis())
        }
        val inserted = writableDatabase.insertWithOnConflict(TABLE_TRACKS, null, values, SQLiteDatabase.CONFLICT_IGNORE)
        if (inserted != -1L) return inserted
        val update = ContentValues().apply { put(COLUMN_TITLE, title); put(COLUMN_MIME, mimeType) }
        writableDatabase.update(TABLE_TRACKS, update, "$COLUMN_URI = ?", arrayOf(uri))
        return findTrackId(uri)
    }

    fun deleteTrack(trackId: Long) {
        writableDatabase.delete(TABLE_TRACKS, "$COLUMN_ID = ?", arrayOf(trackId.toString()))
    }

    fun clearListeningHistory() {
        writableDatabase.beginTransaction()
        try {
            writableDatabase.delete(TABLE_LISTENING_HISTORY, null, null)
            writableDatabase.execSQL(
                "UPDATE $TABLE_TRACKS SET $COLUMN_LAST_PLAYED_AT = NULL, $COLUMN_PLAY_COUNT = 0"
            )
            writableDatabase.setTransactionSuccessful()
        } finally {
            writableDatabase.endTransaction()
        }
    }

    fun markPlayed(uri: String) {
        val db = writableDatabase
        val now = System.currentTimeMillis()
        db.beginTransaction()
        try {
            db.execSQL(
                "UPDATE $TABLE_TRACKS SET $COLUMN_LAST_PLAYED_AT = ?, $COLUMN_PLAY_COUNT = $COLUMN_PLAY_COUNT + 1 WHERE $COLUMN_URI = ?",
                arrayOf<Any>(now, uri)
            )
            db.execSQL(
                "INSERT INTO $TABLE_LISTENING_HISTORY ($COLUMN_HISTORY_TRACK_ID, $COLUMN_PLAYED_AT) " +
                    "SELECT $COLUMN_ID, ? FROM $TABLE_TRACKS WHERE $COLUMN_URI = ?",
                arrayOf(now, uri)
            )
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    /**
     * Adds time actually spent playing a track to its most recent listening event.
     * Call from Dispatchers.IO. Duration is recorded separately from play counts.
     */
    fun addListeningDuration(uri: String, durationMs: Long) {
        if (durationMs <= 0L) return
        writableDatabase.execSQL(
            """
                UPDATE $TABLE_LISTENING_HISTORY
                SET $COLUMN_LISTENING_DURATION_MS = $COLUMN_LISTENING_DURATION_MS + ?
                WHERE $COLUMN_HISTORY_ID = (
                    SELECT h.$COLUMN_HISTORY_ID
                    FROM $TABLE_LISTENING_HISTORY h
                    INNER JOIN $TABLE_TRACKS t ON t.$COLUMN_ID = h.$COLUMN_HISTORY_TRACK_ID
                    WHERE t.$COLUMN_URI = ?
                    ORDER BY h.$COLUMN_PLAYED_AT DESC, h.$COLUMN_HISTORY_ID DESC
                    LIMIT 1
                )
            """.trimIndent(),
            arrayOf<Any>(durationMs.coerceAtMost(60_000L), uri)
        )
    }

    /** Total music listening time since the supplied timestamp, in milliseconds. */
    fun getTotalListeningDurationSince(since: Long): Long {
        readableDatabase.rawQuery(
            "SELECT COALESCE(SUM($COLUMN_LISTENING_DURATION_MS), 0) FROM $TABLE_LISTENING_HISTORY WHERE $COLUMN_PLAYED_AT >= ?",
            arrayOf(since.toString())
        ).use { cursor ->
            return if (cursor.moveToFirst()) cursor.getLong(0) else 0L
        }
    }

    /** Update descriptive tags supplied by a trusted local media metadata reader. */
    fun updateTrackMetadata(uri: String, artist: String?, album: String?, genre: String?, durationMs: Long?) {
        val values = ContentValues().apply {
            put(COLUMN_ARTIST, artist?.trim()?.takeIf { it.isNotEmpty() })
            put(COLUMN_ALBUM, album?.trim()?.takeIf { it.isNotEmpty() })
            put(COLUMN_GENRE, genre?.trim()?.takeIf { it.isNotEmpty() })
            if (durationMs == null || durationMs <= 0L) putNull(COLUMN_DURATION_MS)
            else put(COLUMN_DURATION_MS, durationMs)
        }
        writableDatabase.update(TABLE_TRACKS, values, "$COLUMN_URI = ?", arrayOf(uri))
    }

    fun getGenreListeningSummaries(since: Long, limit: Int = 30): List<GenreListeningSummary> {
        val result = mutableListOf<GenreListeningSummary>()
        readableDatabase.rawQuery(
            """
                SELECT t.$COLUMN_GENRE, COUNT(h.$COLUMN_HISTORY_ID), MAX(h.$COLUMN_PLAYED_AT)
                FROM $TABLE_LISTENING_HISTORY h
                INNER JOIN $TABLE_TRACKS t ON t.$COLUMN_ID = h.$COLUMN_HISTORY_TRACK_ID
                WHERE h.$COLUMN_PLAYED_AT >= ? AND t.$COLUMN_GENRE IS NOT NULL AND TRIM(t.$COLUMN_GENRE) != ''
                GROUP BY t.$COLUMN_GENRE COLLATE NOCASE
                ORDER BY COUNT(h.$COLUMN_HISTORY_ID) DESC, MAX(h.$COLUMN_PLAYED_AT) DESC
                LIMIT ?
            """.trimIndent(),
            arrayOf(since.toString(), limit.coerceIn(1, 100).toString())
        ).use { cursor ->
            while (cursor.moveToNext()) result += GenreListeningSummary(cursor.getString(0), cursor.getInt(1), cursor.getLong(2))
        }
        return result
    }

    fun getTopArtistsSince(since: Long, limit: Int = 10): List<MetadataListeningSummary> =
        getMetadataRankings(COLUMN_ARTIST, since, limit)

    fun getTopAlbumsSince(since: Long, limit: Int = 10): List<MetadataListeningSummary> =
        getMetadataRankings(COLUMN_ALBUM, since, limit)

    private fun getMetadataRankings(column: String, since: Long, limit: Int): List<MetadataListeningSummary> {
        require(column == COLUMN_ARTIST || column == COLUMN_ALBUM)
        val result = mutableListOf<MetadataListeningSummary>()
        readableDatabase.rawQuery(
            """
                SELECT t.$column, COUNT(h.$COLUMN_HISTORY_ID), MAX(h.$COLUMN_PLAYED_AT)
                FROM $TABLE_LISTENING_HISTORY h
                INNER JOIN $TABLE_TRACKS t ON t.$COLUMN_ID = h.$COLUMN_HISTORY_TRACK_ID
                WHERE h.$COLUMN_PLAYED_AT >= ? AND t.$column IS NOT NULL AND TRIM(t.$column) != ''
                GROUP BY t.$column COLLATE NOCASE
                ORDER BY COUNT(h.$COLUMN_HISTORY_ID) DESC, MAX(h.$COLUMN_PLAYED_AT) DESC
                LIMIT ?
            """.trimIndent(),
            arrayOf(since.toString(), limit.coerceIn(1, 50).toString())
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result += MetadataListeningSummary(cursor.getString(0), cursor.getInt(1), cursor.getLong(2))
            }
        }
        return result
    }

    fun getTopTracksForGenre(genre: String, since: Long, limit: Int = 10): List<ListeningSummary> {
        val cleanGenre = genre.trim()
        if (cleanGenre.isEmpty()) return emptyList()
        val result = mutableListOf<ListeningSummary>()
        readableDatabase.rawQuery(
            """
                SELECT t.$COLUMN_ID, t.$COLUMN_URI, t.$COLUMN_TITLE, COUNT(h.$COLUMN_HISTORY_ID), MAX(h.$COLUMN_PLAYED_AT)
                FROM $TABLE_LISTENING_HISTORY h
                INNER JOIN $TABLE_TRACKS t ON t.$COLUMN_ID = h.$COLUMN_HISTORY_TRACK_ID
                WHERE h.$COLUMN_PLAYED_AT >= ? AND t.$COLUMN_GENRE = ? COLLATE NOCASE
                GROUP BY t.$COLUMN_ID, t.$COLUMN_URI, t.$COLUMN_TITLE
                ORDER BY COUNT(h.$COLUMN_HISTORY_ID) DESC, MAX(h.$COLUMN_PLAYED_AT) DESC
                LIMIT ?
            """.trimIndent(),
            arrayOf(since.toString(), cleanGenre, limit.coerceIn(1, 50).toString())
        ).use { cursor ->
            while (cursor.moveToNext()) result += ListeningSummary(cursor.getLong(0), cursor.getString(1), cursor.getString(2), cursor.getInt(3), cursor.getLong(4))
        }
        return result
    }

    /** Year-bounded listening queries keep archived recaps independent of later years. */
    fun getTotalListeningDurationBetween(start: Long, end: Long): Long =
        readableDatabase.rawQuery(
            "SELECT COALESCE(SUM($COLUMN_LISTENING_DURATION_MS), 0) FROM $TABLE_LISTENING_HISTORY WHERE $COLUMN_PLAYED_AT >= ? AND $COLUMN_PLAYED_AT < ?",
            arrayOf(start.toString(), end.toString())
        ).use { cursor -> if (cursor.moveToFirst()) cursor.getLong(0) else 0L }

    fun getTopTracksBetween(start: Long, end: Long, limit: Int = 10): List<ListeningSummary> {
        val result = mutableListOf<ListeningSummary>()
        readableDatabase.rawQuery(
            """
                SELECT t.$COLUMN_ID, t.$COLUMN_URI, t.$COLUMN_TITLE, COUNT(h.$COLUMN_HISTORY_ID), MAX(h.$COLUMN_PLAYED_AT)
                FROM $TABLE_LISTENING_HISTORY h
                INNER JOIN $TABLE_TRACKS t ON t.$COLUMN_ID = h.$COLUMN_HISTORY_TRACK_ID
                WHERE h.$COLUMN_PLAYED_AT >= ? AND h.$COLUMN_PLAYED_AT < ?
                GROUP BY t.$COLUMN_ID, t.$COLUMN_URI, t.$COLUMN_TITLE
                ORDER BY COUNT(h.$COLUMN_HISTORY_ID) DESC, MAX(h.$COLUMN_PLAYED_AT) DESC
                LIMIT ?
            """.trimIndent(),
            arrayOf(start.toString(), end.toString(), limit.coerceIn(1, 150).toString())
        ).use { cursor ->
            while (cursor.moveToNext()) result += ListeningSummary(
                cursor.getLong(0), cursor.getString(1), cursor.getString(2), cursor.getInt(3), cursor.getLong(4)
            )
        }
        return result
    }

    fun getGenreListeningSummariesBetween(start: Long, end: Long, limit: Int = 100): List<GenreListeningSummary> {
        val result = mutableListOf<GenreListeningSummary>()
        readableDatabase.rawQuery(
            """
                SELECT t.$COLUMN_GENRE, COUNT(h.$COLUMN_HISTORY_ID), MAX(h.$COLUMN_PLAYED_AT)
                FROM $TABLE_LISTENING_HISTORY h
                INNER JOIN $TABLE_TRACKS t ON t.$COLUMN_ID = h.$COLUMN_HISTORY_TRACK_ID
                WHERE h.$COLUMN_PLAYED_AT >= ? AND h.$COLUMN_PLAYED_AT < ?
                    AND t.$COLUMN_GENRE IS NOT NULL AND TRIM(t.$COLUMN_GENRE) != ''
                GROUP BY t.$COLUMN_GENRE COLLATE NOCASE
                ORDER BY COUNT(h.$COLUMN_HISTORY_ID) DESC, MAX(h.$COLUMN_PLAYED_AT) DESC
                LIMIT ?
            """.trimIndent(),
            arrayOf(start.toString(), end.toString(), limit.coerceIn(1, 100).toString())
        ).use { cursor ->
            while (cursor.moveToNext()) result += GenreListeningSummary(cursor.getString(0), cursor.getInt(1), cursor.getLong(2))
        }
        return result
    }

    fun getTopTracksForGenreBetween(genre: String, start: Long, end: Long, limit: Int = 10): List<ListeningSummary> {
        val cleanGenre = genre.trim()
        if (cleanGenre.isEmpty()) return emptyList()
        val result = mutableListOf<ListeningSummary>()
        readableDatabase.rawQuery(
            """
                SELECT t.$COLUMN_ID, t.$COLUMN_URI, t.$COLUMN_TITLE, COUNT(h.$COLUMN_HISTORY_ID), MAX(h.$COLUMN_PLAYED_AT)
                FROM $TABLE_LISTENING_HISTORY h
                INNER JOIN $TABLE_TRACKS t ON t.$COLUMN_ID = h.$COLUMN_HISTORY_TRACK_ID
                WHERE h.$COLUMN_PLAYED_AT >= ? AND h.$COLUMN_PLAYED_AT < ? AND t.$COLUMN_GENRE = ? COLLATE NOCASE
                GROUP BY t.$COLUMN_ID, t.$COLUMN_URI, t.$COLUMN_TITLE
                ORDER BY COUNT(h.$COLUMN_HISTORY_ID) DESC, MAX(h.$COLUMN_PLAYED_AT) DESC
                LIMIT ?
            """.trimIndent(),
            arrayOf(start.toString(), end.toString(), cleanGenre, limit.coerceIn(1, 50).toString())
        ).use { cursor ->
            while (cursor.moveToNext()) result += ListeningSummary(
                cursor.getLong(0), cursor.getString(1), cursor.getString(2), cursor.getInt(3), cursor.getLong(4)
            )
        }
        return result
    }

    fun getTopArtistsBetween(start: Long, end: Long, limit: Int = 10): List<MetadataListeningSummary> =
        getMetadataRankingsBetween(COLUMN_ARTIST, start, end, limit)

    fun getTopAlbumsBetween(start: Long, end: Long, limit: Int = 10): List<MetadataListeningSummary> =
        getMetadataRankingsBetween(COLUMN_ALBUM, start, end, limit)

    private fun getMetadataRankingsBetween(column: String, start: Long, end: Long, limit: Int): List<MetadataListeningSummary> {
        require(column == COLUMN_ARTIST || column == COLUMN_ALBUM)
        val result = mutableListOf<MetadataListeningSummary>()
        readableDatabase.rawQuery(
            """
                SELECT t.$column, COUNT(h.$COLUMN_HISTORY_ID), MAX(h.$COLUMN_PLAYED_AT)
                FROM $TABLE_LISTENING_HISTORY h
                INNER JOIN $TABLE_TRACKS t ON t.$COLUMN_ID = h.$COLUMN_HISTORY_TRACK_ID
                WHERE h.$COLUMN_PLAYED_AT >= ? AND h.$COLUMN_PLAYED_AT < ?
                    AND t.$column IS NOT NULL AND TRIM(t.$column) != ''
                GROUP BY t.$column COLLATE NOCASE
                ORDER BY COUNT(h.$COLUMN_HISTORY_ID) DESC, MAX(h.$COLUMN_PLAYED_AT) DESC
                LIMIT ?
            """.trimIndent(),
            arrayOf(start.toString(), end.toString(), limit.coerceIn(1, 50).toString())
        ).use { cursor ->
            while (cursor.moveToNext()) result += MetadataListeningSummary(cursor.getString(0), cursor.getInt(1), cursor.getLong(2))
        }
        return result
    }

    /** Month (1-12) with the most music play events in the supplied calendar-year range. */
    fun getMostActiveMonthSince(since: Long, until: Long): Int? {
        readableDatabase.rawQuery(
            """
                SELECT CAST(strftime('%m', played_at / 1000, 'unixepoch', 'localtime') AS INTEGER) AS month
                FROM $TABLE_LISTENING_HISTORY
                WHERE played_at >= ? AND played_at < ?
                GROUP BY month
                ORDER BY COUNT(*) DESC, month ASC
                LIMIT 1
            """.trimIndent(),
            arrayOf(since.toString(), until.toString())
        ).use { cursor ->
            return if (cursor.moveToFirst()) cursor.getInt(0).takeIf { it in 1..12 } else null
        }
    }

    fun getTopTracksSince(since: Long, limit: Int = 5): List<ListeningSummary> {
        return queryTopTracksSince(readableDatabase, since, limit)
    }

    fun getListeningSummaries(
        weekSince: Long,
        monthSince: Long,
        yearSince: Long
    ): Triple<List<ListeningSummary>, List<ListeningSummary>, List<ListeningSummary>> {
        val db = readableDatabase
        db.beginTransactionNonExclusive()
        try {
            val result = Triple(
                queryTopTracksSince(db, weekSince, 50),
                queryTopTracksSince(db, monthSince, 100),
                queryTopTracksSince(db, yearSince, 150)
            )
            db.setTransactionSuccessful()
            return result
        } finally {
            db.endTransaction()
        }
    }

    private fun queryTopTracksSince(
        db: SQLiteDatabase,
        since: Long,
        limit: Int
    ): List<ListeningSummary> {
        val result = mutableListOf<ListeningSummary>()
        db.rawQuery(
            """
                SELECT t.$COLUMN_ID, t.$COLUMN_URI, t.$COLUMN_TITLE, COUNT(h.$COLUMN_HISTORY_ID), MAX(h.$COLUMN_PLAYED_AT)
                FROM $TABLE_LISTENING_HISTORY h
                INNER JOIN $TABLE_TRACKS t ON t.$COLUMN_ID = h.$COLUMN_HISTORY_TRACK_ID
                WHERE h.$COLUMN_PLAYED_AT >= ?
                GROUP BY t.$COLUMN_ID, t.$COLUMN_TITLE
                ORDER BY COUNT(h.$COLUMN_HISTORY_ID) DESC, MAX(h.$COLUMN_PLAYED_AT) DESC
                LIMIT ?
            """.trimIndent(),
            arrayOf(since.toString(), limit.coerceIn(1, 150).toString())
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result += ListeningSummary(cursor.getLong(0), cursor.getString(1), cursor.getString(2), cursor.getInt(3), cursor.getLong(4))
            }
        }
        return result
    }
    fun createPlaylist(name: String): Long {
        val values = ContentValues().apply {
            put(COLUMN_PLAYLIST_NAME, name.trim())
            put(COLUMN_PLAYLIST_CREATED_AT, System.currentTimeMillis())
        }
        return writableDatabase.insert(TABLE_PLAYLISTS, null, values)
    }

    fun renamePlaylist(playlistId: Long, name: String): Boolean {
        val values = ContentValues().apply { put(COLUMN_PLAYLIST_NAME, name.trim()) }
        return writableDatabase.update(
            TABLE_PLAYLISTS, values, "$COLUMN_ID = ?", arrayOf(playlistId.toString())
        ) > 0
    }

    fun deletePlaylist(playlistId: Long) {
        writableDatabase.delete(TABLE_PLAYLISTS, "$COLUMN_ID = ?", arrayOf(playlistId.toString()))
    }

    fun updatePlaylistCover(playlistId: Long, coverUri: String?) {
        val values = ContentValues().apply { put(COLUMN_COVER_URI, coverUri) }
        writableDatabase.update(TABLE_PLAYLISTS, values, "$COLUMN_ID = ?", arrayOf(playlistId.toString()))
    }

    fun addTrackToPlaylist(playlistId: Long, trackId: Long): Boolean {
        val db = writableDatabase
        db.beginTransaction()
        try {
            // Use a monotonically increasing playlist-local position. Millisecond
            // timestamps can collide when several tracks are added quickly.
            val nextPosition = db.rawQuery(
                "SELECT COALESCE(MAX($COLUMN_POSITION), -1) + 1 FROM $TABLE_PLAYLIST_TRACKS WHERE $COLUMN_PLAYLIST_ID = ?",
                arrayOf(playlistId.toString())
            ).use { cursor ->
                if (cursor.moveToFirst()) cursor.getLong(0) else 0L
            }
            val values = ContentValues().apply {
                put(COLUMN_PLAYLIST_ID, playlistId)
                put(COLUMN_TRACK_ID, trackId)
                put(COLUMN_POSITION, nextPosition)
            }
            val inserted = db.insertWithOnConflict(
                TABLE_PLAYLIST_TRACKS, null, values, SQLiteDatabase.CONFLICT_IGNORE
            )
            db.delete(
                TABLE_REJECTED_SUGGESTIONS,
                "$COLUMN_PLAYLIST_ID = ? AND $COLUMN_TRACK_ID = ?",
                arrayOf(playlistId.toString(), trackId.toString())
            )
            db.setTransactionSuccessful()
            return inserted != -1L
        } finally {
            db.endTransaction()
        }
    }

    fun rejectPlaylistSuggestion(playlistId: Long, trackId: Long) {
        val values = ContentValues().apply {
            put(COLUMN_PLAYLIST_ID, playlistId)
            put(COLUMN_TRACK_ID, trackId)
        }
        writableDatabase.insertWithOnConflict(
            TABLE_REJECTED_SUGGESTIONS, null, values, SQLiteDatabase.CONFLICT_IGNORE
        )
    }

    fun removeTrackFromPlaylist(playlistId: Long, trackId: Long) {
        writableDatabase.delete(
            TABLE_PLAYLIST_TRACKS,
            "$COLUMN_PLAYLIST_ID = ? AND $COLUMN_TRACK_ID = ?",
            arrayOf(playlistId.toString(), trackId.toString())
        )
    }

    fun getPlaylists(): List<PlaylistSummary> {
        val result = linkedMapOf<Long, MutablePlaylist>()
        val db = readableDatabase
        db.beginTransactionNonExclusive()
        try {
            // Load playlist metadata separately so joining tracks and rejected suggestions
            // cannot multiply rows when a playlist contains many of both.
            db.rawQuery(
                "SELECT $COLUMN_ID, $COLUMN_PLAYLIST_NAME, $COLUMN_COVER_URI " +
                    "FROM $TABLE_PLAYLISTS ORDER BY $COLUMN_PLAYLIST_CREATED_AT DESC, $COLUMN_ID DESC",
                null
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(0)
                    result[id] = MutablePlaylist(
                        id, cursor.getString(1), cursor.getString(2), linkedSetOf(), linkedSetOf()
                    )
                }
            }

            db.rawQuery(
                "SELECT $COLUMN_PLAYLIST_ID, $COLUMN_TRACK_ID FROM $TABLE_PLAYLIST_TRACKS " +
                    "ORDER BY $COLUMN_PLAYLIST_ID, $COLUMN_POSITION ASC",
                null
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    result[cursor.getLong(0)]?.trackIds?.add(cursor.getLong(1))
                }
            }

            db.rawQuery(
                "SELECT $COLUMN_PLAYLIST_ID, $COLUMN_TRACK_ID FROM $TABLE_REJECTED_SUGGESTIONS",
                null
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    result[cursor.getLong(0)]?.rejectedSuggestionIds?.add(cursor.getLong(1))
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }

        return result.values.map {
            PlaylistSummary(it.id, it.name, it.trackIds.toSet(), it.coverUri, it.rejectedSuggestionIds.toSet())
        }
    }

    fun getTracksForPlaylist(playlistId: Long): List<LibraryTrack> {
        val tracks = mutableListOf<LibraryTrack>()
        readableDatabase.rawQuery(
            """
                SELECT t.$COLUMN_ID, t.$COLUMN_URI, t.$COLUMN_TITLE, t.$COLUMN_MIME,
                       t.$COLUMN_ADDED_AT, t.$COLUMN_LAST_PLAYED_AT, t.$COLUMN_PLAY_COUNT
                FROM $TABLE_TRACKS t
                INNER JOIN $TABLE_PLAYLIST_TRACKS pt ON pt.$COLUMN_TRACK_ID = t.$COLUMN_ID
                WHERE pt.$COLUMN_PLAYLIST_ID = ?
                ORDER BY pt.$COLUMN_POSITION ASC, t.$COLUMN_TITLE COLLATE NOCASE ASC
            """.trimIndent(),
            arrayOf(playlistId.toString())
        ).use { cursor ->
            while (cursor.moveToNext()) tracks += LibraryTrack(
                cursor.getLong(0), cursor.getString(1), cursor.getString(2), cursor.getString(3),
                cursor.getLong(4), if (cursor.isNull(5)) null else cursor.getLong(5), cursor.getInt(6)
            )
        }
        return tracks
    }

    fun searchTracksByTitle(query: String): List<LibraryTrack> {
        val pattern = MediaLibrarySearch.likePattern(query) ?: return emptyList()
        val tracks = mutableListOf<LibraryTrack>()
        readableDatabase.query(
            TABLE_TRACKS,
            arrayOf(COLUMN_ID, COLUMN_URI, COLUMN_TITLE, COLUMN_MIME, COLUMN_ADDED_AT, COLUMN_LAST_PLAYED_AT, COLUMN_PLAY_COUNT),
            "$COLUMN_TITLE LIKE ? ESCAPE '\\' COLLATE NOCASE",
            arrayOf(pattern),
            null,
            null,
            "$COLUMN_TITLE COLLATE NOCASE ASC"
        ).use { cursor ->
            while (cursor.moveToNext()) tracks += LibraryTrack(
                cursor.getLong(0), cursor.getString(1), cursor.getString(2), cursor.getString(3),
                cursor.getLong(4), if (cursor.isNull(5)) null else cursor.getLong(5), cursor.getInt(6)
            )
        }
        return tracks
    }

    /** Save one profile-local resume point. No audio file or URI is stored in this table. */
    /**
     * Applies a merged set of playback positions atomically to this profile's database.
     * Call only after the profile's cloud opt-in and merge result have been validated.
     */
    fun savePlaybackPositions(positions: List<StoredPlaybackPosition>) {
        if (positions.isEmpty()) return
        val database = writableDatabase
        database.beginTransaction()
        try {
            positions.forEach(::savePlaybackPosition)
            database.setTransactionSuccessful()
        } finally {
            database.endTransaction()
        }
    }

    fun savePlaybackPosition(position: StoredPlaybackPosition) {
        val safePosition = position.positionMs.coerceAtLeast(0L)
            .let { value -> position.durationMs?.takeIf { it > 0L }?.let(value::coerceAtMost) ?: value }
        val safeSyncable = position.syncable &&
            position.mediaKey.startsWith("meta:") &&
            !position.artist.isNullOrBlank()
        val values = ContentValues().apply {
            put("media_key", position.mediaKey)
            put("title", position.title.take(200))
            put("artist", position.artist?.take(200))
            put("album", position.album?.take(200))
            if (position.durationMs == null || position.durationMs <= 0L) putNull("duration_ms")
            else put("duration_ms", position.durationMs)
            put("position_ms", safePosition)
            put("updated_at", position.updatedAt.coerceAtLeast(1L))
            put("device_id", position.deviceId.take(80))
            put("syncable", if (safeSyncable) 1 else 0)
        }
        writableDatabase.insertWithOnConflict(
            TABLE_PLAYBACK_POSITIONS, null, values, SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    fun getPlaybackPosition(mediaKey: String): StoredPlaybackPosition? =
        readableDatabase.query(
            TABLE_PLAYBACK_POSITIONS,
            arrayOf("media_key", "title", "artist", "album", "duration_ms", "position_ms", "updated_at", "device_id", "syncable"),
            "media_key = ?", arrayOf(mediaKey), null, null, null, "1"
        ).use { cursor ->
            if (!cursor.moveToFirst()) null else StoredPlaybackPosition(
                mediaKey = cursor.getString(0),
                title = cursor.getString(1),
                artist = if (cursor.isNull(2)) null else cursor.getString(2),
                album = if (cursor.isNull(3)) null else cursor.getString(3),
                durationMs = if (cursor.isNull(4)) null else cursor.getLong(4),
                positionMs = cursor.getLong(5),
                updatedAt = cursor.getLong(6),
                deviceId = cursor.getString(7),
                syncable = cursor.getInt(8) != 0
            )
        }

    /** Only metadata-fingerprinted entries are eligible for a future cross-device sync. */
    fun getSyncablePlaybackPositions(limit: Int = 5_000): List<StoredPlaybackPosition> {
        val result = mutableListOf<StoredPlaybackPosition>()
        readableDatabase.query(
            TABLE_PLAYBACK_POSITIONS,
            arrayOf("media_key", "title", "artist", "album", "duration_ms", "position_ms", "updated_at", "device_id", "syncable"),
            "syncable = 1 AND media_key LIKE 'meta:%'",
            null, null, null, "updated_at DESC", limit.coerceIn(1, 5_000).toString()
        ).use { cursor ->
            while (cursor.moveToNext()) result += StoredPlaybackPosition(
                mediaKey = cursor.getString(0),
                title = cursor.getString(1),
                artist = if (cursor.isNull(2)) null else cursor.getString(2),
                album = if (cursor.isNull(3)) null else cursor.getString(3),
                durationMs = if (cursor.isNull(4)) null else cursor.getLong(4),
                positionMs = cursor.getLong(5),
                updatedAt = cursor.getLong(6),
                deviceId = cursor.getString(7),
                syncable = cursor.getInt(8) != 0
            )
        }
        return result
    }

    fun getTrackPlaybackMetadata(uri: String): TrackPlaybackMetadata? =
        readableDatabase.query(
            TABLE_TRACKS,
            arrayOf(COLUMN_TITLE, COLUMN_ARTIST, COLUMN_ALBUM, COLUMN_DURATION_MS),
            "$COLUMN_URI = ?", arrayOf(uri), null, null, null, "1"
        ).use { cursor ->
            if (!cursor.moveToFirst()) null else TrackPlaybackMetadata(
                title = cursor.getString(0),
                artist = if (cursor.isNull(1)) null else cursor.getString(1),
                album = if (cursor.isNull(2)) null else cursor.getString(2),
                durationMs = if (cursor.isNull(3)) null else cursor.getLong(3)
            )
        }

    fun getTracks(): List<LibraryTrack> {
        val tracks = mutableListOf<LibraryTrack>()
        readableDatabase.query(
            TABLE_TRACKS,
            arrayOf(COLUMN_ID, COLUMN_URI, COLUMN_TITLE, COLUMN_MIME, COLUMN_ADDED_AT, COLUMN_LAST_PLAYED_AT, COLUMN_PLAY_COUNT),
            null, null, null, null, "$COLUMN_TITLE COLLATE NOCASE ASC"
        ).use { cursor ->
            while (cursor.moveToNext()) tracks += LibraryTrack(
                cursor.getLong(0), cursor.getString(1), cursor.getString(2), cursor.getString(3),
                cursor.getLong(4), if (cursor.isNull(5)) null else cursor.getLong(5), cursor.getInt(6)
            )
        }
        return tracks
    }

    private fun findTrackId(uri: String): Long {
        readableDatabase.query(TABLE_TRACKS, arrayOf(COLUMN_ID), "$COLUMN_URI = ?", arrayOf(uri), null, null, null).use { cursor ->
            return if (cursor.moveToFirst()) cursor.getLong(0) else -1L
        }
    }

    private data class MutablePlaylist(
        val id: Long, val name: String, val coverUri: String?,
        val trackIds: MutableSet<Long>, val rejectedSuggestionIds: MutableSet<Long>
    )

    companion object {
        private const val DATABASE_NAME = "entenmusic-library.db"
        private const val DATABASE_VERSION = 13
        private const val TABLE_TRACKS = "library_tracks"
        private const val TABLE_PLAYLISTS = "playlists"
        private const val TABLE_PLAYLIST_TRACKS = "playlist_tracks"
        private const val TABLE_LISTENING_HISTORY = "listening_history"
        private const val TABLE_REJECTED_SUGGESTIONS = "playlist_rejected_suggestions"
        private const val TABLE_ANNUAL_RECAPS = "annual_recaps"
        private const val TABLE_PLAYBACK_POSITIONS = "playback_positions"
        private const val COLUMN_HISTORY_ID = "history_id"
        private const val COLUMN_HISTORY_TRACK_ID = "track_id"
        private const val COLUMN_PLAYED_AT = "played_at"
        private const val COLUMN_LISTENING_DURATION_MS = "listening_duration_ms"
        private const val COLUMN_ID = "id"
        private const val COLUMN_URI = "uri"
        private const val COLUMN_TITLE = "title"
        private const val COLUMN_MIME = "mime_type"
        private const val COLUMN_ADDED_AT = "added_at"
        private const val COLUMN_LAST_PLAYED_AT = "last_played_at"
        private const val COLUMN_PLAY_COUNT = "play_count"
        private const val COLUMN_ARTIST = "artist"
        private const val COLUMN_ALBUM = "album"
        private const val COLUMN_GENRE = "genre"
        private const val COLUMN_DURATION_MS = "duration_ms"
        private const val COLUMN_PLAYLIST_ID = "playlist_id"
        private const val COLUMN_TRACK_ID = "track_id"
        private const val COLUMN_PLAYLIST_NAME = "name"
        private const val COLUMN_PLAYLIST_CREATED_AT = "created_at"
        private const val COLUMN_COVER_URI = "cover_uri"
        private const val COLUMN_POSITION = "position"
    }
}


/** Keeps live statistics useful while avoiding a full ranking query on every duration write. */
object ListeningTrackingPolicy {
    const val STATS_REFRESH_INTERVAL_MS = 30_000L
}
