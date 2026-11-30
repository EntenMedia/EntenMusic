package de.entenmedia.entenmusic.data

import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.charset.StandardCharsets

data class RadioStationBackupStation(
    val name: String,
    val streamUrl: String,
    val genre: String?,
    val isFavorite: Boolean
)

data class RadioStationBackupList(
    val name: String,
    val stationUrls: Set<String>
)

data class RadioStationBackup(
    val stations: List<RadioStationBackupStation>,
    val lists: List<RadioStationBackupList>
)

object RadioStationBackupSelection {
    fun singleList(backup: RadioStationBackup, listName: String): RadioStationBackup {
        val selected = backup.lists.firstOrNull { it.name.equals(listName, ignoreCase = true) }
            ?: error("Die Senderliste wurde nicht gefunden.")
        val selectedStations = backup.stations.filter { it.streamUrl in selected.stationUrls }
        val availableUrls = selectedStations.map { it.streamUrl }.toSet()
        return RadioStationBackup(
            stations = selectedStations,
            lists = listOf(selected.copy(stationUrls = selected.stationUrls.intersect(availableUrls)))
        )
    }
}

data class RadioStationBackupImportReport(
    val stationsAdded: Int,
    val stationsUpdated: Int,
    val stationsSkipped: Int,
    val listsAdded: Int,
    val membershipsAdded: Int
)

data class RadioStationBackupPreview(
    val stationsToAdd: Int,
    val stationsToUpdate: Int,
    val listsToAdd: Int,
    val listsAlreadyPresent: Int,
    val membershipsToAdd: Int,
    val membershipsAlreadyPresent: Int,
    val membershipsWithoutStation: Int,
    val favoritesToEnable: Int = 0,
    val favoritesToDisable: Int = 0
)

data class RadioStationBackupTargetOption(
    val name: String,
    val preview: RadioStationBackupPreview
)

data class RadioStationBackupRestorePlan(
    val backup: RadioStationBackup,
    val preview: RadioStationBackupPreview,
    val targetOptions: List<RadioStationBackupTargetOption> = emptyList()
)

object RadioStationBackupRetargeting {
    fun singleList(backup: RadioStationBackup, targetName: String): RadioStationBackup {
        require(backup.lists.size == 1) { "Nur einzelne Senderlisten können einem anderen Ziel zugeordnet werden." }
        val cleanName = RadioStationListNamePolicy.normalize(targetName)
        return backup.copy(lists = listOf(backup.lists.single().copy(name = cleanName)))
    }
}

object RadioStationBackupPreviewSummary {
    fun format(preview: RadioStationBackupPreview): String =
        "${preview.stationsToAdd} Sender neu, ${preview.stationsToUpdate} Sender aktualisieren; " +
            "${preview.listsToAdd} Listen neu, ${preview.listsAlreadyPresent} Listen ergänzen; " +
            "${preview.membershipsToAdd} Zuordnungen ergänzen, " +
            "${preview.membershipsAlreadyPresent} bereits vorhanden, " +
            "${preview.membershipsWithoutStation} ohne passenden Sender; " +
            "Favoriten: ${preview.favoritesToEnable} aktivieren, ${preview.favoritesToDisable} deaktivieren"
}

object RadioStationBackupPreviewPlanner {
    fun create(
        backup: RadioStationBackup,
        existingStationIdsByUrl: Map<String, Long>,
        existingLists: List<RadioStationList>,
        targetListName: String? = null,
        existingFavoritesByUrl: Map<String, Boolean> = emptyMap()
    ): RadioStationBackupPreview {
        val plannedBackup = if (targetListName != null && backup.lists.size == 1) {
            RadioStationBackupRetargeting.singleList(backup, targetListName)
        } else backup
        val backupUrls = plannedBackup.stations.map { it.streamUrl.trim() }.toSet()
        val existingListsByName = existingLists.associateBy { it.name.lowercase(java.util.Locale.ROOT) }
        var membershipsToAdd = 0
        var membershipsAlreadyPresent = 0
        var membershipsWithoutStation = 0
        var listsToAdd = 0

        plannedBackup.lists.forEach { list ->
            val existingList = existingListsByName[list.name.trim().lowercase(java.util.Locale.ROOT)]
            if (existingList == null) listsToAdd++
            list.stationUrls.forEach { rawUrl ->
                val url = rawUrl.trim()
                if (url !in backupUrls) {
                    membershipsWithoutStation++
                } else {
                    val existingStationId = existingStationIdsByUrl[url]
                    if (existingList != null && existingStationId != null &&
                        existingStationId in existingList.stationIds
                    ) {
                        membershipsAlreadyPresent++
                    } else {
                        membershipsToAdd++
                    }
                }
            }
        }

        val existingCount = backupUrls.count { it in existingStationIdsByUrl }
        val favoritesToEnable = plannedBackup.stations.count { station ->
            station.isFavorite && existingStationIdsByUrl.containsKey(station.streamUrl.trim()) &&
                existingFavoritesByUrl[station.streamUrl.trim()] == false
        }
        val favoritesToDisable = plannedBackup.stations.count { station ->
            !station.isFavorite && existingStationIdsByUrl.containsKey(station.streamUrl.trim()) &&
                existingFavoritesByUrl[station.streamUrl.trim()] == true
        }
        return RadioStationBackupPreview(
            stationsToAdd = (plannedBackup.stations.size - existingCount).coerceAtLeast(0),
            stationsToUpdate = existingCount,
            listsToAdd = listsToAdd,
            listsAlreadyPresent = backup.lists.size - listsToAdd,
            membershipsToAdd = membershipsToAdd,
            membershipsAlreadyPresent = membershipsAlreadyPresent,
            membershipsWithoutStation = membershipsWithoutStation,
            favoritesToEnable = favoritesToEnable,
            favoritesToDisable = favoritesToDisable
        )
    }
}

object RadioStationBackupImportSummary {
    fun format(report: RadioStationBackupImportReport): String =
        "${report.stationsAdded} Sender neu, ${report.stationsUpdated} aktualisiert, " +
            "${report.stationsSkipped} übersprungen; ${report.listsAdded} Listen neu, " +
            "${report.membershipsAdded} Zuordnungen ergänzt"
}

/** Versioned, local-only backup format for the radio catalogue and personal named lists. */
object RadioStationBackupCodec {
    const val MAX_BACKUP_BYTES = 5 * 1024 * 1024
    private const val FORMAT = "EntenMusicRadioLists"
    private const val VERSION = 1
    private const val MAX_STATIONS = 5_000
    private const val MAX_LISTS = 500
    private const val MAX_MEMBERSHIPS = 20_000

    fun encode(backup: RadioStationBackup): String {
        require(backup.stations.size <= MAX_STATIONS) { "Zu viele Radiosender für eine Sicherung." }
        require(backup.lists.size <= MAX_LISTS) { "Zu viele Senderlisten für eine Sicherung." }
        val stationUrls = backup.stations.map { it.streamUrl.trim() }
        require(stationUrls.distinct().size == stationUrls.size) { "Die Sicherung enthält dieselbe Streamadresse mehrfach." }
        val listNames = backup.lists.map { RadioStationListNamePolicy.normalize(it.name).lowercase() }
        require(listNames.distinct().size == listNames.size) { "Die Sicherung enthält doppelte Senderlistennamen." }
        val stations = JSONArray()
        backup.stations.forEach { station ->
            val name = station.name.trim().take(100)
            val url = station.streamUrl.trim()
            require(name.isNotEmpty() && RadioStreamUrl.isSupported(url)) {
                "Die Sicherung enthält einen ungültigen Sender."
            }
            stations.put(JSONObject()
                .put("name", name)
                .put("streamUrl", url)
                .put("genre", station.genre?.trim()?.take(60)?.takeIf(String::isNotEmpty))
                .put("favorite", station.isFavorite))
        }
        val lists = JSONArray()
        var membershipCount = 0
        backup.lists.forEach { list ->
            val name = RadioStationListNamePolicy.normalize(list.name)
            val urls = JSONArray()
            list.stationUrls.forEach { url ->
                require(RadioStreamUrl.isSupported(url)) { "Eine Senderliste enthält eine ungültige Streamadresse." }
                urls.put(url)
                membershipCount++
            }
            lists.put(JSONObject().put("name", name).put("stationUrls", urls))
        }
        require(membershipCount <= MAX_MEMBERSHIPS) { "Zu viele Senderlisten-Zuordnungen für eine Sicherung." }
        return JSONObject()
            .put("format", FORMAT)
            .put("version", VERSION)
            .put("stations", stations)
            .put("lists", lists)
            .toString(2)
            .also {
                require(it.toByteArray(StandardCharsets.UTF_8).size <= MAX_BACKUP_BYTES) {
                    "Die Sicherungsdatei ist größer als 5 MB."
                }
            }
    }

    fun parse(content: String): RadioStationBackup {
        require(content.toByteArray(StandardCharsets.UTF_8).size <= MAX_BACKUP_BYTES) {
            "Die Sicherungsdatei ist größer als 5 MB."
        }
        val root = JSONObject(content)
        require(root.optString("format") == FORMAT) { "Das ist keine EntenMusic-Senderlisten-Sicherung." }
        require(root.optInt("version", -1) == VERSION) { "Diese Version der Senderlisten-Sicherung wird nicht unterstützt." }
        val stationArray = root.getJSONArray("stations")
        val listArray = root.getJSONArray("lists")
        require(stationArray.length() <= MAX_STATIONS) { "Die Sicherung enthält zu viele Radiosender." }
        require(listArray.length() <= MAX_LISTS) { "Die Sicherung enthält zu viele Senderlisten." }

        val stations = buildList {
            val seenUrls = mutableSetOf<String>()
            for (index in 0 until stationArray.length()) {
                val item = stationArray.getJSONObject(index)
                val name = item.getString("name").trim().take(100)
                val url = item.getString("streamUrl").trim()
                require(name.isNotEmpty() && RadioStreamUrl.isSupported(url)) {
                    "Die Sicherung enthält einen ungültigen Sender."
                }
                require(seenUrls.add(url)) { "Die Sicherung enthält dieselbe Streamadresse mehrfach." }
                add(RadioStationBackupStation(
                    name = name,
                    streamUrl = url,
                    genre = if (item.isNull("genre")) null else item.getString("genre").trim().take(60).ifEmpty { null },
                    isFavorite = item.optBoolean("favorite", false)
                ))
            }
        }
        var membershipCount = 0
        val lists = buildList {
            val seenNames = mutableSetOf<String>()
            for (index in 0 until listArray.length()) {
                val item = listArray.getJSONObject(index)
                val name = RadioStationListNamePolicy.normalize(item.getString("name"))
                require(seenNames.add(name.lowercase())) { "Die Sicherung enthält doppelte Senderlistennamen." }
                val urls = item.getJSONArray("stationUrls")
                val members = linkedSetOf<String>()
                for (memberIndex in 0 until urls.length()) {
                    val url = urls.getString(memberIndex).trim()
                    require(RadioStreamUrl.isSupported(url)) {
                        "Eine Senderliste enthält eine ungültige Streamadresse."
                    }
                    if (members.add(url)) membershipCount++
                }
                add(RadioStationBackupList(name, members))
            }
        }
        require(membershipCount <= MAX_MEMBERSHIPS) { "Die Sicherung enthält zu viele Senderlisten-Zuordnungen." }
        return RadioStationBackup(stations, lists)
    }
}

object RadioStationBackupFileReader {
    fun read(input: InputStream): String {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var total = 0
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            total += count
            require(total <= RadioStationBackupCodec.MAX_BACKUP_BYTES) {
                "Die Sicherungsdatei ist größer als 5 MB."
            }
            output.write(buffer, 0, count)
        }
        return output.toString(StandardCharsets.UTF_8.name())
    }
}
