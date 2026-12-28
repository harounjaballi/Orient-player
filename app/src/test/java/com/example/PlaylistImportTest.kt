package com.example

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.util.Base64
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.security.VirtualMacManager
import com.example.data.local.LiveChannelEntity
import com.example.data.local.OrientDatabase
import com.example.data.local.PlaylistConfigEntity
import com.example.data.local.PlaylistProtocol
import com.example.data.remote.IptvProtocolService
import com.example.data.remote.RadioService
import com.example.data.repository.OrientRepository
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.net.InetSocketAddress
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.zip.GZIPOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PlaylistImportTest {
    private lateinit var server: HttpServer
    private lateinit var db: OrientDatabase
    private lateinit var repository: OrientRepository
    private var liveStreams = LIVE
    private val base get() = "http://127.0.0.1:${server.address.port}"
    private val context get() = ApplicationProvider.getApplicationContext<Context>()
    private val identity get() = VirtualMacManager.getOrCreateDeviceIdentity(context)

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(context, OrientDatabase::class.java).allowMainThreadQueries().build()
        repository = OrientRepository(context, db.orientDao())
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val query = exchange.requestURI.rawQuery.orEmpty()
            val path = exchange.requestURI.path
            val body = when {
                path == "/get.php" && "username=ordre" in query -> """#EXTM3U
#EXTINF:-1 group-title="Inconnu",X
http://x/live/u/p/1.ts
#EXTINF:-1 group-title="Adultes",Y
http://x/live/u/p/2.ts
#EXTINF:-1 group-title="Sport",Z
http://x/live/u/p/3.ts""".toByteArray()
                path == "/liste.m3u" -> m3u().toByteArray()
                path == "/guide.xml.gz" -> gzip(xmltv())
                "password=faux" in query -> """{"user_info":{"auth":0}}""".toByteArray()
                "get_live_categories" in query -> """[{"category_id":"1","category_name":"Sport"},{"category_id":"2","category_name":"Adultes"}]""".toByteArray()
                "get_live_streams" in query -> liveStreams.toByteArray()
                "get_vod_categories" in query -> """[{"category_id":"5","category_name":"Action"}]""".toByteArray()
                "get_vod_streams" in query -> """[{"stream_id":50,"name":"Film A (2021)","category_id":"5","container_extension":"mkv","rating":"7.5"}]""".toByteArray()
                "get_series_categories" in query -> "{}".toByteArray()
                "get_series_info" in query -> EPISODES.toByteArray()
                "get_series" in query -> """[{"series_id":70,"name":"Série A","category_id":null,"cover":"http://x/c.jpg","backdrop_path":["a"]}]""".toByteArray()
                "get_simple_data_table" in query -> catchUp().toByteArray()
                else -> """{"user_info":{"auth":1,"status":"Active"}}""".toByteArray()
            }
            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        server.start()
    }

    @After
    fun tearDown() {
        server.stop(0)
        db.close()
    }

    private suspend fun addXtream(password: String = "p") =
        repository.addPlaylist(identity, "Test", PlaylistProtocol.XTREAM, "$base/", "u", password, "")

    @Test
    fun xtreamImporteToutLeCatalogue(): Unit = runBlocking {
        assertEquals("« Test » : 3 chaînes, 1 films, 1 séries", addXtream())
        val channels = repository.allChannels.first()
        assertEquals(listOf("Sport", "Adultes", "Autres"), channels.map { it.category })
        assertEquals(listOf(false, true, false), channels.map { it.isAdult })
        assertEquals("$base/live/u/p/10.m3u8", channels[0].streamUrl)
        val movie = repository.allMovies.first().single()
        assertEquals("$base/movie/u/p/50.mkv", movie.streamUrl)
        assertEquals(2021, movie.year)

        val series = repository.allSeries.first().single()
        assertNull(repository.loadEpisodes(series))
        val episodes = repository.getEpisodes(series.id)
        assertEquals(listOf(1 to "Pilote", 2 to "Retour"), episodes.map { it.seasonNumber to it.title })
        assertEquals("$base/series/u/p/900.mp4", episodes[0].streamUrl)
        assertEquals(30, episodes[0].durationMinutes)
    }

    @Test
    fun deuxSynchronisationsNImportentQuUneFois(): Unit = runBlocking {
        db.orientDao().insertPlaylist(com.example.data.local.PlaylistConfigEntity(deviceMac = "", name = "Test", protocol = "XTREAM", serverUrl = base, username = "u", password = "p"))
        val results = listOf(async { repository.refreshPlaylists(3_600_000) }, async { repository.refreshPlaylists(3_600_000) }).awaitAll()
        assertEquals(listOf("« Test » : 3 chaînes, 1 films, 1 séries"), results.flatten())
    }

    /** Les bouquets suivent la liste du fournisseur, même si les chaînes sont numérotées autrement. */
    @Test
    fun lesBouquetsGardentLOrdreDuFournisseur(): Unit = runBlocking {
        fun channel(number: Int, category: String, rank: Int) =
            com.example.data.local.LiveChannelEntity(channelNumber = number, name = "$number", category = category, logoUrl = "", streamUrl = "", categoryRank = rank)
        val catalog = com.example.ui.viewmodel.Catalog.of(
            listOf(channel(1, "Sport", 2), channel(2, "Autres", Int.MAX_VALUE), channel(3, "France", 0), channel(4, "Sport", 2), channel(5, "Tunisie", 1)),
            { it.category }, { it.categoryRank.toLong() }, { false }
        )
        assertEquals(listOf("France" to 1, "Tunisie" to 1, "Sport" to 2, "Autres" to 1), catalog.categoryCounts)
    }

    /** Ni le numéro des chaînes, ni un favori, ni une mise à jour ne changent l'ordre envoyé par le serveur. */
    @Test
    fun lesChainesEtFilmsGardentLOrdreDuServeur(): Unit = runBlocking {
        val streams = """[{"num":30,"name":"A","stream_id":1,"category_id":"1"},{"num":5,"name":"B","stream_id":2,"category_id":"1"},{"num":5,"name":"C","stream_id":3,"category_id":"1"}]"""
        liveStreams = streams
        addXtream()
        assertEquals(listOf("A", "B", "C"), repository.allChannels.first().map { it.name })
        repository.toggleChannelFavorite(repository.allChannels.first()[2])
        liveStreams = streams.replaceFirst("[", """[{"num":99,"name":"Nouvelle","stream_id":4,"category_id":"1"},""")
        repository.refreshPlaylists(0)
        assertEquals(listOf("Nouvelle", "A", "B", "C"), repository.allChannels.first().map { it.name })

        val id = repository.allPlaylists.first().single().id
        val film = repository.allMovies.first().single()
        db.orientDao().replacePlaylistContent(id, emptyList(), listOf(film.copy(id = 0, title = "Nouveau", streamUrl = "n"), film.copy(id = 0)), emptyList())
        assertEquals(listOf("Nouveau", film.title), repository.allMovies.first().map { it.title })
    }

    @Test
    fun unLienM3uSuitLesBouquetsDuServeur(): Unit = runBlocking {
        repository.addPlaylist(identity, "M", PlaylistProtocol.M3U, "$base/get.php?username=ordre&password=p&type=m3u_plus", "", "", "")
        val catalog = com.example.ui.viewmodel.Catalog.of(repository.allChannels.first(), { it.category }, { it.categoryRank.toLong() }, { false })
        assertEquals(listOf("Sport", "Adultes", "Inconnu"), catalog.categoryCounts.map { it.first })
    }

    /** Un favori ne relit que les favoris ; le reste de la liste garde les mêmes objets en mémoire. */
    @Test
    fun unFavoriNeRelitPasToutLeCatalogue(): Unit = runBlocking {
        addXtream()
        val dao = db.orientDao()
        val before = dao.readChannels(null)
        repository.toggleChannelFavorite(before.items[1])
        val after = dao.readChannels(before)
        assertEquals(listOf(false, true, false), after.items.map { it.isFavorite })
        assertSame(before.items[0], after.items[0])
        assertSame(after, dao.readChannels(after))
        repository.toggleChannelFavorite(after.items[1])
        assertEquals(before.items, dao.readChannels(after).items)

        liveStreams = """[{"num":1,"name":"Seule","stream_id":10,"category_id":"1"}]"""
        repository.refreshPlaylists(0)
        assertEquals(listOf("Seule"), dao.readChannels(after).items.map { it.name })
    }

    @Test
    fun uneMiseAJourGardeFavorisEtReprise(): Unit = runBlocking {
        addXtream()
        val before = repository.allChannels.first()
        repository.toggleChannelFavorite(before[0])
        repository.updateMovieProgress(repository.allMovies.first().single().id, 60_000, 120_000, newView = true)
        repository.updateMovieProgress(repository.allMovies.first().single().id, 60_000, 120_000)
        repository.addSeriesView(repository.allSeries.first().single().id)
        repository.loadEpisodes(repository.allSeries.first().single())

        liveStreams = """[{"num":1,"name":"Sport 1 HD","stream_id":10,"category_id":"1"},{"num":2,"name":"Nouvelle","stream_id":99,"category_id":"1"}]"""
        repository.refreshPlaylists(0)

        val after = repository.allChannels.first()
        assertEquals(listOf("Sport 1 HD", "Nouvelle"), after.map { it.name })
        assertEquals(before[0].id, after[0].id)
        assertEquals(listOf(true, false), after.map { it.isFavorite })
        assertEquals(60_000L, repository.allMovies.first().single().resumePositionMs)
        assertEquals(1, repository.allMovies.first().single().watchCount)
        assertEquals(1, repository.allSeries.first().single().watchCount)
        assertEquals(2, repository.getEpisodes(repository.allSeries.first().single().id).size)
    }

    /** La mise à jour de l'application ne doit effacer ni playlist, ni favori, ni reprise. */
    @Test
    fun laBaseDeLAncienneVersionEstConservee(): Unit = runBlocking {
        addXtream()
        val movie = repository.allMovies.first().single().copy(isFavorite = true, resumePositionMs = 5, lastWatchedMillis = 9)
        val playlist = repository.allPlaylists.first().single()
        fun open() = Room.databaseBuilder(context, OrientDatabase::class.java, "ancienne.db").addMigrations(OrientDatabase.MIGRATION_2_3, OrientDatabase.MIGRATION_3_4, OrientDatabase.MIGRATION_4_5).build()
        open().apply { orientDao().insertPlaylist(playlist); orientDao().insertMovies(listOf(movie, movie.copy(id = 77, lastWatchedMillis = 0))); close() }
        SQLiteDatabase.openDatabase(context.getDatabasePath("ancienne.db").path, null, SQLiteDatabase.OPEN_READWRITE).use {
            for (table in listOf("vod_movies", "series", "live_channels")) {
                val sql = it.rawQuery("SELECT sql FROM sqlite_master WHERE name = '$table'", null).use { row -> row.moveToFirst(); row.getString(0) }
                val old = sql.replace(Regex(", `(watchCount|categoryRank|position)` INTEGER NOT NULL DEFAULT 0"), "")
                assertFalse("watchCount" in old || "categoryRank" in old || "`position`" in old)
                it.execSQL("ALTER TABLE $table RENAME TO copie")
                it.execSQL(old)
                val columns = it.rawQuery("SELECT * FROM $table", null).use { row -> row.columnNames.joinToString { name -> "`$name`" } }
                it.execSQL("INSERT INTO $table ($columns) SELECT $columns FROM copie")
                it.execSQL("DROP TABLE copie")
            }
            it.execSQL("DROP TABLE room_master_table")
            it.version = 2
        }
        val migrated = open()
        assertEquals(listOf(movie.copy(watchCount = 1), movie.copy(id = 77, lastWatchedMillis = 0)).sortedBy { it.id }, migrated.orientDao().observeAllMovies().first())
        // Relue à la prochaine synchronisation, pour connaître l'ordre des bouquets.
        assertEquals(playlist.copy(lastUpdatedMillis = 1), migrated.orientDao().observeAllPlaylists().first().single())
        migrated.close()
    }

    @Test
    fun supprimerUnePlaylistEffaceSonContenu(): Unit = runBlocking {
        addXtream()
        val series = repository.allSeries.first().single()
        repository.loadEpisodes(series)
        assertTrue(repository.deletePlaylist(identity, repository.allPlaylists.first().single()))
        assertTrue(repository.allChannels.first().isEmpty())
        assertTrue(repository.allMovies.first().isEmpty())
        assertTrue(repository.allSeries.first().isEmpty())
        assertTrue(repository.getEpisodes(series.id).isEmpty())
        assertTrue(repository.allPlaylists.first().isEmpty())
    }

    @Test
    fun unEchecEstSignale(): Unit = runBlocking {
        assertEquals("Échec de « Test » : Identifiants Xtream refusés", addXtream("faux"))
        assertEquals("Identifiants Xtream refusés", repository.allPlaylists.first().single().lastError)
    }

    @Test
    fun m3uRegroupeLesEpisodesEtChargeLeGuide(): Unit = runBlocking {
        assertEquals(
            "« M » : 2 chaînes, 1 films, 1 séries",
            repository.addPlaylist(identity, "M", PlaylistProtocol.M3U, "$base/liste.m3u", "", "", "")
        )
        val series = repository.allSeries.first().single()
        assertEquals("Ma Série", series.title)
        assertEquals(2, series.seasonsCount)
        assertEquals(listOf(1 to 1, 1 to 2, 2 to 1), repository.getEpisodes(series.id).map { it.seasonNumber to it.episodeNumber })

        val now = System.currentTimeMillis()
        val program = repository.observeEpg(now, now + 3_600_000).first().single()
        assertEquals("Journal & météo", program.title)
        assertTrue(program.epgKey.endsWith("|m|une.tn"))
    }

    @Test
    fun unLienM3uDesactivePasseEnXtream(): Unit = runBlocking {
        // Le serveur répond autre chose qu'une playlist sur get.php, mais son API Xtream fonctionne.
        // Pendant tout l'essai, la playlist reste « en cours » et aucune erreur n'est enregistrée.
        val errorsSeen = mutableListOf<String>()
        val watcher = launch(Dispatchers.IO) {
            repository.allPlaylists.collect { list -> errorsSeen += list.map { it.lastError }.filter { it.isNotEmpty() } }
        }
        val importing = async(Dispatchers.IO) { repository.importingIds.first { it.isNotEmpty() } }
        val link = " ${base.replace("http", "Http")}/get.php?username=u&password=p&type=m3u_plus "
        assertEquals(
            "« Playlist Xtream » : 3 chaînes, 1 films, 1 séries".substringAfter(" : "),
            repository.addPlaylist(identity, "", PlaylistProtocol.M3U, link, "", "", "").substringAfter(" : ")
        )
        assertEquals(1, importing.await().size)
        assertTrue(repository.importingIds.value.isEmpty())
        delay(300)
        watcher.cancel()
        assertEquals(emptyList<String>(), errorsSeen)
        val saved = repository.allPlaylists.first().single()
        assertEquals(listOf("XTREAM", base, "u", "p"), listOf(saved.protocol, saved.serverUrl, saved.username, saved.password))
    }

    @Test
    fun correctionDesLiens() {
        assertEquals("http://a.tv:80/x.m3u", IptvProtocolService.normalizeUrl(" a.tv:80/x.m3u\n"))
        assertEquals("https://A.tv/x", IptvProtocolService.normalizeUrl("Https://A.tv/x"))
        assertNull(IptvProtocolService.xtreamCredentials("http://a.tv/liste.m3u"))
    }

    @Test
    fun leReplayUtiliseLHeureDuServeur(): Unit = runBlocking {
        val playlist = PlaylistConfigEntity(id = 1, deviceMac = "", name = "", protocol = "XTREAM", serverUrl = base, username = "u", password = "p")
        val channel = LiveChannelEntity(channelNumber = 1, name = "Sport 1", category = "Sport", logoUrl = "", streamUrl = "", remoteId = "10")
        val program = IptvProtocolService.fetchXtreamCatchUp(playlist, channel).getOrThrow().single()
        assertEquals("Match", program.title)
        assertEquals("$base/timeshift/u/p/90/2026-12-20:21-00/10.ts", program.streamUrl)
    }

    @Test
    fun detectionDesContenusAdultes() {
        listOf("ADULTES", "XXX VIP", "For Adults", "+18", "18+ FR").forEach { assertTrue(it, IptvProtocolService.isAdultLabel(it)) }
        listOf("Sport", "FR 2018", "Canal 18", "Cinéma").forEach { assertFalse(it, IptvProtocolService.isAdultLabel(it)) }
    }

    @Test
    fun annuaireDesRadios() {
        val station = RadioService.parseStations(
            """[{"stationuuid":"a","name":" Mosaïque FM ","url_resolved":"https://r/x","tags":"pop,news","country":"Tunisia","codec":"MP3","bitrate":128},{"stationuuid":"b","url_resolved":""}]"""
        ).single()
        assertEquals("Mosaïque FM", station.name)
        assertEquals("MP3 • 128 kbps", station.quality)
    }

    private fun m3u() = """
        #EXTM3U url-tvg="$base/guide.xml.gz"
        #EXTINF:-1 tvg-id="Une.tn" group-title="Infos",La Une
        http://s/live/1.ts
        #EXTINF:-1 group-title="Films VIP",Canal Films
        http://s/live/2.m3u8
        #EXTINF:-1 group-title="Films",Un film (2019)
        http://s/movie/3.mp4
        #EXTINF:-1 group-title="Séries",Ma Série S01E01
        http://s/series/4.mkv
        #EXTINF:-1 group-title="Séries",Ma Série S01 E02
        http://s/series/5.mkv
        #EXTINF:-1 group-title="Séries",Ma Série S02E01
        http://s/series/6.mkv
    """.trimIndent()

    private fun xmltv(): String {
        val format = SimpleDateFormat("yyyyMMddHHmmss Z", Locale.ROOT).apply { timeZone = TimeZone.getTimeZone("Africa/Tunis") }
        val now = System.currentTimeMillis()
        fun programme(channel: String, from: Long, to: Long, title: String) =
            """<programme start="${format.format(Date(now + from))}" stop="${format.format(Date(now + to))}" channel="$channel"><title lang="fr">$title</title><desc>d</desc></programme>"""
        return """<?xml version="1.0" encoding="UTF-8"?><!DOCTYPE tv SYSTEM "xmltv.dtd"><tv><channel id="Une.tn"><display-name>U</display-name></channel>""" +
            programme("Une.tn", -600_000, 600_000, "Journal &amp; météo") +
            programme("Autre.tn", -600_000, 600_000, "Inconnu") +
            programme("Une.tn", 200 * 3_600_000L, 201 * 3_600_000L, "Trop loin") + "</tv>"
    }

    private fun gzip(text: String): ByteArray =
        ByteArrayOutputStream().also { out -> GZIPOutputStream(out).use { it.write(text.toByteArray()) } }.toByteArray()

    private fun catchUp(): String {
        fun b64(text: String) = Base64.encodeToString(text.toByteArray(), Base64.NO_WRAP)
        val start = System.currentTimeMillis() / 1000 - 86_400
        return """{"epg_listings":[
            {"title":"${b64("Match")}","description":"","start":"2026-12-20 21:00:00","start_timestamp":"$start","stop_timestamp":"${start + 5400}","has_archive":1},
            {"title":"${b64("Sans archive")}","description":"","start":"2026-12-20 23:00:00","start_timestamp":"${start + 5400}","stop_timestamp":"${start + 9000}","has_archive":0}]}"""
    }

    private companion object {
        const val LIVE = """[{"num":1,"name":"Sport 1","stream_id":10,"category_id":"1","tv_archive":1,"category_ids":[1]},
            {"num":2,"name":"Nuit","stream_id":"11","category_id":"2","stream_icon":null},
            {"num":3,"name":"Divers","stream_id":12,"category_id":"77"}]"""
        const val EPISODES = """{"episodes":{
            "1":[{"id":"900","episode_num":1,"title":"Pilote","container_extension":"mp4","season":1,"info":{"duration_secs":1800}}],
            "2":[{"id":"901","episode_num":"1","title":"Retour","season":2,"info":[]}]}}"""
    }
}
