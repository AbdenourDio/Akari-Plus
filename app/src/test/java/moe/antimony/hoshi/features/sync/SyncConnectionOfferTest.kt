package moe.antimony.hoshi.features.sync

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncConnectionOfferTest {
    @Test
    fun offersConnectionUntilDriveSyncIsOnWithAnAccount() {
        val on = SyncSettings(enabled = true, provider = SyncProvider.Gdrive)
        assertTrue(offersSyncConnection(on, DriveAuthStatus.NotConnected))
        assertTrue(offersSyncConnection(on.copy(enabled = false), DriveAuthStatus.Connected))
        assertFalse(offersSyncConnection(on, DriveAuthStatus.Connected))
        // Problems keep the detailed status rows.
        assertFalse(offersSyncConnection(on, DriveAuthStatus.RecoveryRequired))
        assertFalse(offersSyncConnection(on, DriveAuthStatus.Failed("denied")))
        assertFalse(offersSyncConnection(on.copy(provider = SyncProvider.Ttu, enabled = false), DriveAuthStatus.NotConnected))
    }
}
