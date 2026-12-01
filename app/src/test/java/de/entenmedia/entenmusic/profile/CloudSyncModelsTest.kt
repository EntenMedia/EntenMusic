package de.entenmedia.entenmusic.profile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudSyncModelsTest {
    private fun position(
        positionMs: Long,
        updatedAt: Long,
        deviceId: String = "device-a",
        mediaKey: String = "meta:track-key"
    ) = PlaybackPositionSnapshot(
        mediaKey = mediaKey,
        title = "Song",
        artist = "Artist",
        album = "Album",
        durationMs = 240_000L,
        positionMs = positionMs,
        updatedAt = updatedAt,
        deviceId = deviceId
    )

    @Test
    fun snapshotRoundTripsOnlyPortablePlaybackMetadata() {
        val snapshot = ProfileCloudSnapshot(
            profileSyncId = "shared-profile",
            updatedAt = 1_700_000_000_000L,
            playbackPositions = listOf(position(42_000L, 1_700_000_000_000L))
        )

        val decoded = CloudSyncSnapshotCodec.decode(CloudSyncSnapshotCodec.encode(snapshot))

        assertEquals(snapshot, decoded)
    }

    @Test(expected = IllegalArgumentException::class)
    fun portableSnapshotRejectsLocalOnlyMediaKeys() {
        position(10_000L, 100L).copy(mediaKey = "local:device-uri")
    }

    @Test
    fun newerPlaybackPositionWins() {
        val local = position(10_000L, 100L, "phone")
        val remote = position(30_000L, 200L, "tablet")

        val result = PlaybackPositionConflictResolver.resolve(local, remote)

        assertEquals(PlaybackPositionMerge.UsePosition(remote), result)
    }

    @Test
    fun equalTimestampWithDifferentProgressRequiresUserChoice() {
        val local = position(10_000L, 200L, "phone")
        val remote = position(30_000L, 200L, "tablet")

        val result = PlaybackPositionConflictResolver.resolve(local, remote)

        assertEquals(PlaybackPositionMerge.NeedsUserChoice(local, remote), result)
    }

    @Test
    fun sameProgressDoesNotCreateConflict() {
        val local = position(10_000L, 100L, "phone")
        val remote = position(10_000L, 200L, "tablet")

        val result = PlaybackPositionConflictResolver.resolve(local, remote)

        assertEquals(PlaybackPositionMerge.UsePosition(remote), result)
    }

    @Test
    fun mergePlanAppliesNewerRemoteProgressAndLeavesConflictsUntouched() {
        val local = position(10_000L, 100L, "phone")
        val newerRemote = position(30_000L, 200L, "tablet")
        val conflictLocal = position(15_000L, 100L, "phone-b", "meta:another-track")
        val conflictRemote = position(50_000L, 100L, "tablet-b", "meta:another-track")
        val snapshot = ProfileCloudSnapshot(
            profileSyncId = "shared-profile",
            updatedAt = 300L,
            playbackPositions = listOf(newerRemote, conflictRemote)
        )

        val plan = CloudSyncMergePlanner.planMerge(
            localPositions = mapOf(
                local.mediaKey to local,
                conflictLocal.mediaKey to conflictLocal
            ),
            remoteSnapshot = snapshot
        )

        assertEquals(listOf(newerRemote), plan.positionsToApply)
        assertEquals(1, plan.conflicts.size)
    }

    @Test
    fun snapshotFactoryExcludesDeviceSpecificEntries() {
        val portable = de.entenmedia.entenmusic.data.StoredPlaybackPosition(
            mediaKey = "meta:abc",
            title = "Song",
            artist = "Artist",
            album = null,
            durationMs = 100_000L,
            positionMs = 20_000L,
            updatedAt = 200L,
            deviceId = "phone",
            syncable = true
        )
        val localOnly = portable.copy(mediaKey = "local:abc", syncable = false)

        val snapshot = CloudSyncMergePlanner.createSnapshot(
            profileSyncId = "shared-profile",
            updatedAt = 300L,
            positions = listOf(portable, localOnly)
        )

        assertEquals(1, snapshot.playbackPositions.size)
        assertEquals("meta:abc", snapshot.playbackPositions.single().mediaKey)
    }

    @Test
    fun cloudSyncRequiresBothConnectionAndExplicitOptIn() {
        val disconnected = CloudSyncSettings(enabled = false)
        val connected = CloudSyncSettings(
            providerId = CloudSyncProviderId.GOOGLE_DRIVE,
            providerAccountId = "account",
            profileSyncId = "profile",
            connectedAt = 100L,
            enabled = false
        )

        assertFalse(CloudSyncPolicy.shouldSynchronize(disconnected))
        assertTrue(CloudSyncPolicy.canEnable(connected))
        assertFalse(CloudSyncPolicy.shouldSynchronize(connected))
        assertTrue(CloudSyncPolicy.shouldSynchronize(connected.copy(enabled = true)))
    }
}
