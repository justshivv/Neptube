package app.neptube

import androidx.test.core.app.ApplicationProvider
import app.neptube.data.google.SecretBox
import app.neptube.data.google.SessionVault
import app.neptube.data.settings.GoogleProfile
import app.neptube.data.settings.SettingsStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The Android Keystore does not exist under Robolectric, so a stand-in cipher is used here. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class SessionVaultTest {
    private class FakeBox : SecretBox {
        var broken = false
        override fun seal(plain: String) = "sealed:" + plain.reversed()
        override fun open(sealed: String) = if (broken) null else sealed.removePrefix("sealed:").reversed()
    }

    @Test
    fun onlyTheSealedSessionReachesDiskAndSignOutRemovesIt() = runBlocking {
        val settings = SettingsStore(ApplicationProvider.getApplicationContext())
        val box = FakeBox()
        val vault = SessionVault(settings, box)
        val session = "SAPISID=secret-value; LOGIN_INFO=another"

        assertNull(vault.read())
        vault.save(session)
        assertFalse(settings.sealedSession()!!.contains("secret-value"))
        assertEquals(session, vault.read())

        // A key that is gone (new phone, cleared keystore) reads as signed out, not as a crash.
        box.broken = true
        assertNull(vault.read())
        box.broken = false

        settings.saveGoogleProfile(GoogleProfile("Sample Viewer", null))
        vault.clear()
        assertNull(vault.read())
        assertNull(settings.sealedSession())
        assertNull(settings.googleProfile.first())
    }
}
