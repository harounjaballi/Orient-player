package com.example

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import androidx.activity.compose.setContent
import androidx.compose.ui.test.junit4.createAndroidComposeRule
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
import coil.Coil
import coil.ImageLoader
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-land-xhdpi")
class SiteTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private fun img(name: String) = "file://" + File("src/test/resources/site/$name.jpg").absolutePath

    private fun images() {
        Coil.setImageLoader(ImageLoader.Builder(rule.activity).allowHardware(false).crossfade(false).build())
        val reseau = rule.activity.getSystemService(android.net.ConnectivityManager::class.java)
        val caps = org.robolectric.shadows.ShadowNetworkCapabilities.newInstance()
        shadowOf(caps).addCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
        shadowOf(reseau).setNetworkCapabilities(reseau.activeNetwork, caps)
    }

    private fun settle() = repeat(60) {
        shadowOf(Looper.getMainLooper()).idle()
        rule.waitForIdle()
        Thread.sleep(50)
    }

    private fun shots(prefix: String, tabs: List<OrientNavTab>) {
        images()
        catalogue()
        val vm = ViewModelProvider(rule.activity)[OrientViewModel::class.java]
        waitFor { vm.deviceStatus.value == "ACTIVE" && vm.recommendedItems.value.isNotEmpty() && vm.selectedChannel.value?.currentProgramTitle == "Le grand match" }
        for (tab in tabs) {
            rule.runOnUiThread { vm.selectTab(tab) }
            settle()
            capture(prefix + tab.name.lowercase())
        }
        if (prefix == "tv_") {
            rule.runOnUiThread { vm.openRecommendedItem(vm.recommendedItems.value.last()) }
            waitFor { vm.selectedEpisodes.value.isNotEmpty() }
            settle()
            capture("tv_series")
        }
    }

    @Test
    fun television() = shots("tv_", listOf(OrientNavTab.HOME_HUB, OrientNavTab.LIVE_TV, OrientNavTab.MOVIES, OrientNavTab.FAVORITES))

    @Test
    @Config(sdk = [34], qualifiers = "w800dp-h360dp-land-xhdpi")
    fun telephone() = shots("tel_", listOf(OrientNavTab.LIVE_TV, OrientNavTab.MOVIES))

    @Test
    fun radios() {
        images()
        val noms = listOf("Radio Azur", "Onde Verte", "Radio Phare", "Sahra FM", "Port-Soleil FM", "Nocturne", "Route FM", "Cristal")
        val genres = listOf("pop", "nature", "actualités", "musique du monde", "variétés", "jazz", "rock", "classique")
        val stations = (0 until 24).map {
            RadioStation("r$it", if (it < 8) noms[it] else "${noms[it % 8]} ${it / 8 + 1}", if (it % 3 == 0) "France" else "Tunisie", genres[it % 8], "MP3 • 128 kbps", img("radio${it % 8}"), "http://127.0.0.1:1/r$it")
        }
        rule.runOnUiThread {
            rule.activity.setContent {
                com.example.ui.theme.OrientPlayerTheme { RadiosScreen(stations, "", "", tabTitle = { it.titleFr }, onSelectTab = {}, onOpenMenu = {}, onOpenFullscreen = {}) }
            }
        }
        settle()
        capture("tv_radios")
    }

    private fun catalogue() {
        val dao = OrientDatabase.getInstance(rule.activity).orientDao()
        val noms = listOf("Horizon Sport 1", "Info Méditerranée", "Bleu Cinéma", "Terre Doc", "Junior TV", "Muzika", "Sahra TV", "Horizon Sport 2", "Ciné Étoile", "Journal 24", "Nature Plus", "Kidoo")
        val cats = listOf("Sports", "News", "Cinéma", "Documentaire", "Kids", "Music", "Général", "Sports", "Cinéma", "News", "Documentaire", "Kids")
        val films = listOf("Les dunes bleues", "Minuit au port", "Le dernier phare", "Cap Nord", "La médina endormie", "Orbite 12", "Vent de sable", "Route 88", "Les toits de la ville", "L'archipel", "Haute altitude", "Mer calme", "Le sentier vert", "Neige rouge", "Planète Azur")
        val series = listOf("Les veilleurs", "Port-Soleil", "Station Alpha", "Les marées", "Cité haute", "Le col", "Oasis", "Longue route", "Lune froide")
        val genres = listOf("Aventure", "Drame", "Mystère", "Aventure", "Animation", "Science-fiction")
        runBlocking {
            val id = dao.insertPlaylist(PlaylistConfigEntity(deviceMac = "", name = "Salon", protocol = "XTREAM", serverUrl = "http://127.0.0.1:1", channelCount = 240, vodCount = 90, seriesCount = 9, lastUpdatedMillis = System.currentTimeMillis()))
            dao.replacePlaylistContent(
                id,
                (0 until 240).map { LiveChannelEntity(playlistId = id, channelNumber = it + 1, name = noms[it % 12] + if (it < 12) "" else " ${it / 12 + 1}", category = cats[it % 12], logoUrl = img("logo${it % 12}"), streamUrl = "http://127.0.0.1:1/$it", epgChannelId = "c$it", isAdult = false, isFavorite = it in listOf(0, 1, 2, 3, 4, 6, 7, 8, 10, 12, 14, 15, 18)) },
                (0 until 90).map { VodMovieEntity(isFavorite = it in listOf(0, 2, 4, 5, 9), playlistId = id, title = films[it % 15] + if (it < 15) "" else " ${it / 15 + 1}", category = genres[it % 6], posterUrl = img("film${it % 15}"), backdropUrl = "", streamUrl = "http://127.0.0.1:1/m$it", year = 2018 + it % 8, genre = genres[it % 6], rating = (71 + (it % 9) * 2) / 10.0, durationMinutes = 94 + it % 40, director = "", cast = "", description = "Au bout d'un long voyage, deux inconnus suivent la lumière et découvrent une ville que personne n'avait dessinée sur les cartes.") },
                series.mapIndexed { i, t ->
                    SeriesEntity(playlistId = id, title = t, category = genres[i % 6], posterUrl = img("serie$i"), backdropUrl = "", year = 2019 + i % 6, genre = genres[i % 6], rating = (74 + i) / 10.0, seasonsCount = 2, description = "Une équipe veille sur la ville quand tout le monde dort.") to
                        (1..8).map { e -> EpisodeEntity(seriesId = 0, seasonNumber = 1, episodeNumber = e, title = listOf("Pilote", "Le signal", "Marée basse", "La lettre", "Minuit", "Le pont", "Brume", "Retour")[e - 1], overview = "", durationMinutes = 42 + e, thumbnailUrl = "", streamUrl = "http://127.0.0.1:1/e$e") }
                }
            )
            val now = System.currentTimeMillis()
            dao.insertEpg(listOf(EpgProgramEntity(0, id, "$id|m|c0", "Le grand match", "Finale en direct", now - 3_300_000, now + 2_400_000), EpgProgramEntity(0, id, "$id|m|c0", "Le journal des sports", "", now + 2_400_000, now + 4_200_000)))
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
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 90, it) }
        }
    }

}
