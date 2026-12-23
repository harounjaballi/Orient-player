package com.example

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import androidx.activity.compose.setContent
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.ViewModelProvider
import com.example.data.local.EpgProgramEntity
import com.example.data.local.EpisodeEntity
import com.example.data.local.LiveChannelEntity
import com.example.data.local.OrientDatabase
import com.example.data.local.PlaylistConfigEntity
import com.example.data.local.SeriesEntity
import com.example.data.local.VodMovieEntity
import com.example.data.remote.RadioStation
import com.example.ui.screens.RadiosScreen
import com.example.ui.viewmodel.OrientNavTab
import com.example.ui.viewmodel.OrientViewModel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Ouvre chaque écran de l'app avec et sans playlist et vérifie qu'aucun ne plante. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-land-xhdpi")
class ScreensTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    @Test
    fun tousLesEcransSOuvrent() {
        val viewModel = ViewModelProvider(rule.activity)[OrientViewModel::class.java]
        waitFor { viewModel.deviceStatus.value == "ACTIVE" }
        for (tab in OrientNavTab.entries) {
            rule.runOnUiThread { viewModel.selectTab(tab) }
            rule.waitForIdle()
            capture(tab.name.lowercase())
        }
    }

    @Test
    fun lesEcransAffichentUnCatalogue() {
        ajouterCatalogue()
        val viewModel = ViewModelProvider(rule.activity)[OrientViewModel::class.java]
        waitFor { viewModel.deviceStatus.value == "ACTIVE" && viewModel.recommendedItems.value.isNotEmpty() && viewModel.selectedChannel.value != null }
        assertEquals("La première chaîne, adulte, ne doit pas être choisie", "Chaîne 2", viewModel.selectedChannel.value?.name)
        for (tab in listOf(OrientNavTab.HOME_HUB, OrientNavTab.LIVE_TV, OrientNavTab.MOVIES, OrientNavTab.FAVORITES, OrientNavTab.PLAYLISTS)) {
            rule.runOnUiThread { viewModel.selectTab(tab) }
            rule.waitForIdle()
            capture("catalogue_${tab.name.lowercase()}")
        }
        rule.runOnUiThread { viewModel.openRecommendedItem(viewModel.recommendedItems.value.last()) }
        waitFor { viewModel.selectedEpisodes.value.isNotEmpty() }
        rule.waitForIdle()
        rule.onNodeWithText("Saison 3").assertExists()
        rule.onNodeWithText("Pilote").assertExists()
        capture("catalogue_series")
    }

    @Test
    @Config(sdk = [34], qualifiers = "w800dp-h360dp-land-xhdpi")
    fun liveTvSurTelephone() {
        ajouterCatalogue()
        val viewModel = ViewModelProvider(rule.activity)[OrientViewModel::class.java]
        waitFor { viewModel.deviceStatus.value == "ACTIVE" && viewModel.selectedChannel.value?.currentProgramTitle == "Le grand match" }
        rule.runOnUiThread { viewModel.selectTab(OrientNavTab.LIVE_TV) }
        rule.waitForIdle()
        capture("telephone_live_tv")
        rule.runOnUiThread { viewModel.selectTab(OrientNavTab.MOVIES) }
        rule.waitForIdle()
        capture("telephone_movies")
        rule.runOnUiThread { viewModel.selectTab(OrientNavTab.LIVE_TV) }
        rule.onNodeWithText("Chaîne +").performClick()
        waitFor { viewModel.selectedChannel.value?.name == "Chaîne 3" }
        rule.onNodeWithText("Toutes").assertExists()
    }

    @Test
    fun radiosParPays() {
        val stations = (1..12).map {
            RadioStation("r$it", "Radio $it", if (it % 3 == 0) "France" else "Tunisie", "pop • info", "MP3 • 128 kbps", "", "http://127.0.0.1:1/r$it")
        }
        rule.runOnUiThread {
            rule.activity.setContent {
                RadiosScreen(stations, "", "", tabTitle = { it.titleFr }, onSelectTab = {}, onOpenMenu = {}, onOpenFullscreen = {})
            }
        }
        rule.waitForIdle()
        capture("catalogue_radios")
        rule.onNodeWithText("France").performClick()
        rule.onNodeWithText("(4)").assertExists()
        rule.onNodeWithText("Radio 6").assertExists()
        rule.onNodeWithText("Radio 2").assertDoesNotExist()
    }

    private fun ajouterCatalogue() {
        val dao = OrientDatabase.getInstance(rule.activity).orientDao()
        runBlocking {
            val id = dao.insertPlaylist(PlaylistConfigEntity(deviceMac = "", name = "Salon", protocol = "XTREAM", serverUrl = "http://127.0.0.1:1", channelCount = 40, vodCount = 30, seriesCount = 1, lastUpdatedMillis = System.currentTimeMillis()))
            dao.replacePlaylistContent(
                id,
                (1..40).map { LiveChannelEntity(playlistId = id, channelNumber = it, name = "Chaîne $it", category = CATEGORIES[it % CATEGORIES.size], logoUrl = "", streamUrl = "http://127.0.0.1:1/$it", epgChannelId = "c$it", isAdult = it == 1) },
                (1..30).map { VodMovieEntity(isFavorite = it <= 5, playlistId = id, title = "Film $it", category = "Action", posterUrl = "http://127.0.0.1:1/p", backdropUrl = "", streamUrl = "http://127.0.0.1:1/m$it", year = 2020, genre = "Action", rating = 7.5, durationMinutes = 0, director = "", cast = "", description = "Résumé") },
                listOf(SeriesEntity(playlistId = id, title = "Ma série", category = "Drame", posterUrl = "http://127.0.0.1:1/p", backdropUrl = "", year = 0, genre = "Drame", rating = 0.0, seasonsCount = 1, description = "") to
                    listOf(EpisodeEntity(seriesId = 0, seasonNumber = 3, episodeNumber = 1, title = "Pilote", overview = "", durationMinutes = 40, thumbnailUrl = "", streamUrl = "http://127.0.0.1:1/e")))
            )
            val now = System.currentTimeMillis()
            dao.insertEpg(listOf(EpgProgramEntity(0, id, "$id|m|c2", "Le grand match", "Finale", now - 600_000, now + 600_000), EpgProgramEntity(0, id, "$id|m|c2", "Le journal", "", now + 600_000, now + 1_200_000)))
        }
    }

    private fun waitFor(condition: () -> Boolean) {
        val limit = System.currentTimeMillis() + 20_000
        while (!condition()) {
            check(System.currentTimeMillis() < limit) { "Délai dépassé" }
            shadowOf(Looper.getMainLooper()).idle()
            rule.waitForIdle()
            Thread.sleep(50)
        }
    }

    private fun capture(name: String) {
        val file = File("build/captures/$name.png").apply { parentFile?.mkdirs() }
        rule.runOnUiThread {
            val view = rule.activity.window.decorView
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
            if ("_" in name && name !in listOf("catalogue_home_hub", "home_hub", "catch_up", "live_tv", "catalogue_playlists")) {
                val out = java.io.ByteArrayOutputStream()
                Bitmap.createScaledBitmap(bitmap, 1100, 1100 * view.height / view.width, true).compress(Bitmap.CompressFormat.JPEG, 70, out)
                android.util.Base64.encodeToString(out.toByteArray(), android.util.Base64.NO_WRAP).chunked(3000).forEach { println("IMG:$name:$it") }
            }
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 90, it) }
        }
    }

    private companion object {
        val CATEGORIES = listOf("Sports", "News", "Cinéma", "Kids", "Documentaire", "Music")
    }
}
