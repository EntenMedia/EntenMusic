package de.entenmedia.entenmusic.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.net.URI
import java.util.Locale

data class RadioStation(
    val id: Long,
    val name: String,
    val streamUrl: String,
    val genre: String?,
    val isFavorite: Boolean
)

data class RadioStationRanking(
    val stationId: Long,
    val name: String,
    val streamUrl: String,
    val listeningTimeMs: Long,
    val sessionCount: Int
)

data class RadioRecentStation(
    val station: RadioStation,
    val lastHeardAt: Long
)

data class RadioSongRanking(
    val title: String,
    val artist: String?,
    val airplayCount: Int,
    val lastHeardAt: Long
)

data class RadioStationList(val id: Long, val name: String, val stationIds: Set<Long>)

object RadioStationListNamePolicy {
    fun normalize(name: String): String {
        val clean = name.trim().take(60)
        require(clean.isNotEmpty()) { "Der Listenname darf nicht leer sein." }
        return clean
    }
}

data class RadioPlaylistSource(
    val id: Long,
    val name: String,
    val url: String,
    val lastUpdatedAt: Long?
)

data class ImportedRadioStation(
    val name: String,
    val streamUrl: String,
    val genre: String?
)

/** Stable media-id namespace used to keep radio streams out of music history. */
object RadioMediaId {
    private const val PREFIX = "radio:"

    fun forStation(stationId: Long): String = "$PREFIX$stationId"

    fun isRadio(mediaId: String): Boolean = mediaId.startsWith(PREFIX)
}

data class RadioStationInput(val name: String, val streamUrl: String, val genre: String?)

data class RadioStationImportReport(
    val added: Int,
    val updated: Int,
    val skipped: Int
) {
    val processed: Int get() = added + updated
}

object RadioStationImportSummary {
    fun format(report: RadioStationImportReport): String =
        "${report.added} neu, ${report.updated} aktualisiert, ${report.skipped} übersprungen"
}

/** Normalizes and validates editable station details before they reach the database. */
object RadioStationInputValidator {
    fun normalize(name: String, streamUrl: String, genre: String?): RadioStationInput {
        val cleanName = name.trim().take(100)
        val cleanUrl = streamUrl.trim()
        require(cleanName.isNotEmpty()) { "Sendername darf nicht leer sein." }
        require(RadioStreamUrl.isSupported(cleanUrl)) {
            "Es werden nur gültige HTTP- oder HTTPS-Streamadressen unterstützt."
        }
        return RadioStationInput(
            name = cleanName,
            streamUrl = cleanUrl,
            genre = genre?.trim()?.take(60)?.takeIf(String::isNotEmpty)
        )
    }
}

/** Validation shared by station entry and import flows. Only network stream URLs are accepted. */
object RadioStreamUrl {
    fun isSupported(value: String): Boolean {
        val candidate = value.trim()
        if (candidate.isEmpty() || candidate.any(Char::isWhitespace)) return false
        return runCatching {
            val uri = URI(candidate)
            val scheme = uri.scheme?.lowercase(Locale.ROOT)
            scheme in setOf("http", "https") &&
                !uri.host.isNullOrBlank() &&
                uri.userInfo == null &&
                (uri.port == -1 || uri.port in 1..65535)
        }.getOrDefault(false)
    }
}

/**
 * Per-profile radio catalogue and radio-only statistics.
 *
 * Radio airplay is deliberately stored separately from TrackDatabase listening history:
 * it must never affect personal music charts or generated music playlists.
 * Call database methods from Dispatchers.IO.
 */
class RadioDatabase(context: Context, profileId: String) : SQLiteOpenHelper(
    context.applicationContext,
    "entenmusic-radio-$profileId.db",
    null,
    DATABASE_VERSION
) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE radio_stations (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL,
                stream_url TEXT NOT NULL UNIQUE,
                genre TEXT,
                is_favorite INTEGER NOT NULL DEFAULT 0,
                is_hidden INTEGER NOT NULL DEFAULT 0,
                added_at INTEGER NOT NULL
            )
        """.trimIndent())
        db.execSQL("CREATE INDEX index_radio_stations_name ON radio_stations(name COLLATE NOCASE)")
        createVisibleStationSortIndex(db)
        db.execSQL("""
            CREATE TABLE radio_listening_sessions (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                station_id INTEGER NOT NULL,
                started_at INTEGER NOT NULL,
                ended_at INTEGER,
                duration_ms INTEGER NOT NULL DEFAULT 0,
                FOREIGN KEY (station_id) REFERENCES radio_stations(id) ON DELETE CASCADE
            )
        """.trimIndent())
        db.execSQL("CREATE INDEX index_radio_sessions_started ON radio_listening_sessions(started_at, station_id)")
        db.execSQL("""
            CREATE TABLE radio_airplay (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                station_id INTEGER NOT NULL,
                title TEXT NOT NULL,
                artist TEXT,
                observed_at INTEGER NOT NULL,
                FOREIGN KEY (station_id) REFERENCES radio_stations(id) ON DELETE CASCADE
            )
        """.trimIndent())
        db.execSQL("CREATE INDEX index_radio_airplay_observed ON radio_airplay(observed_at, title, artist)")
        createPlaylistSourceTable(db)
        createStationListsTables(db)
        createSessionStationIndex(db)
    }

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE radio_stations ADD COLUMN is_hidden INTEGER NOT NULL DEFAULT 0")
        }
        if (oldVersion < 3) createPlaylistSourceTable(db)
        if (oldVersion < 4) createStationListsTables(db)
        if (oldVersion < 5) createSessionStationIndex(db)
        if (oldVersion < 6) createVisibleStationSortIndex(db)
    }

    /** Supports the default visible-station filter and sort without an in-memory sort. */
    private fun createVisibleStationSortIndex(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS index_radio_stations_visible_sort " +
                "ON radio_stations(is_hidden, is_favorite DESC, name COLLATE NOCASE)"
        )
    }

    /** Supports station-scoped time-window queries used by listening statistics. */
    private fun createSessionStationIndex(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS index_radio_sessions_station_started " +
                "ON radio_listening_sessions(station_id, started_at)"
        )
    }

    fun addOrUpdateStation(name: String, streamUrl: String, genre: String? = null): Long {
        val cleanName = name.trim().take(100)
        val cleanUrl = streamUrl.trim()
        require(cleanName.isNotEmpty()) { "Sendername darf nicht leer sein." }
        require(RadioStreamUrl.isSupported(cleanUrl)) { "Es werden nur gültige HTTP- oder HTTPS-Streamadressen unterstützt." }
        val values = ContentValues().apply {
            put("name", cleanName)
            put("stream_url", cleanUrl)
            put("genre", genre?.trim()?.take(60)?.takeIf(String::isNotEmpty))
            put("added_at", System.currentTimeMillis())
            put("is_hidden", 0)
        }
        val inserted = writableDatabase.insertWithOnConflict(
            "radio_stations", null, values, SQLiteDatabase.CONFLICT_IGNORE
        )
        if (inserted != -1L) return inserted
        writableDatabase.update("radio_stations", values, "stream_url = ?", arrayOf(cleanUrl))
        return findStationId(cleanUrl)
    }

    fun getStations(): List<RadioStation> {
        val result = mutableListOf<RadioStation>()
        readableDatabase.query(
            "radio_stations",
            arrayOf("id", "name", "stream_url", "genre", "is_favorite"),
            "is_hidden = 0", null, null, null,
            "is_favorite DESC, name COLLATE NOCASE ASC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result += RadioStation(
                    cursor.getLong(0), cursor.getString(1), cursor.getString(2),
                    cursor.getString(3), cursor.getInt(4) != 0
                )
            }
        }
        return result
    }


    fun createStationBackup(): RadioStationBackup {
        val stations = getStations()
        val byId = stations.associateBy { it.id }
        val lists = getStationLists().map { list ->
            RadioStationBackupList(
                name = list.name,
                stationUrls = list.stationIds.mapNotNull { byId[it]?.streamUrl }.toSet()
            )
        }
        return RadioStationBackup(
            stations = stations.map {
                RadioStationBackupStation(it.name, it.streamUrl, it.genre, it.isFavorite)
            },
            lists = lists
        )
    }

    fun createStationListBackup(listId: Long): RadioStationBackup {
        val list = getStationLists().firstOrNull { it.id == listId }
            ?: error("Die Senderliste wurde nicht gefunden.")
        return RadioStationBackupSelection.singleList(createStationBackup(), list.name)
    }

    fun previewStationBackup(backup: RadioStationBackup): RadioStationBackupRestorePlan {
        val existingStationIdsByUrl = linkedMapOf<String, Long>()
        val existingFavoritesByUrl = linkedMapOf<String, Boolean>()
        readableDatabase.query(
            "radio_stations", arrayOf("id", "stream_url", "is_favorite"), null, null, null, null, null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val url = cursor.getString(1)
                existingStationIdsByUrl[url] = cursor.getLong(0)
                existingFavoritesByUrl[url] = cursor.getInt(2) != 0
            }
        }
        val existingLists = getStationLists()
        val defaultPreview = RadioStationBackupPreviewPlanner.create(
            backup, existingStationIdsByUrl, existingLists,
            existingFavoritesByUrl = existingFavoritesByUrl
        )
        val targetOptions = if (backup.lists.size == 1) {
            (listOf(backup.lists.single().name) + existingLists.map { it.name })
                .distinctBy { it.lowercase(Locale.ROOT) }
                .map { name ->
                    RadioStationBackupTargetOption(
                        name,
                        RadioStationBackupPreviewPlanner.create(
                            backup, existingStationIdsByUrl, existingLists, name,
                            existingFavoritesByUrl
                        )
                    )
                }
        } else emptyList()
        return RadioStationBackupRestorePlan(backup, defaultPreview, targetOptions)
    }

    fun importStationBackup(backup: RadioStationBackup, targetListName: String? = null): RadioStationBackupImportReport {
        val importBackup = if (targetListName != null && backup.lists.size == 1) {
            RadioStationBackupRetargeting.singleList(backup, targetListName)
        } else backup
        val db = writableDatabase
        var added = 0
        var updated = 0
        var skipped = 0
        var listsAdded = 0
        var membershipsAdded = 0
        val stationIdsByUrl = linkedMapOf<String, Long>()
        db.beginTransaction()
        try {
            importBackup.stations.forEach { station ->
                val name = station.name.trim().take(100)
                val url = station.streamUrl.trim()
                if (name.isEmpty() || !RadioStreamUrl.isSupported(url)) {
                    skipped++
                    return@forEach
                }
                val existingId = db.query(
                    "radio_stations", arrayOf("id"), "stream_url = ?",
                    arrayOf(url), null, null, null
                ).use { cursor -> if (cursor.moveToFirst()) cursor.getLong(0) else null }
                val values = ContentValues().apply {
                    put("name", name)
                    put("stream_url", url)
                    put("genre", station.genre?.trim()?.take(60)?.takeIf(String::isNotEmpty))
                    put("is_favorite", if (station.isFavorite) 1 else 0)
                    put("is_hidden", 0)
                    if (existingId == null) put("added_at", System.currentTimeMillis())
                }
                val id = if (existingId == null) {
                    val insertedId = db.insertOrThrow("radio_stations", null, values)
                    added++
                    insertedId
                } else {
                    db.update("radio_stations", values, "id = ?", arrayOf(existingId.toString()))
                    updated++
                    existingId
                }
                stationIdsByUrl[url] = id
            }
            importBackup.lists.forEach { list ->
                val name = RadioStationListNamePolicy.normalize(list.name)
                val existingListId = db.query(
                    "radio_station_lists", arrayOf("id"), "name = ? COLLATE NOCASE",
                    arrayOf(name), null, null, null
                ).use { cursor -> if (cursor.moveToFirst()) cursor.getLong(0) else null }
                val listId = existingListId ?: db.insertOrThrow(
                    "radio_station_lists", null,
                    ContentValues().apply { put("name", name) }
                ).also { listsAdded++ }
                list.stationUrls.forEach memberLoop@ { url ->
                    val stationId = stationIdsByUrl[url] ?: return@memberLoop
                    val inserted = db.insertWithOnConflict(
                        "radio_station_list_members", null,
                        ContentValues().apply {
                            put("list_id", listId)
                            put("station_id", stationId)
                        },
                        SQLiteDatabase.CONFLICT_IGNORE
                    )
                    if (inserted != -1L) membershipsAdded++
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return RadioStationBackupImportReport(
            stationsAdded = added,
            stationsUpdated = updated,
            stationsSkipped = skipped,
            listsAdded = listsAdded,
            membershipsAdded = membershipsAdded
        )
    }

    fun getStationLists(): List<RadioStationList> {
        // Fetch list metadata and memberships in one cursor. The former nested
        // query performed one additional SQLite round-trip for every list.
        data class MutableList(val name: String, val stationIds: MutableSet<Long>)
        val grouped = linkedMapOf<Long, MutableList>()
        readableDatabase.rawQuery(
            """
                SELECT l.id, l.name, m.station_id
                FROM radio_station_lists l
                LEFT JOIN radio_station_list_members m ON m.list_id = l.id
                ORDER BY l.name COLLATE NOCASE, m.station_id
            """.trimIndent(),
            null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val id = cursor.getLong(0)
                val list = grouped.getOrPut(id) {
                    MutableList(cursor.getString(1), linkedSetOf())
                }
                if (!cursor.isNull(2)) list.stationIds += cursor.getLong(2)
            }
        }
        return grouped.map { (id, list) ->
            RadioStationList(id, list.name, list.stationIds)
        }
    }

    fun createStationList(name: String): Long {
        val values = ContentValues().apply { put("name", RadioStationListNamePolicy.normalize(name)) }
        return writableDatabase.insertOrThrow("radio_station_lists", null, values)
    }

    fun renameStationList(listId: Long, name: String) {
        val values = ContentValues().apply { put("name", RadioStationListNamePolicy.normalize(name)) }
        val count = writableDatabase.update("radio_station_lists", values, "id = ?", arrayOf(listId.toString()))
        check(count == 1) { "Die Senderliste wurde nicht gefunden." }
    }

    fun deleteStationList(listId: Long) {
        writableDatabase.delete("radio_station_lists", "id = ?", arrayOf(listId.toString()))
    }

    fun setStationInList(listId: Long, stationId: Long, included: Boolean) {
        if (included) {
            val values = ContentValues().apply { put("list_id", listId); put("station_id", stationId) }
            writableDatabase.insertWithOnConflict("radio_station_list_members", null, values, SQLiteDatabase.CONFLICT_IGNORE)
        } else {
            writableDatabase.delete("radio_station_list_members", "list_id = ? AND station_id = ?", arrayOf(listId.toString(), stationId.toString()))
        }
    }

    fun getPlaylistSources(): List<RadioPlaylistSource> {
        val result = mutableListOf<RadioPlaylistSource>()
        readableDatabase.query(
            "radio_playlist_sources", arrayOf("id", "name", "url", "last_updated_at"),
            null, null, null, null, "name COLLATE NOCASE"
        ).use { cursor ->
            while (cursor.moveToNext()) result += RadioPlaylistSource(
                cursor.getLong(0), cursor.getString(1), cursor.getString(2),
                if (cursor.isNull(3)) null else cursor.getLong(3)
            )
        }
        return result
    }

    fun savePlaylistSource(name: String, url: String, updatedAt: Long = System.currentTimeMillis()): Long {
        val cleanName = name.trim().take(100).ifBlank { "Radio-Playlist" }
        val cleanUrl = url.trim()
        require(RadioStreamUrl.isSupported(cleanUrl)) { "Ungültige M3U-Playlist-Adresse." }
        val values = ContentValues().apply {
            put("name", cleanName)
            put("url", cleanUrl)
            put("last_updated_at", updatedAt)
        }
        val inserted = writableDatabase.insertWithOnConflict(
            "radio_playlist_sources", null, values, SQLiteDatabase.CONFLICT_IGNORE
        )
        if (inserted != -1L) return inserted
        writableDatabase.update("radio_playlist_sources", values, "url = ?", arrayOf(cleanUrl))
        return readableDatabase.query(
            "radio_playlist_sources", arrayOf("id"), "url = ?", arrayOf(cleanUrl),
            null, null, null
        ).use { cursor -> if (cursor.moveToFirst()) cursor.getLong(0) else -1L }
    }

    fun renamePlaylistSource(sourceId: Long, name: String) {
        val cleanName = name.trim().take(100)
        require(cleanName.isNotEmpty()) { "Der Listenname darf nicht leer sein." }
        val values = ContentValues().apply { put("name", cleanName) }
        writableDatabase.update("radio_playlist_sources", values, "id = ?", arrayOf(sourceId.toString()))
    }

    /** Removes only the saved import source; already imported stations and their history remain untouched. */
    fun deletePlaylistSource(sourceId: Long) {
        writableDatabase.delete("radio_playlist_sources", "id = ?", arrayOf(sourceId.toString()))
    }

    fun markPlaylistSourceUpdated(url: String, updatedAt: Long = System.currentTimeMillis()) {
        val values = ContentValues().apply { put("last_updated_at", updatedAt) }
        writableDatabase.update("radio_playlist_sources", values, "url = ?", arrayOf(url))
    }

    fun importStations(stations: List<ImportedRadioStation>): Int =
        importStationsWithReport(stations).added

    fun importStationsWithReport(stations: List<ImportedRadioStation>): RadioStationImportReport {
        val db = writableDatabase
        var added = 0
        var updated = 0
        var skipped = 0
        db.beginTransaction()
        try {
            stations.forEach { station ->
                val name = station.name.trim().take(100)
                val url = station.streamUrl.trim()
                if (name.isEmpty() || !RadioStreamUrl.isSupported(url)) {
                    skipped++
                    return@forEach
                }
                val values = ContentValues().apply {
                    put("name", name)
                    put("stream_url", url)
                    put("genre", station.genre?.trim()?.take(60)?.takeIf(String::isNotEmpty))
                    put("added_at", System.currentTimeMillis())
                    put("is_hidden", 0)
                }
                val inserted = db.insertWithOnConflict(
                    "radio_stations", null, values, SQLiteDatabase.CONFLICT_IGNORE
                )
                if (inserted != -1L) {
                    added++
                } else {
                    val changed = db.update("radio_stations", values, "stream_url = ?", arrayOf(url))
                    if (changed > 0) updated++ else skipped++
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return RadioStationImportReport(added, updated, skipped)
    }

    /**
     * Updates only editable catalogue fields. Favorite state and all listening/airplay rows
     * remain attached to the station id, even when its stream URL changes.
     */
    fun updateStation(stationId: Long, name: String, streamUrl: String, genre: String?) {
        val input = RadioStationInputValidator.normalize(name, streamUrl, genre)
        val duplicateExists = readableDatabase.query(
            "radio_stations", arrayOf("id"), "stream_url = ? AND id != ?",
            arrayOf(input.streamUrl, stationId.toString()), null, null, null
        ).use { it.moveToFirst() }
        require(!duplicateExists) { "Diese Streamadresse ist bereits bei einem anderen Sender gespeichert." }

        val values = ContentValues().apply {
            put("name", input.name)
            put("stream_url", input.streamUrl)
            if (input.genre == null) putNull("genre") else put("genre", input.genre)
        }
        val updated = writableDatabase.update(
            "radio_stations", values, "id = ? AND is_hidden = 0", arrayOf(stationId.toString())
        )
        check(updated == 1) { "Der Sender wurde nicht gefunden oder ist nicht mehr verfügbar." }
    }

    fun setFavorite(stationId: Long, favorite: Boolean) {
        val values = ContentValues().apply { put("is_favorite", if (favorite) 1 else 0) }
        writableDatabase.update("radio_stations", values, "id = ?", arrayOf(stationId.toString()))
    }

    fun deleteStation(stationId: Long) {
        val values = ContentValues().apply {
            put("is_hidden", 1)
            put("is_favorite", 0)
        }
        writableDatabase.update("radio_stations", values, "id = ?", arrayOf(stationId.toString()))
    }

    fun startListeningSession(stationId: Long, startedAt: Long = System.currentTimeMillis()): Long {
        val values = ContentValues().apply {
            put("station_id", stationId)
            put("started_at", startedAt)
        }
        return writableDatabase.insertOrThrow("radio_listening_sessions", null, values)
    }

    fun finishListeningSession(sessionId: Long, endedAt: Long = System.currentTimeMillis()) {
        writableDatabase.execSQL(
            """
                UPDATE radio_listening_sessions
                SET ended_at = ?, duration_ms = MAX(0, ? - started_at)
                WHERE id = ? AND ended_at IS NULL
            """.trimIndent(),
            arrayOf(endedAt, endedAt, sessionId)
        )
    }

    fun getRecentlyHeardStations(
        limit: Int = 5,
        now: Long = System.currentTimeMillis()
    ): List<RadioRecentStation> {
        val result = mutableListOf<RadioRecentStation>()
        readableDatabase.rawQuery(
            """
                SELECT s.id, s.name, s.stream_url, s.genre, s.is_favorite,
                    MAX(COALESCE(r.ended_at, ?)) AS last_heard
                FROM radio_stations s
                INNER JOIN radio_listening_sessions r ON r.station_id = s.id
                WHERE s.is_hidden = 0
                GROUP BY s.id, s.name, s.stream_url, s.genre, s.is_favorite
                ORDER BY last_heard DESC, s.name COLLATE NOCASE
                LIMIT ?
            """.trimIndent(),
            arrayOf(now.toString(), limit.coerceIn(1, 50).toString())
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result += RadioRecentStation(
                    station = RadioStation(
                        id = cursor.getLong(0),
                        name = cursor.getString(1),
                        streamUrl = cursor.getString(2),
                        genre = cursor.getString(3),
                        isFavorite = cursor.getInt(4) == 1
                    ),
                    lastHeardAt = cursor.getLong(5)
                )
            }
        }
        return result
    }

    fun recordAirplay(
        stationId: Long,
        title: String,
        artist: String?,
        observedAt: Long = System.currentTimeMillis()
    ): Boolean {
        val cleanTitle = title.trim().take(200)
        if (cleanTitle.isEmpty()) return false
        val cleanArtist = artist?.trim()?.take(120)?.takeIf(String::isNotEmpty)
        val values = ContentValues().apply {
            put("station_id", stationId)
            put("title", cleanTitle)
            put("artist", cleanArtist)
            put("observed_at", observedAt)
        }
        writableDatabase.insertOrThrow("radio_airplay", null, values)
        return true
    }

    fun getStationRankingsBetween(
        start: Long,
        end: Long,
        limit: Int = 100,
        now: Long = System.currentTimeMillis()
    ): List<RadioStationRanking> {
        val result = mutableListOf<RadioStationRanking>()
        readableDatabase.rawQuery(
            """
                SELECT s.id, s.name, s.stream_url,
                    COALESCE(SUM(
                        CASE WHEN r.id IS NULL THEN 0
                        ELSE MAX(0, MIN(COALESCE(r.ended_at, ?), ?) - MAX(r.started_at, ?))
                        END
                    ), 0),
                    COUNT(r.id)
                FROM radio_stations s
                LEFT JOIN radio_listening_sessions r
                    ON r.station_id = s.id
                    AND r.started_at < ?
                    AND (r.ended_at IS NULL OR r.ended_at > ?)
                GROUP BY s.id, s.name, s.stream_url
                ORDER BY COALESCE(SUM(
                    CASE WHEN r.id IS NULL THEN 0
                    ELSE MAX(0, MIN(COALESCE(r.ended_at, ?), ?) - MAX(r.started_at, ?))
                    END
                ), 0) DESC, COUNT(r.id) DESC, s.name COLLATE NOCASE
                LIMIT ?
            """.trimIndent(),
            arrayOf(
                now.toString(), end.toString(), start.toString(),
                end.toString(), start.toString(),
                now.toString(), end.toString(), start.toString(),
                limit.coerceIn(1, 500).toString()
            )
        ).use { cursor ->
            while (cursor.moveToNext()) result += RadioStationRanking(
                cursor.getLong(0), cursor.getString(1), cursor.getString(2), cursor.getLong(3), cursor.getInt(4)
            )
        }
        return result
    }

    fun getTopRadioSongsBetween(start: Long, end: Long, limit: Int = 100): List<RadioSongRanking> {
        val result = mutableListOf<RadioSongRanking>()
        readableDatabase.rawQuery(
            """
                SELECT title, artist, COUNT(*) AS airplays, MAX(observed_at) AS last_heard
                FROM radio_airplay
                WHERE observed_at >= ? AND observed_at < ?
                GROUP BY title COLLATE NOCASE, COALESCE(artist, '') COLLATE NOCASE
                ORDER BY airplays DESC, last_heard DESC, title COLLATE NOCASE
                LIMIT ?
            """.trimIndent(),
            arrayOf(start.toString(), end.toString(), limit.coerceIn(1, 150).toString())
        ).use { cursor ->
            while (cursor.moveToNext()) result += RadioSongRanking(
                cursor.getString(0), cursor.getString(1), cursor.getInt(2), cursor.getLong(3)
            )
        }
        return result
    }

    fun getStationRankingsSince(
        since: Long,
        limit: Int = 100,
        now: Long = System.currentTimeMillis()
    ): List<RadioStationRanking> {
        val result = mutableListOf<RadioStationRanking>()
        readableDatabase.rawQuery(
            """
                SELECT s.id, s.name, s.stream_url,
                    COALESCE(SUM(
                        CASE WHEN r.id IS NULL THEN 0
                        ELSE MAX(0, MIN(COALESCE(r.ended_at, ?), ?) - MAX(r.started_at, ?))
                        END
                    ), 0),
                    COUNT(r.id)
                FROM radio_stations s
                LEFT JOIN radio_listening_sessions r
                    ON r.station_id = s.id
                    AND r.started_at < ?
                    AND (r.ended_at IS NULL OR r.ended_at > ?)
                GROUP BY s.id, s.name, s.stream_url
                ORDER BY COALESCE(SUM(
                    CASE WHEN r.id IS NULL THEN 0
                    ELSE MAX(0, MIN(COALESCE(r.ended_at, ?), ?) - MAX(r.started_at, ?))
                    END
                ), 0) DESC, COUNT(r.id) DESC, s.name COLLATE NOCASE
                LIMIT ?
            """.trimIndent(),
            arrayOf(
                now.toString(), now.toString(), since.toString(),
                now.toString(), since.toString(),
                now.toString(), now.toString(), since.toString(),
                limit.coerceIn(1, 500).toString()
            )
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result += RadioStationRanking(
                    cursor.getLong(0), cursor.getString(1), cursor.getString(2),
                    cursor.getLong(3), cursor.getInt(4)
                )
            }
        }
        return result
    }

    fun getTopRadioSongsSince(since: Long, limit: Int = 50): List<RadioSongRanking> {
        val result = mutableListOf<RadioSongRanking>()
        readableDatabase.rawQuery(
            """
                SELECT title, artist, COUNT(*) AS airplays, MAX(observed_at) AS last_heard
                FROM radio_airplay
                WHERE observed_at >= ?
                GROUP BY title COLLATE NOCASE, COALESCE(artist, '') COLLATE NOCASE
                ORDER BY airplays DESC, last_heard DESC, title COLLATE NOCASE
                LIMIT ?
            """.trimIndent(),
            arrayOf(since.toString(), limit.coerceIn(1, 150).toString())
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result += RadioSongRanking(
                    cursor.getString(0), cursor.getString(1), cursor.getInt(2), cursor.getLong(3)
                )
            }
        }
        return result
    }

    private fun findStationId(streamUrl: String): Long =
        readableDatabase.query(
            "radio_stations", arrayOf("id"), "stream_url = ?", arrayOf(streamUrl),
            null, null, null
        ).use { cursor -> if (cursor.moveToFirst()) cursor.getLong(0) else -1L }

    private fun createStationListsTables(db: SQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS radio_station_lists (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL COLLATE NOCASE UNIQUE
            )
        """.trimIndent())
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS radio_station_list_members (
                list_id INTEGER NOT NULL,
                station_id INTEGER NOT NULL,
                PRIMARY KEY (list_id, station_id),
                FOREIGN KEY (list_id) REFERENCES radio_station_lists(id) ON DELETE CASCADE,
                FOREIGN KEY (station_id) REFERENCES radio_stations(id) ON DELETE CASCADE
            )
        """.trimIndent())
        db.execSQL("CREATE INDEX IF NOT EXISTS index_radio_station_list_members_station ON radio_station_list_members(station_id)")
    }

    private fun createPlaylistSourceTable(db: SQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS radio_playlist_sources (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL,
                url TEXT NOT NULL UNIQUE,
                last_updated_at INTEGER
            )
        """.trimIndent())
    }

    companion object {
        private const val DATABASE_VERSION = 6
    }
}


/** Bounded retry schedule for transient web-radio stream failures. */
object RadioPlaybackRetryPolicy {
    const val MAX_ATTEMPTS = 3

    fun delayMillis(attempt: Int): Long? = when (attempt) {
        1 -> 2_000L
        2 -> 4_000L
        3 -> 8_000L
        else -> null
    }
}


/** Pure timing rules for the cancellable radio sleep timer. */
object RadioSleepTimerPolicy {
    /** UI countdown refresh cadence; the final stop still occurs at the exact deadline. */
    const val UI_UPDATE_INTERVAL_MS = 10_000L

    fun remainingMillis(endAtElapsedMs: Long, nowElapsedMs: Long): Long =
        (endAtElapsedMs - nowElapsedMs).coerceAtLeast(0L)

    fun shouldStopRadio(isRadioItem: Boolean, remainingMillis: Long): Boolean =
        isRadioItem && remainingMillis <= 0L
}

/**
 * Prevents M3U playlist downloads over cellular data when the user enables
 * data-saving protection. Wi-Fi and other non-cellular connections remain allowed.
 */
object RadioPlaylistRefreshPolicy {
    fun shouldRefresh(isCellular: Boolean, blockOnMobileData: Boolean): Boolean =
        !(isCellular && blockOnMobileData)
}


/** Computes the portion of a radio session that overlaps a reporting window. */
object RadioSessionDuration {
    fun inPeriod(
        startedAt: Long,
        endedAt: Long?,
        periodStart: Long,
        periodEnd: Long,
        now: Long
    ): Long {
        val effectiveEnd = minOf(endedAt ?: now, periodEnd, now)
        val effectiveStart = maxOf(startedAt, periodStart)
        return (effectiveEnd - effectiveStart).coerceAtLeast(0L)
    }
}


/** Produces concise relative labels for the radio listening history. */
object RadioRecentStationTime {
    fun label(lastHeardAt: Long, now: Long): String {
        val elapsed = (now - lastHeardAt).coerceAtLeast(0L)
        return when {
            elapsed < 60_000L -> "Gerade eben"
            elapsed < 3_600_000L -> "Vor ${elapsed / 60_000L} Min."
            elapsed < 86_400_000L -> "Vor ${elapsed / 3_600_000L} Std."
            else -> "Vor ${elapsed / 86_400_000L} Tagen"
        }
    }
}

/** Formats live radio metadata for display without mistaking the station name for a song. */
object RadioNowPlaying {
    fun format(title: String?, artist: String?, stationName: String?): String? {
        val cleanTitle = title?.trim()?.takeIf(String::isNotEmpty) ?: return null
        val cleanArtist = artist?.trim()?.takeIf(String::isNotEmpty)
        if (cleanArtist == null && cleanTitle.equals(stationName?.trim(), ignoreCase = true)) return null
        return if (cleanArtist == null) cleanTitle else "$cleanTitle · $cleanArtist"
    }
}


/** Low-frequency fallback checks keep radio-session accounting accurate without frequent wake-ups. */
object RadioSessionTrackingPolicy {
    const val FALLBACK_CHECK_INTERVAL_MS = 30_000L
    const val STATS_REFRESH_INTERVAL_MS = 30_000L
}
