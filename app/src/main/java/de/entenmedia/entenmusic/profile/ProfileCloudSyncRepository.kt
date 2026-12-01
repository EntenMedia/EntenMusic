package de.entenmedia.entenmusic.profile

import de.entenmedia.entenmusic.data.StoredPlaybackPosition
import de.entenmedia.entenmusic.data.TrackDatabase

/**
 * Bridges the sync protocol to exactly one already-selected local profile database.
 *
 * The caller must construct this repository with the database belonging to the active
 * profile. No global profile lookup or implicit profile switching is performed here.
 */
class ProfileCloudSyncRepository(
    private val profileId: String,
    private val database: TrackDatabase,
    private val settingsStore: CloudSyncSettingsStore,
    private val coordinator: CloudSyncCoordinator,
    private val now: () -> Long = System::currentTimeMillis
) {
    suspend fun synchronize(recoveryPhrase: CharArray): CloudSyncResult {
        require(profileId.isNotBlank())
        val settings = settingsStore.get(profileId)
        if (!CloudSyncPolicy.shouldSynchronize(settings)) {
            recoveryPhrase.fill('\u0000')
            return CloudSyncResult.NotEnabled
        }
        val syncId = requireNotNull(settings.profileSyncId)
        val localSnapshot = CloudSyncMergePlanner.createSnapshot(
            profileSyncId = syncId,
            updatedAt = now().coerceAtLeast(1L),
            positions = database.getSyncablePlaybackPositions()
        )

        val result = coordinator.synchronize(localSnapshot, recoveryPhrase)
        when (result) {
            is CloudSyncResult.Synced -> {
                database.savePlaybackPositions(
                    result.snapshot.playbackPositions.map { position ->
                        StoredPlaybackPosition(
                            mediaKey = position.mediaKey,
                            title = position.title,
                            artist = position.artist,
                            album = position.album,
                            durationMs = position.durationMs,
                            positionMs = position.positionMs,
                            updatedAt = position.updatedAt,
                            deviceId = position.deviceId,
                            syncable = true
                        )
                    }
                )
                settingsStore.recordSyncSuccess(profileId, now().coerceAtLeast(1L))
            }
            is CloudSyncResult.NeedsUserChoice ->
                settingsStore.recordSyncFailure(profileId, "POSITION_CONFLICT")
            is CloudSyncResult.RemoteChanged ->
                settingsStore.recordSyncFailure(profileId, "REMOTE_REVISION_CHANGED")
            CloudSyncResult.NotEnabled -> Unit
        }
        return result
    }
}
