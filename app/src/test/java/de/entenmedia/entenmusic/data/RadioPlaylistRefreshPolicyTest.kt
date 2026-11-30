package de.entenmedia.entenmusic.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RadioPlaylistRefreshPolicyTest {
    @Test
    fun blocksCellularRefreshWhenProtectionIsEnabled() {
        assertFalse(RadioPlaylistRefreshPolicy.shouldRefresh(isCellular = true, blockOnMobileData = true))
    }

    @Test
    fun allowsWifiRefreshEvenWhenProtectionIsEnabled() {
        assertTrue(RadioPlaylistRefreshPolicy.shouldRefresh(isCellular = false, blockOnMobileData = true))
    }

    @Test
    fun allowsCellularRefreshWhenUserDisablesProtection() {
        assertTrue(RadioPlaylistRefreshPolicy.shouldRefresh(isCellular = true, blockOnMobileData = false))
    }
}
