package com.example

import android.graphics.Bitmap
import android.os.Looper
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.lifecycle.ViewModelProvider
import com.example.ui.viewmodel.OrientNavTab
import com.example.ui.viewmodel.OrientViewModel
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Ouvre chaque écran de l'app sans playlist et vérifie qu'aucun ne plante. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-land-xhdpi")
class ScreensTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    @Test
    fun tousLesEcransSOuvrent() {
        val viewModel = ViewModelProvider(rule.activity)[OrientViewModel::class.java]
        val limit = System.currentTimeMillis() + 20_000
        while (viewModel.deviceStatus.value != "ACTIVE" && System.currentTimeMillis() < limit) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(50)
        }
        assertEquals("${viewModel.serverStatus.value} / ${viewModel.device.value}", "ACTIVE", viewModel.deviceStatus.value)
        for (tab in OrientNavTab.entries) {
            rule.runOnUiThread { viewModel.selectTab(tab) }
            rule.waitForIdle()
            capture(tab.name.lowercase())
        }
        rule.runOnUiThread { viewModel.selectTab(OrientNavTab.PLAYLISTS) }
        rule.onNodeWithTag("add_playlist_btn").performClick()
        rule.onNodeWithText("Ajouter une playlist").assertExists()
    }

    private fun capture(name: String) {
        val file = File("build/captures/$name.png").apply { parentFile?.mkdirs() }
        val bitmap = rule.onRoot().captureToImage().asAndroidBitmap()
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 90, it) }
    }
}
