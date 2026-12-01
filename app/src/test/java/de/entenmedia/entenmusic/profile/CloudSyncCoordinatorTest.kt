package de.entenmedia.entenmusic.profile

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudSyncCoordinatorTest {
    @Test
    fun firstSyncUploadsEncryptedSnapshotAndKeepsLocalPositions() = runBlocking {
        val provider = FakeProvider()
        val local = snapshot(position = 120_000L)
        val result = CloudSyncCoordinator(provider) { 500L }
            .synchronize(local, "a-long-recovery-phrase".toCharArray())

        assertTrue(result is CloudSyncResult.Synced)
        val synced = (result as CloudSyncResult.Synced).snapshot
        assertEquals(120_000L, synced.playbackPositions.single().positionMs)
        assertTrue(provider.lastWrittenPayload!!.isNotEmpty())
        assertEquals(null, provider.lastExpectedRevision)
    }

    @Test
    fun newerRemotePositionIsMergedAndWrittenAgainstItsRevision() = runBlocking {
        val provider = FakeProvider()
        provider.remoteRevision = "rev-7"
        provider.remotePayload = encrypted(snapshot(position = 240_000L, updatedAt = 200L))
        val result = CloudSyncCoordinator(provider) { 700L }
            .synchronize(snapshot(position = 120_000L, updatedAt = 100L), "a-long-recovery-phrase".toCharArray())

        assertTrue(result is CloudSyncResult.Synced)
        assertEquals(240_000L, (result as CloudSyncResult.Synced).snapshot.playbackPositions.single().positionMs)
        assertEquals("rev-7", provider.lastExpectedRevision)
    }

    @Test
    fun equalTimestampWithDifferentPositionsDoesNotOverwriteRemote() = runBlocking {
        val provider = FakeProvider()
        provider.remoteRevision = "rev-9"
        provider.remotePayload = encrypted(snapshot(position = 240_000L, updatedAt = 100L))
        val result = CloudSyncCoordinator(provider) { 700L }
            .synchronize(snapshot(position = 120_000L, updatedAt = 100L), "a-long-recovery-phrase".toCharArray())

        assertTrue(result is CloudSyncResult.NeedsUserChoice)
        assertEquals(0, provider.writeCount)
    }

    @Test
    fun providerRevisionRaceIsReportedInsteadOfOverwriting() = runBlocking {
        val provider = FakeProvider().apply { nextWriteResult = CloudSyncWriteResult.RevisionConflict("rev-new") }
        val result = CloudSyncCoordinator(provider) { 700L }
            .synchronize(snapshot(position = 120_000L), "a-long-recovery-phrase".toCharArray())

        assertEquals(CloudSyncResult.RemoteChanged("rev-new"), result)
    }

    private fun snapshot(position: Long, updatedAt: Long = 100L) = ProfileCloudSnapshot(
        profileSyncId = "profile-sync-1",
        updatedAt = updatedAt,
        playbackPositions = listOf(
            PlaybackPositionSnapshot(
                mediaKey = "meta:track-1",
                title = "Example",
                artist = "Example Artist",
                album = null,
                durationMs = 300_000L,
                positionMs = position,
                updatedAt = updatedAt,
                deviceId = "device-a"
            )
        )
    )

    private fun encrypted(snapshot: ProfileCloudSnapshot): ByteArray =
        CloudSyncPayloadCipher.encrypt(
            CloudSyncSnapshotCodec.encode(snapshot),
            "a-long-recovery-phrase".toCharArray()
        )

    private class FakeProvider : CloudSyncProvider {
        override val providerId = CloudSyncProviderId.GOOGLE_DRIVE
        var remotePayload: ByteArray? = null
        var remoteRevision: String? = null
        var lastWrittenPayload: ByteArray? = null
        var lastExpectedRevision: String? = null
        var writeCount = 0
        var nextWriteResult: CloudSyncWriteResult? = null

        override suspend fun listProfiles() = emptyList<CloudSyncRemoteProfile>()
        override suspend fun createProfile(displayName: String) =
            CloudSyncRemoteProfile("profile-sync-1", displayName, 1L)

        override suspend fun readEncryptedSnapshot(profileSyncId: String): CloudSyncRemoteSnapshot? =
            remotePayload?.let { CloudSyncRemoteSnapshot(it.copyOf(), remoteRevision ?: "rev-1") }

        override suspend fun writeEncryptedSnapshot(
            profileSyncId: String,
            encryptedPayload: ByteArray,
            expectedRevision: String?
        ): CloudSyncWriteResult {
            writeCount++
            lastWrittenPayload = encryptedPayload.copyOf()
            lastExpectedRevision = expectedRevision
            return nextWriteResult ?: CloudSyncWriteResult.Written("rev-written")
        }

        override suspend fun disconnect() = Unit
    }
}
