package de.entenmedia.entenmusic.profile

/**
 * Coordinates one profile's encrypted snapshot transfer.
 *
 * The coordinator deliberately does not access the local database or enable sync. The
 * caller must first check the profile's explicit opt-in and then persist the returned
 * snapshot through the existing local repository. A conflict never writes remote data.
 */
class CloudSyncCoordinator(
    private val provider: CloudSyncProvider,
    private val now: () -> Long = System::currentTimeMillis
) {
    suspend fun synchronize(
        localSnapshot: ProfileCloudSnapshot,
        recoveryPhrase: CharArray
    ): CloudSyncResult = try {
        require(localSnapshot.profileSyncId.isNotBlank())
        val remote = provider.readEncryptedSnapshot(localSnapshot.profileSyncId)
        val remoteSnapshot = remote?.let { remoteFile ->
            try {
                val plaintext = CloudSyncPayloadCipher.decrypt(
                    remoteFile.encryptedPayload,
                    recoveryPhrase.copyOf()
                )
                try {
                    CloudSyncSnapshotCodec.decode(plaintext)
                } finally {
                    plaintext.fill(0)
                }
            } finally {
                remoteFile.encryptedPayload.fill(0)
            }
        } ?: ProfileCloudSnapshot(
            profileSyncId = localSnapshot.profileSyncId,
            updatedAt = localSnapshot.updatedAt,
            playbackPositions = emptyList()
        )

        require(remoteSnapshot.profileSyncId == localSnapshot.profileSyncId) {
            "The remote snapshot belongs to a different profile."
        }

        val localByKey = localSnapshot.playbackPositions.associateBy { it.mediaKey }
        val merged = localByKey.toMutableMap()
        val conflicts = mutableListOf<PlaybackPositionMerge.NeedsUserChoice>()

        remoteSnapshot.playbackPositions.forEach { remotePosition ->
            when (
                val decision = PlaybackPositionConflictResolver.resolve(
                    localByKey[remotePosition.mediaKey],
                    remotePosition
                )
            ) {
                is PlaybackPositionMerge.UsePosition -> merged[decision.position.mediaKey] = decision.position
                is PlaybackPositionMerge.NeedsUserChoice -> conflicts += decision
                null -> Unit
            }
        }

        if (conflicts.isNotEmpty()) {
            CloudSyncResult.NeedsUserChoice(conflicts)
        } else {
            val mergedSnapshot = ProfileCloudSnapshot(
                profileSyncId = localSnapshot.profileSyncId,
                updatedAt = maxOf(now(), localSnapshot.updatedAt, remoteSnapshot.updatedAt),
                playbackPositions = merged.values.sortedBy { it.mediaKey }
            )
            val plaintext = CloudSyncSnapshotCodec.encode(mergedSnapshot)
            val encrypted = try {
                CloudSyncPayloadCipher.encrypt(plaintext, recoveryPhrase.copyOf())
            } finally {
                plaintext.fill(0)
            }

            try {
                when (
                    val write = provider.writeEncryptedSnapshot(
                        profileSyncId = mergedSnapshot.profileSyncId,
                        encryptedPayload = encrypted,
                        expectedRevision = remote?.revision
                    )
                ) {
                    is CloudSyncWriteResult.Written ->
                        CloudSyncResult.Synced(mergedSnapshot, write.revision)
                    is CloudSyncWriteResult.RevisionConflict ->
                        CloudSyncResult.RemoteChanged(write.currentRevision)
                }
            } finally {
                encrypted.fill(0)
            }
        }
    } finally {
        recoveryPhrase.fill('\u0000')
    }
}

sealed interface CloudSyncResult {
    data object NotEnabled : CloudSyncResult

    data class Synced(
        val snapshot: ProfileCloudSnapshot,
        val revision: String
    ) : CloudSyncResult

    data class NeedsUserChoice(
        val conflicts: List<PlaybackPositionMerge.NeedsUserChoice>
    ) : CloudSyncResult

    data class RemoteChanged(val currentRevision: String?) : CloudSyncResult
}
