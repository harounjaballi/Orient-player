package com.example

import org.junit.Assert.assertFalse
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.layout.width
import org.junit.Assert.assertTrue
import com.sun.net.httpserver.HttpServer
import java.util.concurrent.TimeUnit
import java.util.concurrent.Executors
import java.util.concurrent.CountDownLatch
import java.net.InetSocketAddress
import com.example.ui.viewmodel.AppLanguage
import com.example.ui.theme.OrientThemeStyle
import com.example.core.i18n.TRANSLATIONS
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.SemanticsNode
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import androidx.activity.compose.setContent
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.lifecycle.ViewModelProvider
import com.example.core.security.VirtualMacManager
import com.example.data.local.DeviceEntity
import com.example.data.local.EpgProgramEntity
import com.example.data.local.EpisodeEntity
import com.example.data.local.LiveChannelEntity
import com.example.data.local.OrientDatabase
import com.example.data.local.PlaylistConfigEntity
import com.example.data.local.SeriesEntity
import com.example.data.local.VodMovieEntity
import com.example.data.remote.RadioStation
import com.example.ui.screens.ActivationScreen
import com.example.ui.screens.RadiosScreen
import com.example.ui.theme.OrientPlayerTheme
import com.example.ui.viewmodel.OrientNavTab
import com.example.ui.viewmodel.OrientViewModel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Ouvre chaque écran de l'app avec et sans playlist et vérifie qu'aucun ne plante. */
@OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-land-xhdpi")
class ScreensTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    /** Les tests partagent la même base et les mêmes réglages : on repart de zéro, comme après une installation. */
    @Before
    fun repartirDeZero() {
        runBlocking { OrientDatabase.getInstance(rule.activity).orientDao().clearContent() }
        val viewModel = ViewModelProvider(rule.activity)[OrientViewModel::class.java]
        rule.runOnUiThread {
            viewModel.selectPlaylist(OrientViewModel.ALL_PLAYLISTS)
            viewModel.setAppLanguage(AppLanguage.FR)
            viewModel.setThemeStyle(OrientThemeStyle.MIDNIGHT_BLUE)
            viewModel.dismissBannerMessage()
        }
    }

    @Test
    fun tousLesEcransSOuvrent() {
        val viewModel = ViewModelProvider(rule.activity)[OrientViewModel::class.java]
        entrer(viewModel)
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
        entrer(viewModel)
        waitFor { viewModel.recommendedItems.value.isNotEmpty() && viewModel.selectedChannel.value != null }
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
        rule.onNodeWithText("1. Pilote").assertExists()
        capture("catalogue_series")
    }

    /** En plein écran, OK ouvre les bouquets et les chaînes sans arrêter l'image. */
    @Test
    fun laToucheOkOuvreLesChaines() {
        ajouterCatalogue()
        val viewModel = ViewModelProvider(rule.activity)[OrientViewModel::class.java]
        entrer(viewModel)
        waitFor { viewModel.selectedChannel.value != null && viewModel.liveCatalog.value.all.isNotEmpty() }
        rule.runOnUiThread { viewModel.selectChannel(viewModel.selectedChannel.value!!, openFullscreen = true) }
        waitFor { rule.onAllNodesWithTag("fullscreen_video_player").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("channel_menu").assertDoesNotExist()
        rule.onNodeWithTag("fullscreen_video_player").requestFocus()
        rule.onNodeWithTag("fullscreen_video_player").performKeyInput { pressKey(Key.DirectionCenter) }
        waitFor { rule.onAllNodesWithTag("channel_menu").fetchSemanticsNodes().isNotEmpty() }
        capture("menu_chaines")
        val channel = viewModel.liveCatalog.value.all.first { !it.isAdult && it.id != viewModel.selectedChannel.value?.id }
        rule.onNodeWithTag("live_channel_card_${channel.channelNumber}").performClick()
        waitFor { rule.onAllNodesWithTag("channel_menu").fetchSemanticsNodes().isEmpty() }
        assertEquals(channel.id, viewModel.selectedChannel.value?.id)
        assertEquals(channel.id, viewModel.fullscreenPlayback.value?.channelId)
        rule.runOnUiThread { viewModel.savePlaybackProgressAndClose(0L, 0L) }
    }

    @Test
    @Config(sdk = [34], qualifiers = "w800dp-h360dp-land-xhdpi")
    fun liveTvSurTelephone() {
        ajouterCatalogue()
        val viewModel = ViewModelProvider(rule.activity)[OrientViewModel::class.java]
        entrer(viewModel)
        waitFor { viewModel.selectedChannel.value?.currentProgramTitle == "Le grand match" }
        rule.runOnUiThread { viewModel.selectTab(OrientNavTab.LIVE_TV) }
        rule.waitForIdle()
        capture("telephone_live_tv")
        rule.runOnUiThread { viewModel.selectTab(OrientNavTab.MOVIES) }
        rule.waitForIdle()
        capture("telephone_movies")
        rule.runOnUiThread { viewModel.selectTab(OrientNavTab.SETTINGS) }
        rule.waitForIdle()
        capture("telephone_settings")
        rule.runOnUiThread { viewModel.selectTab(OrientNavTab.LIVE_TV) }
        rule.onNodeWithText("Chaîne +").performClick()
        waitFor { viewModel.selectedChannel.value?.name == "Chaîne 3" }
        rule.onNodeWithText("Toutes").assertExists()
    }

    @Test
    fun lAccueilMontreLesPlusRegardes() {
        ajouterCatalogue()
        val viewModel = ViewModelProvider(rule.activity)[OrientViewModel::class.java]
        entrer(viewModel)
        waitFor { viewModel.recommendedItems.value.isNotEmpty() && viewModel.seriesList.value.isNotEmpty() }
        waitFor { rule.onAllNodesWithText("Nouveautés").fetchSemanticsNodes().isNotEmpty() }

        fun regarder(titre: String, jusqua: Long, reprise: Boolean = false) {
            val film = viewModel.movies.value.first { it.title == titre }
            rule.runOnUiThread { viewModel.playMovie(film, reprise); viewModel.savePlaybackProgressAndClose(jusqua, 5_400_000L) }
            waitFor { viewModel.movies.value.first { it.title == titre }.let { it.resumePositionMs == jusqua && it.lastWatchedMillis > film.lastWatchedMillis } }
        }
        regarder("Film 9", 20_000L) // trop court
        assertEquals(0, viewModel.recommendedItems.value.first().views)
        regarder("Film 3", 120_000L)
        regarder("Film 7", 120_000L)
        regarder("Film 7", 300_000L, reprise = true) // une reprise ne compte pas deux fois
        regarder("Film 3", 180_000L)
        waitFor { viewModel.recommendedItems.value.firstOrNull()?.views == 2 }
        assertEquals(listOf("Film 3" to 2, "Film 7" to 1), viewModel.recommendedItems.value.map { it.title to it.views })
        rule.waitForIdle()
        rule.onNodeWithText("Les plus regardés").assertExists()
        capture("accueil_plus_regardes")
    }

    /** La position est gardée même si l'application est fermée pendant le film ; un film fini repart du début. */
    @Test
    fun unFilmReprendOuIlSEstArrete() {
        ajouterCatalogue()
        val viewModel = ViewModelProvider(rule.activity)[OrientViewModel::class.java]
        entrer(viewModel)
        waitFor { viewModel.movies.value.isNotEmpty() }
        fun film() = viewModel.movies.value.first { it.title == "Film 5" }
        rule.runOnUiThread {
            viewModel.playMovie(film(), resume = true)
            val active = viewModel.fullscreenPlayback.value!!
            for (position in listOf(40_000L, 80_000L, 1_200_000L)) viewModel.savePlaybackProgress(active, position, 5_400_000L)
        }
        waitFor { film().resumePositionMs == 1_200_000L }
        assertEquals("Une seule vue, malgré plusieurs enregistrements", 1, film().watchCount)
        rule.runOnUiThread { viewModel.savePlaybackProgressAndClose(0L, 0L) } // fermé avant d'avoir redémarré
        rule.runOnUiThread { viewModel.playMovie(film(), resume = true) }
        assertEquals(1_200_000L, viewModel.fullscreenPlayback.value?.startPositionMs)
        rule.runOnUiThread { viewModel.savePlaybackProgressAndClose(5_300_000L, 5_400_000L) }
        waitFor { film().resumePositionMs == 0L }
        assertEquals(5_400_000L, film().totalDurationMs)
    }

    /** Chaque rubrique a sa recherche, qui porte sur tous ses bouquets et s'affine en choisissant l'un d'eux. */
    @Test
    fun rechercheDansChaqueRubrique() {
        ajouterCatalogue()
        val viewModel = ViewModelProvider(rule.activity)[OrientViewModel::class.java]
        entrer(viewModel)
        waitFor { viewModel.liveCatalog.value.all.isNotEmpty() && viewModel.movieCatalog.value.all.isNotEmpty() && viewModel.seriesCatalog.value.all.isNotEmpty() }
        val bouquet = viewModel.liveCatalog.value.categoryCounts.first().first
        rule.runOnUiThread { viewModel.selectLiveCategory(bouquet); viewModel.selectTab(OrientNavTab.LIVE_TV) }
        waitFor { rule.onAllNodesWithTag("section_search").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("section_search").performTextInput("CHAINE 3")
        rule.mainClock.advanceTimeBy(500) // pause dans la frappe
        waitFor { rule.onAllNodesWithTag("live_channel_card_3").fetchSemanticsNodes().isNotEmpty() && rule.onAllNodesWithTag("live_channel_card_4").fetchSemanticsNodes().isEmpty() }
        assertEquals("Toutes", viewModel.selectedLiveCategory.value)
        capture("recherche_live")
        rule.onNodeWithTag("section_search_clear").performClick()
        waitFor { rule.onAllNodesWithTag("live_channel_card_4").fetchSemanticsNodes().isNotEmpty() }

        rule.runOnUiThread { viewModel.selectTab(OrientNavTab.MOVIES) }
        waitFor { rule.onAllNodesWithTag("section_search").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("section_search").performTextInput("flim 7")
        rule.mainClock.advanceTimeBy(500) // pause dans la frappe
        waitFor { rule.onAllNodesWithText("Aucun film ici").fetchSemanticsNodes().isEmpty() && viewModel.sectionSearch.value?.second == "flim 7" }
        val film = viewModel.movies.value.first { it.title == "Film 7" }.id
        val autre = viewModel.movies.value.first { it.title == "Film 3" }.id
        waitFor { rule.onAllNodesWithTag("poster_$autre").fetchSemanticsNodes().isEmpty() }
        rule.onNodeWithTag("poster_$film").assertExists()
        capture("recherche_films")

        rule.runOnUiThread { viewModel.selectTab(OrientNavTab.SERIES) }
        waitFor { rule.onAllNodesWithTag("section_search").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("section_search").performTextInput("zzzz")
        rule.mainClock.advanceTimeBy(500) // pause dans la frappe
        waitFor { rule.onAllNodesWithText("Aucun résultat pour « zzzz »").fetchSemanticsNodes().isNotEmpty() }
        rule.runOnUiThread { viewModel.selectTab(OrientNavTab.LIVE_TV) }
        rule.waitForIdle()
        assertEquals("La recherche s'efface en changeant de rubrique", null, viewModel.sectionSearch.value)
    }

    /** Accueil : film interrompu et série en cours, puis fiche complète de chacun. */
    @Test
    fun continuerARegarderEtFiches() {
        ajouterCatalogue()
        val viewModel = ViewModelProvider(rule.activity)[OrientViewModel::class.java]
        entrer(viewModel)
        rule.runOnUiThread { viewModel.selectTab(OrientNavTab.HOME_HUB) }
        waitFor { viewModel.movies.value.isNotEmpty() && viewModel.seriesList.value.isNotEmpty() }
        rule.onNodeWithTag("continue_watching").assertDoesNotExist()

        val film = viewModel.movies.value.first { it.title == "Film 4" }
        rule.runOnUiThread { viewModel.playMovie(film, resume = true); viewModel.savePlaybackProgressAndClose(3_000_000L, 6_000_000L) }
        waitFor { viewModel.continueWatching.value.size == 1 }
        val serie = viewModel.seriesList.value.first()
        val episode = runBlocking { OrientDatabase.getInstance(rule.activity).orientDao().getEpisodesForSeries(serie.id).first() }
        rule.runOnUiThread { viewModel.playEpisode(serie, episode, resume = true) }
        waitFor { viewModel.fullscreenPlayback.value?.episodeId == episode.id }
        rule.runOnUiThread { viewModel.savePlaybackProgressAndClose(600_000L, 2_400_000L) }
        waitFor { viewModel.continueWatching.value.size == 2 }
        assertEquals(listOf("Ma série", "Film 4"), viewModel.continueWatching.value.map { it.title })
        assertEquals(listOf(30L, 50L), viewModel.continueWatching.value.map { it.remainingMinutes })
        rule.waitForIdle()
        rule.onNodeWithTag("continue_watching").assertExists()
        capture("accueil_continuer")
        rule.onNodeWithTag("continue_m${film.id}").performClick()
        waitFor { viewModel.fullscreenPlayback.value != null }
        assertEquals(3_000_000L, viewModel.fullscreenPlayback.value?.startPositionMs)
        rule.runOnUiThread { viewModel.savePlaybackProgressAndClose(0L, 0L) }

        rule.runOnUiThread { viewModel.openRecommendedItem(com.example.ui.viewmodel.RecommendedMediaItem("m", "", "", "", movie = film)) }
        waitFor { rule.onAllNodesWithTag("detail_page").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("Reprendre (50 min)").assertExists()
        rule.onNodeWithText("Depuis le début").assertExists()
        capture("fiche_film")
        rule.onNodeWithTag("detail_back").performClick()
        waitFor { rule.onAllNodesWithTag("movie_detail").fetchSemanticsNodes().isNotEmpty() }
        rule.runOnUiThread { viewModel.openRecommendedItem(com.example.ui.viewmodel.RecommendedMediaItem("s", "", "", "", series = serie)) }
        waitFor { rule.onAllNodesWithTag("detail_episode_s3e1").fetchSemanticsNodes().isNotEmpty() }
        capture("fiche_serie")
        // Vue jusqu'au bout, la série quitte la liste mais reste dans l'historique.
        rule.runOnUiThread { viewModel.playEpisode(serie, episode, resume = true) }
        waitFor { viewModel.fullscreenPlayback.value?.episodeId == episode.id }
        rule.runOnUiThread { viewModel.savePlaybackProgressAndClose(2_390_000L, 2_400_000L) }
        waitFor { viewModel.continueWatching.value.map { it.title } == listOf("Film 4") }
        waitFor { viewModel.seriesCatalog.value.recent.size == 1 }
    }

    @Test
    fun notificationDuPanel() {
        val viewModel = ViewModelProvider(rule.activity)[OrientViewModel::class.java]
        entrer(viewModel)
        rule.runOnUiThread { viewModel.showNotices(listOf(com.example.data.remote.AdminNotice(1, "Maintenance", "Ce soir à 22 h."), com.example.data.remote.AdminNotice(2, "Nouveautés", "Films ajoutés."))) }
        waitFor { rule.onAllNodesWithTag("admin_notice").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("Maintenance").assertExists()
        rule.onNodeWithTag("admin_notice_close").performClick()
        waitFor { rule.onAllNodesWithText("Nouveautés").fetchSemanticsNodes().isNotEmpty() }
        rule.runOnUiThread { viewModel.closeNotice(2) }
        waitFor { rule.onAllNodesWithTag("admin_notice").fetchSemanticsNodes().isEmpty() }
    }

    @Test
    fun touchesChainePleinEcran() {
        ajouterCatalogue()
        val viewModel = ViewModelProvider(rule.activity)[OrientViewModel::class.java]
        entrer(viewModel)
        waitFor { viewModel.visibleChannels.value.isNotEmpty() }
        val chaines = viewModel.visibleChannels.value
        rule.runOnUiThread { viewModel.selectChannel(chaines[1], true) }
        waitFor { rule.onAllNodesWithTag("fullscreen_video_player").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("fullscreen_video_player").requestFocus()
        rule.onNodeWithTag("fullscreen_video_player").performKeyInput { pressKey(Key.ChannelUp) }
        waitFor { viewModel.fullscreenPlayback.value?.channelId == chaines[2].id }
        rule.onNodeWithTag("fullscreen_video_player").performKeyInput { pressKey(Key.ChannelDown) }
        waitFor { viewModel.fullscreenPlayback.value?.channelId == chaines[1].id }
        rule.runOnUiThread { viewModel.savePlaybackProgressAndClose(0L, 0L) }
    }

    @Test
    fun guideTvEnGrille() {
        ajouterCatalogue()
        val viewModel = ViewModelProvider(rule.activity)[OrientViewModel::class.java]
        entrer(viewModel)
        waitFor { viewModel.visibleChannels.value.isNotEmpty() }
        rule.runOnUiThread { assertEquals(true, viewModel.openGuide()) }
        val deux = viewModel.visibleChannels.value.first { it.name == "Chaîne 2" }
        waitFor { rule.mainClock.advanceTimeBy(300); viewModel.guidePrograms.value[deux.id]?.size == 2 }
        rule.waitForIdle()
        rule.onAllNodesWithText("Le journal").fetchSemanticsNodes().let { assertEquals(1, it.size) }
        capture("guide_tv")
        // Au doigt : une fois pour choisir, une seconde fois pour ouvrir.
        rule.onNodeWithText("Le journal").performClick()
        rule.waitForIdle()
        assertEquals("détail et case", 2, rule.onAllNodesWithText("Le journal").fetchSemanticsNodes().size)
        rule.onAllNodesWithText("Le journal")[1].performClick()
        waitFor { viewModel.fullscreenPlayback.value?.title == "2. Chaîne 2" }
        rule.runOnUiThread { assertEquals("depuis une chaîne", true, viewModel.openGuide()) }
        assertEquals(null, viewModel.fullscreenPlayback.value)
    }

    @Test
    fun quitterDemandeConfirmation() {
        ajouterCatalogue()
        val viewModel = ViewModelProvider(rule.activity)[OrientViewModel::class.java]
        entrer(viewModel)
        fun retour() { rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }; rule.waitForIdle() }
        rule.runOnUiThread { viewModel.selectTab(OrientNavTab.SETTINGS) }
        rule.waitForIdle()
        retour()
        assertEquals("Retour ramène d'abord à l'accueil", OrientNavTab.HOME_HUB, viewModel.currentTab.value)
        rule.onNodeWithTag("exit_dialog").assertDoesNotExist()
        retour()
        waitFor { rule.onAllNodesWithTag("exit_dialog").fetchSemanticsNodes().isNotEmpty() }
        captureDialog("quitter")
        rule.onNodeWithTag("exit_no").performClick()
        waitFor { rule.onAllNodesWithTag("exit_dialog").fetchSemanticsNodes().isEmpty() }
        assertEquals(false, rule.activity.isFinishing)
        retour()
        rule.onNodeWithTag("exit_yes").performClick()
        assertEquals(true, rule.activity.isFinishing)
    }

    @Test
    fun rangerLesBouquets() {
        ajouterCatalogue()
        val viewModel = ViewModelProvider(rule.activity)[OrientViewModel::class.java]
        entrer(viewModel)
        fun bouquets() = viewModel.liveCatalog.value.categoryCounts.map { it.first }
        waitFor { bouquets().size == CATEGORIES.size }
        val avant = bouquets()
        try {
            rule.runOnUiThread { viewModel.selectTab(OrientNavTab.SETTINGS) }
            rule.waitForIdle()
            capture("reglages_bouquets")
            rule.onNodeWithTag("settings_screen").performScrollToNode(hasTestTag("settings_categories"))
            rule.onNodeWithTag("organize_LIVE").performClick()
            waitFor { rule.onAllNodesWithTag("category_organizer").fetchSemanticsNodes().isNotEmpty() }
            rule.onNodeWithTag("hide_${avant[0]}").performClick()
            rule.onNodeWithTag("top_${avant[2]}").performClick()
            rule.onNodeWithTag("down_${avant[1]}").performClick()
            rule.waitForIdle()
            captureDialog("ranger_bouquets")
            rule.onNodeWithTag("organizer_done").performClick()
            waitFor { bouquets().size == avant.size - 1 }
            assertEquals(listOf(avant[2], avant[3], avant[1]), bouquets().take(3))
            waitFor { viewModel.visibleChannels.value.none { it.category == avant[0] } }
        } finally {
            rule.runOnUiThread { viewModel.setCategoryLayout(com.example.ui.viewmodel.CatalogSection.LIVE, com.example.ui.viewmodel.CategoryLayout()) }
        }
        waitFor { bouquets() == avant }
    }

    @Test
    fun numeroDeChaine() {
        ajouterCatalogue()
        val viewModel = ViewModelProvider(rule.activity)[OrientViewModel::class.java]
        entrer(viewModel)
        waitFor { viewModel.visibleChannels.value.isNotEmpty() }
        rule.runOnUiThread { assertEquals("pas sur l'accueil", false, viewModel.typeChannelDigit(1)); viewModel.selectTab(OrientNavTab.LIVE_TV) }
        rule.waitForIdle()
        rule.runOnUiThread { viewModel.typeChannelDigit(0); viewModel.typeChannelDigit(3); viewModel.typeChannelDigit(7) }
        assertEquals("Chaîne 37", viewModel.typedChannel.value?.name)
        rule.onNodeWithTag("typed_channel").assertExists()
        capture("numero_chaine")
        rule.runOnUiThread { viewModel.openTypedChannel() }
        assertEquals("Chaîne 37", viewModel.selectedChannel.value?.name)
        assertEquals("37. Chaîne 37", viewModel.fullscreenPlayback.value?.title)
        rule.runOnUiThread { viewModel.typeChannelDigit(9); viewModel.typeChannelDigit(9); viewModel.openTypedChannel() }
        assertEquals("numéro inconnu : rien ne change", "Chaîne 37", viewModel.selectedChannel.value?.name)
        // 0 : la chaîne d'avant, aller et retour. Les chaînes traversées en zappant ne comptent pas.
        val trente = viewModel.visibleChannels.value.first { it.name == "Chaîne 30" }
        // Le temps de Robolectric n'avance que sur demande : assez pour « s'arrêter » sur une chaîne.
        fun regarder() = shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(2))
        regarder()
        rule.runOnUiThread { viewModel.selectChannel(trente, true) }
        regarder()
        waitFor { viewModel.previousChannel.value?.name == "Chaîne 37" }
        rule.runOnUiThread { viewModel.typeChannelDigit(0); viewModel.openTypedChannel() }
        assertEquals("Chaîne 37", viewModel.selectedChannel.value?.name)
        regarder()
        waitFor { viewModel.previousChannel.value?.name == "Chaîne 30" }
        // Zapper deux fois sans s'arrêter : on revient à la 37, pas à la 38.
        rule.runOnUiThread { viewModel.zapChannel(1); viewModel.zapChannel(1) }
        waitFor { viewModel.previousChannel.value?.name == "Chaîne 37" }
        regarder()
        waitFor { viewModel.previousChannel.value?.name == "Chaîne 37" }
        rule.runOnUiThread { viewModel.savePlaybackProgressAndClose(0L, 0L) }
    }

    @Test
    fun demarrerSurLaDerniereChaine() {
        ajouterCatalogue()
        val viewModel = ViewModelProvider(rule.activity)[OrientViewModel::class.java]
        entrer(viewModel)
        waitFor { viewModel.visibleChannels.value.isNotEmpty() }
        val chaine = viewModel.visibleChannels.value.first { it.name == "Chaîne 12" }
        runBlocking { OrientDatabase.getInstance(rule.activity).orientDao().markChannelWatched(chaine.id, System.currentTimeMillis()) }
        waitFor { viewModel.visibleChannels.value.any { it.lastWatchedMillis > 0L } }
        rule.runOnUiThread { viewModel.selectTab(OrientNavTab.HOME_HUB); viewModel.openLastChannel() }
        assertEquals("éteint par défaut", null, viewModel.fullscreenPlayback.value)
        try {
            rule.runOnUiThread { viewModel.setStartOnLastChannel(true); viewModel.openLastChannel() }
            waitFor { viewModel.fullscreenPlayback.value?.title == "12. Chaîne 12" }
            // L'app se ferme avant 10 secondes : la fois suivante, elle reste sur l'accueil.
            rule.runOnUiThread { viewModel.savePlaybackProgressAndClose(0L, 0L); viewModel.selectTab(OrientNavTab.HOME_HUB); viewModel.openLastChannel() }
            rule.waitForIdle()
            assertEquals(null, viewModel.fullscreenPlayback.value)
        } finally {
            rule.runOnUiThread { viewModel.setStartOnLastChannel(false) }
        }
    }

    @Test
    fun rappelDeFinAbonnement() {
        var ferme = 0
        fun ouvrir(numero: String, jours: Int) {
            rule.runOnUiThread {
                rule.activity.setContent { OrientPlayerTheme { com.example.ui.screens.RenewalDialog(com.example.core.Renewal(jours, false, "k"), numero, "00:1A:79:00:00:01") { ferme++ } } }
            }
            waitFor { rule.onAllNodesWithTag("renewal_dialog").fetchSemanticsNodes().isNotEmpty() }
        }
        ouvrir("21620123456", 3)
        rule.onNodeWithText("Votre abonnement se termine dans 3 jours").assertExists()
        rule.onNodeWithTag("renewal_qr").assertExists()
        captureDialog("rappel_whatsapp")
        rule.onNodeWithTag("renewal_close").performClick()
        assertEquals(1, ferme)
        ouvrir("", 1)
        waitFor { rule.onAllNodesWithTag("renewal_qr").fetchSemanticsNodes().isEmpty() }
    }

    @Test
    fun diagnosticComplet() {
        ajouterCatalogue()
        val viewModel = ViewModelProvider(rule.activity)[OrientViewModel::class.java]
        entrer(viewModel)
        rule.runOnUiThread { viewModel.selectTab(OrientNavTab.SETTINGS) }
        rule.waitForIdle()
        rule.onNodeWithTag("settings_screen").performScrollToNode(hasTestTag("settings_diagnostic"))
        rule.onNodeWithTag("settings_diagnostic").performClick()
        waitFor(90_000) { rule.onAllNodesWithText("Mesure en cours…").fetchSemanticsNodes().isEmpty() && rule.onAllNodesWithTag("diagnostic_dialog").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("Connexion refusée par le serveur").assertExists()
        captureDialog("diagnostic")
        rule.onNodeWithTag("diagnostic_close").performClick()
        waitFor { rule.onAllNodesWithTag("diagnostic_dialog").fetchSemanticsNodes().isEmpty() }
    }

    @Test
    fun telecommandeSurLeTelephone() {
        ajouterCatalogue()
        val viewModel = ViewModelProvider(rule.activity)[OrientViewModel::class.java]
        entrer(viewModel)
        waitFor { viewModel.visibleChannels.value.isNotEmpty() && viewModel.movies.value.isNotEmpty() }
        rule.runOnUiThread { viewModel.selectTab(OrientNavTab.MOVIES); viewModel.remoteSearch("film 12") }
        waitFor { viewModel.sectionSearch.value == OrientNavTab.MOVIES to "film 12" }
        val film = viewModel.movies.value.first { !it.isFavorite }
        rule.runOnUiThread { assertTrue(viewModel.remoteOpen("movie", film.id)); assertEquals(false, viewModel.shownFavorite()); viewModel.toggleShownFavorite() }
        waitFor { viewModel.shownFavorite() == true }
        rule.runOnUiThread { assertTrue(viewModel.removeFavorite("movie", film.id)) }
        waitFor { viewModel.shownFavorite() == false }
        // Une chaîne adulte cachée ne s'ouvre pas non plus depuis le téléphone.
        val adulte = viewModel.channels.value.first { it.isAdult }
        rule.runOnUiThread { assertFalse(viewModel.remoteOpen("channel", adulte.id)) }
        rule.runOnUiThread { viewModel.setShowRemotePairing(true) }
        waitFor { rule.onAllNodesWithTag("remote_pairing").fetchSemanticsNodes().isNotEmpty() }
        rule.runOnUiThread { viewModel.setShowRemotePairing(false) }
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

    /** Un nom trop long défile vers la gauche jusqu'à sa fin ; un nom court ne bouge pas. */
    @Test
    fun unNomDeChaineTropLongDefile() {
        fun scrollOf(tag: String) = rule.onNodeWithTag(tag).fetchSemanticsNode().config[SemanticsProperties.HorizontalScrollAxisRange].let { it.value() to it.maxValue() }
        rule.mainClock.autoAdvance = false
        rule.runOnUiThread {
            rule.activity.setContent {
                androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.width(220.dp)) {
                    for ((tag, name) in listOf("court" to "France 2", "long" to "FR - Canal+ Sport 360 Ultra HD 4K HEVC (secours 2)", "arabe" to "قناة الجزيرة الرياضية الإخبارية المباشرة عالية الجودة")) {
                        com.example.ui.screens.ScrollingLabel(name, 11.sp, androidx.compose.ui.text.font.FontWeight.Medium, scrolls = true, androidx.compose.ui.Modifier.width(120.dp).testTag(tag))
                    }
                }
            }
        }
        rule.mainClock.advanceTimeBy(600)
        assertEquals(0f to 0f, scrollOf("court"))
        assertEquals(0f, scrollOf("long").first)
        assertEquals(scrollOf("arabe").second, scrollOf("arabe").first)
        rule.mainClock.advanceTimeBy(900)
        assertTrue(scrollOf("long").let { (value, max) -> value > 0f && value < max })
        val duration = scrollOf("long").second / 2 / 45 * 1_000 // écran à 2 points par dp
        rule.mainClock.advanceTimeBy(duration.toLong())
        assertEquals(scrollOf("long").second, scrollOf("long").first)
        rule.mainClock.autoAdvance = true
        rule.runOnUiThread { rule.activity.setContent {} }
    }

    @Test
    fun ecranActivationAuPremierLancement() {
        val viewModel = ViewModelProvider(rule.activity)[OrientViewModel::class.java]
        waitFor { viewModel.showActivation.value == true && viewModel.deviceStatus.value == "ACTIVE" }
        rule.waitForIdle()
        rule.onNodeWithText(viewModel.deviceIdentity.value.virtualMac).assertExists()
        rule.onNodeWithText(viewModel.deviceIdentity.value.deviceKey).assertExists()
        rule.onNodeWithText("Exit").assertExists()
        rule.onNodeWithText("Refresh").performClick()
        waitFor { viewModel.showActivation.value == false && viewModel.isContentReady.value }
        rule.waitForIdle()
        rule.onNodeWithText("Refresh").assertDoesNotExist()
    }

    /** Refresh télécharge la playlist : l'accueil ne s'ouvre qu'avec toutes les chaînes et tous les films en mémoire. */
    @Test
    fun refreshChargeLaPlaylistAvantLAccueil() {
        val m3u = buildString {
            append("#EXTM3U\n")
            for (i in 1..14_446) append("#EXTINF:-1 tvg-id=\"c$i\" group-title=\"Bouquet ${i % 300}\",Chaîne $i\nhttp://127.0.0.1:1/live/u/p/$i.ts\n")
            for (i in 1..8_000) append("#EXTINF:-1 group-title=\"Films ${i % 60}\",Film $i\nhttp://127.0.0.1:1/movie/u/p/$i.mkv\n")
        }.toByteArray()
        val send = CountDownLatch(1)
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.executor = Executors.newCachedThreadPool()
        server.createContext("/") { exchange ->
            send.await(30, TimeUnit.SECONDS)
            exchange.sendResponseHeaders(200, m3u.size.toLong())
            exchange.responseBody.use { it.write(m3u) }
        }
        server.start()
        try {
            val viewModel = ViewModelProvider(rule.activity)[OrientViewModel::class.java]
            waitFor { viewModel.deviceStatus.value == "ACTIVE" && viewModel.isContentReady.value }
            runBlocking {
                OrientDatabase.getInstance(rule.activity).orientDao().insertPlaylist(
                    PlaylistConfigEntity(deviceMac = "", name = "Grande", protocol = "M3U", serverUrl = "http://127.0.0.1:${server.address.port}/liste.m3u")
                )
            }
            rule.runOnUiThread { viewModel.refreshActivation() }
            waitFor { viewModel.showActivation.value == false && viewModel.importingPlaylistIds.value.isNotEmpty() }
            assertFalse(viewModel.isContentReady.value)
            rule.onNodeWithTag("loading_screen").assertExists()
            rule.onNodeWithText("Téléchargement de la playlist…").assertExists()
            capture("chargement")

            val start = System.currentTimeMillis()
            send.countDown()
            waitFor(60_000) { viewModel.isContentReady.value }
            java.io.File("build/duree.txt").writeText("Playlist de 22 446 lignes prête en ${System.currentTimeMillis() - start} ms")
            assertEquals(14_446, viewModel.channels.value.size)
            assertEquals(8_000, viewModel.movies.value.size)
            rule.waitForIdle()
            rule.onNodeWithTag("loading_screen").assertDoesNotExist()
        } finally {
            send.countDown()
            server.stop(0)
        }
    }

    @Test
    fun essaiEnCoursPuisTermine() = essai("activation")

    @Test
    @Config(sdk = [34], qualifiers = "w640dp-h360dp-land-xhdpi")
    fun essaiSurPetitTelephone() = essai("telephone_activation")

    @Test
    fun toutEstTraduit() {
        ajouterCatalogue()
        val viewModel = ViewModelProvider(rule.activity)[OrientViewModel::class.java]
        entrer(viewModel)
        waitFor { viewModel.recommendedItems.value.isNotEmpty() }
        val oublis = mutableListOf<String>()
        for (language in listOf(AppLanguage.EN, AppLanguage.AR)) {
            rule.runOnUiThread { viewModel.setAppLanguage(language); viewModel.dismissBannerMessage() }
            for (tab in OrientNavTab.entries) {
                rule.runOnUiThread { viewModel.selectTab(tab) }
                rule.waitForIdle()
                capture("${language.code}_${tab.name.lowercase()}")
                // Un texte affiché identique au français alors que sa traduction diffère n'est pas branché.
                oublis += textes().filter { text -> TRANSLATIONS[text]?.let { (if (language == AppLanguage.EN) it.first else it.second) != text } == true }
                    .map { "${language.code} $tab : $it" }
            }
        }
        assertEquals(emptyList<String>(), oublis)
    }

    @Test
    fun chaqueThemeChangeLesEcrans() {
        ajouterCatalogue()
        val viewModel = ViewModelProvider(rule.activity)[OrientViewModel::class.java]
        entrer(viewModel)
        waitFor { viewModel.selectedChannel.value != null }
        for (tab in listOf(OrientNavTab.HOME_HUB, OrientNavTab.LIVE_TV, OrientNavTab.MOVIES, OrientNavTab.SETTINGS)) {
            val images = OrientThemeStyle.entries.map { style ->
                rule.runOnUiThread { viewModel.setThemeStyle(style); viewModel.selectTab(tab) }
                rule.waitForIdle()
                capture("theme_${style.name.lowercase()}_${tab.name.lowercase()}")
                File("build/captures/theme_${style.name.lowercase()}_${tab.name.lowercase()}.png").readBytes().toList()
            }
            assertEquals("Thèmes identiques sur $tab", images.size, images.distinct().size)
        }
    }

    @Test
    fun changerDePlaylistDepuisLAccueil() {
        val dao = OrientDatabase.getInstance(rule.activity).orientDao()
        val ids = runBlocking {
            listOf("Salon" to 3, "Chambre" to 5).map { (name, count) ->
                val id = dao.insertPlaylist(PlaylistConfigEntity(deviceMac = "", name = name, protocol = "M3U", serverUrl = "http://127.0.0.1:1/$name", channelCount = count, lastUpdatedMillis = System.currentTimeMillis()))
                dao.replacePlaylistContent(id, (1..count).map { LiveChannelEntity(playlistId = id, channelNumber = it, name = "$name $it", category = "Sports", logoUrl = "", streamUrl = "http://127.0.0.1:1/$name$it") }, emptyList(), emptyList())
                id
            }
        }
        val viewModel = ViewModelProvider(rule.activity)[OrientViewModel::class.java]
        entrer(viewModel)
        waitFor { viewModel.channels.value.size == 8 && viewModel.playlists.value.size == 2 }
        rule.onNodeWithTag("home_choose_playlist").performClick()
        rule.onNodeWithTag("choose_playlist_${ids[1]}").performClick()
        waitFor { viewModel.channels.value.size == 5 && viewModel.selectedChannel.value?.name == "Chambre 1" }
        rule.onNodeWithText("Chambre").assertExists()
        capture("accueil_playlist")
        rule.runOnUiThread { viewModel.deletePlaylist(viewModel.playlists.value.last()) }
        waitFor { viewModel.activePlaylistId.value == OrientViewModel.ALL_PLAYLISTS && viewModel.channels.value.size == 3 }
    }

    private fun textes(): List<String> {
        val found = mutableListOf<String>()
        fun visit(node: SemanticsNode) {
            node.config.getOrNull(SemanticsProperties.Text)?.forEach { found += it.text }
            node.config.getOrNull(SemanticsProperties.ContentDescription)?.let { found += it }
            node.children.forEach(::visit)
        }
        visit(rule.onRoot(useUnmergedTree = true).fetchSemanticsNode())
        return found
    }

    private fun essai(prefix: String) {
        val identity = VirtualMacManager.getOrCreateDeviceIdentity(rule.activity)
        var sorties = 0
        var numero = ""
        fun ouvrir(status: String, joursRestants: Double) {
            val device = DeviceEntity(
                virtualMac = identity.virtualMac, installationId = identity.installationId, activationCode = identity.activationCode,
                deviceKey = identity.deviceKey, clientName = "", deviceModel = identity.deviceModel, deviceType = identity.deviceType,
                status = "ACTIVE", subscriptionPlan = "TRIAL", startDateMillis = 0L,
                expirationDateMillis = System.currentTimeMillis() + (joursRestants * 86_400_000).toLong(),
                lastConnectionMillis = 0L, securityToken = ""
            )
            rule.runOnUiThread {
                rule.activity.setContent {
                    OrientPlayerTheme { ActivationScreen(identity, device, status, "Serveur connecté", false, numero, onRefresh = {}, onExit = { sorties++ }) }
                }
            }
            rule.waitForIdle()
        }
        ouvrir("ACTIVE", 14.9)
        rule.onNodeWithText("Essai gratuit : 15 jours restants").assertExists()
        capture("${prefix}_essai")
        ouvrir("EXPIRED", -0.1)
        rule.onNodeWithText("Essai gratuit terminé").assertExists()
        capture("${prefix}_termine")
        rule.onNodeWithText("Exit").performClick()
        assertEquals(1, sorties)
        numero = "21620123456"
        ouvrir("EXPIRED", -0.1)
        rule.onNodeWithContentDescription("QR code WhatsApp").assertExists()
        capture("${prefix}_whatsapp")
    }

    /** Sans serveur, l'app est active : il suffit de passer l'écran d'activation. */
    private fun entrer(viewModel: OrientViewModel) {
        waitFor { viewModel.deviceStatus.value == "ACTIVE" }
        rule.runOnUiThread { viewModel.refreshActivation() }
        waitFor { viewModel.showActivation.value == false && viewModel.isContentReady.value }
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

    private fun waitFor(timeoutMs: Long = 20_000, condition: () -> Boolean) {
        val limit = System.currentTimeMillis() + timeoutMs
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

    /** Une fenêtre a sa propre vue, au-dessus de celle de l'activité. */
    private fun captureDialog(name: String) {
        val file = File("build/captures/$name.png").apply { parentFile?.mkdirs() }
        rule.runOnUiThread {
            val view = org.robolectric.shadows.ShadowDialog.getLatestDialog().window!!.decorView
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 90, it) }
        }
    }

    private companion object {
        val CATEGORIES = listOf("Sports", "News", "Cinéma", "Kids", "Documentaire", "Music")
    }
}
