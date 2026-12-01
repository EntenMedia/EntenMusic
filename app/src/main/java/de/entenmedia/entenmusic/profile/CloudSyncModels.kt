package de.entenmedia.entenmusic.profile

import de.entenmedia.entenmusic.data.StoredPlaybackPosition
import org.json.JSONArray
import org.json.JSONObject

/** Providers are deliberately explicit; connecting one never enables synchronization by itself. */
enum class CloudSyncProviderId(val storageKey: String) {
    GOOGLE_DRIVE("google_drive");

    companion object {
        fun fromStorageKey(value: String?): CloudSyncProviderId? =
            entries.firstOrNull { it.storageKey == value }
    }
}

data class CloudSyncSettings(
    val providerId: CloudSyncProviderId? = null,
    val providerAccountId: String? = null,
    val accountLabel: String? = null,
    val profileSyncId: String? = null,
    val enabled: Boolean = false,
    val connectedAt: Long? = null,
    val lastSuccessfulSyncAt: Long? = null,
    val lastErrorCode: String? = null
) {
    val isConnected: Boolean
        get() = providerId != null && !providerAccountId.isNullOrBlank() &&
            !profileSyncId.isNullOrBlank() && connectedAt != null

    val canSync: Boolean get() = isConnected && enabled
}

/**
 * A portable playback position. It intentionally contains no file URI, filesystem path,
 * audio bytes, access token, or provider credential.
 */
data class PlaybackPositionSnapshot(
    val mediaKey: String,
    val title: String,
    val artist: String,
    val album: String?,
    val durationMs: Long?,
    val positionMs: Long,
    val updatedAt: Long,
    val deviceId: String
) {
    init {
        require(mediaKey.startsWith("meta:") && mediaKey.length <= MAX_MEDIA_KEY_LENGTH)
        require(title.isNotBlank() && title.length <= MAX_TEXT_LENGTH)
        require(artist.isNotBlank() && artist.length <= MAX_TEXT_LENGTH)
        require(album == null || album.length <= MAX_TEXT_LENGTH)
        require(durationMs == null || durationMs > 0L)
        require(positionMs >= 0L)
        require(durationMs == null || positionMs <= durationMs)
        require(updatedAt > 0L)
        require(deviceId.isNotBlank() && deviceId.length <= MAX_DEVICE_ID_LENGTH)
    }

    companion object {
        const val MAX_MEDIA_KEY_LENGTH = 128
        const val MAX_TEXT_LENGTH = 200
        const val MAX_DEVICE_ID_LENGTH = 80
    }
}

data class ProfileCloudSnapshot(
    val schemaVersion: Int = CloudSyncSnapshotCodec.CURRENT_SCHEMA_VERSION,
    val profileSyncId: String,
    val updatedAt: Long,
    val playbackPositions: List<PlaybackPositionSnapshot>
) {
    init {
        require(schemaVersion == CloudSyncSnapshotCodec.CURRENT_SCHEMA_VERSION)
        require(profileSyncId.isNotBlank() && profileSyncId.length <= 80)
        require(updatedAt > 0L)
        require(playbackPositions.size <= CloudSyncSnapshotCodec.MAX_POSITION_COUNT)
        require(playbackPositions.map { it.mediaKey }.toSet().size == playbackPositions.size)
    }
}

sealed interface PlaybackPositionMerge {
    data class UsePosition(val position: PlaybackPositionSnapshot) : PlaybackPositionMerge
    data class NeedsUserChoice(
        val local: PlaybackPositionSnapshot,
        val remote: PlaybackPositionSnapshot
    ) : PlaybackPositionMerge
}

/**
 * Newer timestamps win. An exact timestamp tie with different positions is surfaced
 * as a conflict rather than silently replacing one device's progress.
 */
object PlaybackPositionConflictResolver {
    fun resolve(
        local: PlaybackPositionSnapshot?,
        remote: PlaybackPositionSnapshot?
    ): PlaybackPositionMerge? {
        if (local == null && remote == null) return null
        if (local == null) return PlaybackPositionMerge.UsePosition(requireNotNull(remote))
        if (remote == null) return PlaybackPositionMerge.UsePosition(local)
        if (local.mediaKey != remote.mediaKey) {
            return PlaybackPositionMerge.NeedsUserChoice(local, remote)
        }
        if (local.positionMs == remote.positionMs) {
            return PlaybackPositionMerge.UsePosition(
                if (remote.updatedAt > local.updatedAt) remote else local
            )
        }
        return when {
            local.updatedAt > remote.updatedAt -> PlaybackPositionMerge.UsePosition(local)
            remote.updatedAt > local.updatedAt -> PlaybackPositionMerge.UsePosition(remote)
            else -> PlaybackPositionMerge.NeedsUserChoice(local, remote)
        }
    }
}

object CloudSyncPolicy {
    fun canEnable(settings: CloudSyncSettings): Boolean = settings.isConnected

    fun shouldSynchronize(settings: CloudSyncSettings): Boolean =
        settings.isConnected && settings.enabled

    fun shouldOfferCrossDeviceResume(settings: CloudSyncSettings): Boolean =
        shouldSynchronize(settings)
}

/** Versioned, bounded JSON format for personal playback metadata only. */
object CloudSyncSnapshotCodec {
    const val CURRENT_SCHEMA_VERSION = 1
    const val MAX_POSITION_COUNT = 5_000
    const val MAX_PAYLOAD_BYTES = 2 * 1024 * 1024

    fun encode(snapshot: ProfileCloudSnapshot): ByteArray {
        require(snapshot.playbackPositions.size <= MAX_POSITION_COUNT)
        val root = JSONObject()
            .put("schemaVersion", snapshot.schemaVersion)
            .put("profileSyncId", snapshot.profileSyncId)
            .put("updatedAt", snapshot.updatedAt)
        val positions = JSONArray()
        snapshot.playbackPositions.forEach { position ->
            positions.put(
                JSONObject()
                    .put("mediaKey", position.mediaKey)
                    .put("title", position.title)
                    .put("artist", position.artist)
                    .put("album", position.album)
                    .put("durationMs", position.durationMs)
                    .put("positionMs", position.positionMs)
                    .put("updatedAt", position.updatedAt)
                    .put("deviceId", position.deviceId)
            )
        }
        root.put("playbackPositions", positions)
        val bytes = root.toString().toByteArray(Charsets.UTF_8)
        require(bytes.size <= MAX_PAYLOAD_BYTES) { "Cloud sync snapshot is too large." }
        return bytes
    }

    fun decode(bytes: ByteArray): ProfileCloudSnapshot {
        require(bytes.isNotEmpty() && bytes.size <= MAX_PAYLOAD_BYTES) {
            "Cloud sync snapshot size is invalid."
        }
        val root = JSONObject(bytes.toString(Charsets.UTF_8))
        val version = root.getInt("schemaVersion")
        require(version == CURRENT_SCHEMA_VERSION) { "Unsupported cloud sync schema." }
        val positionsJson = root.getJSONArray("playbackPositions")
        require(positionsJson.length() <= MAX_POSITION_COUNT) { "Too many playback positions." }
        val positions = buildList {
            for (index in 0 until positionsJson.length()) {
                val item = positionsJson.getJSONObject(index)
                add(
                    PlaybackPositionSnapshot(
                        mediaKey = item.getString("mediaKey"),
                        title = item.getString("title"),
                        artist = item.getString("artist"),
                        album = item.optString("album").takeIf { it.isNotBlank() },
                        durationMs = if (item.isNull("durationMs")) null else item.getLong("durationMs"),
                        positionMs = item.getLong("positionMs"),
                        updatedAt = item.getLong("updatedAt"),
                        deviceId = item.getString("deviceId")
                    )
                )
            }
        }
        return ProfileCloudSnapshot(
            schemaVersion = version,
            profileSyncId = root.getString("profileSyncId"),
            updatedAt = root.getLong("updatedAt"),
            playbackPositions = positions
        )
    }
}

data class CloudSyncMergePlan(
    val positionsToApply: List<PlaybackPositionSnapshot>,
    val conflicts: List<PlaybackPositionMerge.NeedsUserChoice>
)

/** Builds a portable snapshot and a non-destructive merge plan for one profile. */
object CloudSyncMergePlanner {
    fun createSnapshot(
        profileSyncId: String,
        updatedAt: Long,
        positions: List<StoredPlaybackPosition>
    ): ProfileCloudSnapshot {
        val portable = positions.asSequence()
            .filter { it.syncable && it.mediaKey.startsWith("meta:") && !it.artist.isNullOrBlank() }
            .distinctBy { it.mediaKey }
            .take(CloudSyncSnapshotCodec.MAX_POSITION_COUNT)
            .map {
                PlaybackPositionSnapshot(
                    mediaKey = it.mediaKey,
                    title = it.title,
                    artist = requireNotNull(it.artist),
                    album = it.album,
                    durationMs = it.durationMs,
                    positionMs = it.positionMs,
                    updatedAt = it.updatedAt,
                    deviceId = it.deviceId
                )
            }
            .toList()
        return ProfileCloudSnapshot(
            profileSyncId = profileSyncId,
            updatedAt = updatedAt,
            playbackPositions = portable
        )
    }

    fun planMerge(
        localPositions: Map<String, PlaybackPositionSnapshot>,
        remoteSnapshot: ProfileCloudSnapshot
    ): CloudSyncMergePlan {
        val updates = mutableListOf<PlaybackPositionSnapshot>()
        val conflicts = mutableListOf<PlaybackPositionMerge.NeedsUserChoice>()
        remoteSnapshot.playbackPositions.forEach { remote ->
            when (val decision = PlaybackPositionConflictResolver.resolve(localPositions[remote.mediaKey], remote)) {
                is PlaybackPositionMerge.UsePosition -> {
                    if (decision.position == remote) updates += remote
                }
                is PlaybackPositionMerge.NeedsUserChoice -> conflicts += decision
                null -> Unit
            }
        }
        return CloudSyncMergePlan(updates, conflicts)
    }
}
