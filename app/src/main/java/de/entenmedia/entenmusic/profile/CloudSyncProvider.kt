package de.entenmedia.entenmusic.profile

/**
 * Provider boundary for optional cross-device sync.
 *
 * Implementations must use the provider's least-privilege private application storage,
 * authenticate only after explicit user consent, and transfer encrypted payload bytes.
 * They must not upload media files, local file URIs, filesystem paths, or profile passwords.
 */
interface CloudSyncProvider {
    val providerId: CloudSyncProviderId

    suspend fun readEncryptedSnapshot(profileSyncId: String): CloudSyncRemoteSnapshot?

    suspend fun writeEncryptedSnapshot(
        profileSyncId: String,
        encryptedPayload: ByteArray,
        expectedRevision: String?
    ): CloudSyncWriteResult

    suspend fun disconnect()
}

data class CloudSyncRemoteSnapshot(
    val encryptedPayload: ByteArray,
    val revision: String
)

sealed interface CloudSyncWriteResult {
    data class Written(val revision: String) : CloudSyncWriteResult
    data class RevisionConflict(val currentRevision: String?) : CloudSyncWriteResult
}
