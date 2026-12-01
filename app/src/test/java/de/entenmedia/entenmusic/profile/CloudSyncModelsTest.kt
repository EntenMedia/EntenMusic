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
        mediaKey: String = "track-key"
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
