package com.example

import android.content.Context
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import com.example.core.security.VirtualMacManager
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Si un de ces tests échoue, les clients perdraient leur activation et leurs playlists : corriger le code, pas le test. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class IdentityTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun leCalculNeChangeJamais() {
        assertEquals(Triple("00:1A:79:43:A2:A4", "280-937", "380241"), VirtualMacManager.codesFor("orient-0123456789abcdef-board-modele"))
    }

    @Test
    fun memesCoordonneesApresReinstallation() {
        Settings.Secure.putString(context.contentResolver, Settings.Secure.ANDROID_ID, "a1b2c3d4e5f60718")
        val before = VirtualMacManager.getOrCreateDeviceIdentity(context)
        context.getSharedPreferences("orient_player_secure_identity", Context.MODE_PRIVATE).edit().clear().commit()
        assertEquals(before, VirtualMacManager.getOrCreateDeviceIdentity(context))
    }
}
