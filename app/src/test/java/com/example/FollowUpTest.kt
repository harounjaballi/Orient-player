package com.example

import com.example.core.CrashReport
import com.example.core.CrashReports
import com.example.core.Diagnostics
import com.example.core.Renewal
import com.example.data.local.DeviceEntity
import com.example.data.local.LiveChannelEntity
import com.example.data.local.PlaylistConfigEntity
import com.example.data.remote.IptvProtocolService
import com.example.ui.viewmodel.Catalog
import com.example.ui.viewmodel.CategoryLayout
import com.example.ui.viewmodel.withoutHidden
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.net.ServerSocket
import kotlin.concurrent.thread

/** Rapports de plantage, rappel d'abonnement, diagnostic et rangement des bouquets. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FollowUpTest {
    private val day = 86_400_000L
    private val now = 1_800_000_000_000L

    private fun device(days: Double, plan: String = "MONTH_12") = DeviceEntity(
        virtualMac = "m", installationId = "i", activationCode = "1", deviceKey = "k", clientName = "", deviceModel = "TV", deviceType = "tv",
        status = "ACTIVE", subscriptionPlan = plan, startDateMillis = 0L, expirationDateMillis = now + (days * day).toLong(), lastConnectionMillis = 0L, securityToken = ""
    )

    @Test
    fun rappelA7Puis3Puis1Jours() {
        assertNull(Renewal.of(device(7.5), now))
        val steps = listOf(7.0, 5.0, 3.0, 2.0, 1.0, 0.2).map { Renewal.of(device(it), now)!!.copy(key = Renewal.of(device(it), now)!!.key.substringAfter('/')) }
        assertEquals(listOf("7", "7", "3", "3", "1", "1"), steps.map { it.key })
        assertEquals(listOf(7, 5, 3, 2, 1, 1), steps.map { it.daysLeft })
        assertNull(Renewal.of(device(-0.1), now))
        assertNull(Renewal.of(device(2.0, "PERMANENT"), now))
        assertNull(Renewal.of(null, now))
        assertTrue(Renewal.of(device(2.0, "TRIAL"), now)!!.isTrial)
        val link = Renewal.whatsappLink("21620123456", "00:1A:79:00:00:01")
        assertTrue(link, link.startsWith("https://wa.me/21620123456?text=Bonjour%2C%20je") && link.endsWith("00%3A1A%3A79%3A00%3A00%3A01"))
    }

    @Test
    fun aucuneAdresseDansUnRapport() {
        val trace = """
            java.net.UnknownHostException: Unable to resolve host "iptv.secret-tv.com": No address
                at com.example.ui.player.Player.start(Player.kt:12)
            Caused by: java.lang.IllegalStateException: http://iptv.secret-tv.com:8080/live/jean/motdepasse/12.ts failed on 10.20.30.40:8080 path /live/jean/motdepasse/12.ts
        """.trimIndent()
        val clean = CrashReports.clean(trace)
        for (secret in listOf("secret-tv", "jean", "motdepasse", "10.20.30")) assertFalse(clean, clean.contains(secret))
        for (useful in listOf("java.net.UnknownHostException", "com.example.ui.player.Player.start(Player.kt:12)", "Caused by: java.lang.IllegalStateException")) assertTrue(clean, clean.contains(useful))
        val long = "java.lang.Error: a\n" + "\tat com.example.A.b(A.kt:1)\n".repeat(900) + "Caused by: java.lang.Error: racine\n\tat com.example.Z.z(Z.kt:9)"
        assertTrue(CrashReports.clean(long).run { length < 7_600 && contains("racine") })
    }

    @Test
    fun unRapportResteTantQuIlNEstPasRecu() = runBlocking {
        val reports = CrashReports(RuntimeEnvironment.getApplication())
        repeat(14) { reports.save(CrashReport("CRASH", "1.0.1", "Android 11", "erreur $it", now)) }
        reports.send { false }
        val received = mutableListOf<CrashReport>()
        reports.send { received += it; true }
        assertEquals(10, received.size)
        assertEquals("Android 11", received.first().android)
        reports.send { received += it; true }
        assertEquals(10, received.size)
    }

    @Test
    fun ordreEtBouquetsMasques() {
        val server = listOf("A", "B", "C", "D")
        assertEquals(server, CategoryLayout().arrange(server))
        // « B2 » est nouveau : il suit B, comme chez le fournisseur.
        assertEquals(listOf("C", "A", "B", "B2", "D"), CategoryLayout(listOf("C", "A", "B", "D", "Ancien")).arrange(listOf("A", "B", "B2", "C", "D")))
        val saved = CategoryLayout(listOf("X", "Y"), setOf("X")).with(listOf("B", "A"), setOf("A"), keepServerOrder = false)
        assertEquals(CategoryLayout(listOf("B", "A", "X", "Y"), setOf("X", "A")), saved)
        assertEquals(saved, CategoryLayout.parse(saved.toJson()))
        assertEquals(CategoryLayout(), CategoryLayout.parse("illisible"))

        val items = listOf("A1", "B1", "B2", "C1")
        fun catalog(layout: CategoryLayout) = Catalog.of(items, { it.take(1) }, { items.indexOf(it).toLong() }, { it == "B2" }, layout)
        val catalog = catalog(CategoryLayout(listOf("C", "A", "B"), setOf("B")))
        assertEquals(listOf("C" to 1, "A" to 1), catalog.categoryCounts)
        assertEquals(listOf("A1", "C1"), catalog.all)
        assertEquals(listOf("B2"), catalog.favorites)
        assertEquals(listOf("A" to 1, "B" to 2, "C" to 1), catalog.serverCategories)
        assertEquals("tout masquer ne vide pas la rubrique", items, catalog(CategoryLayout(hidden = setOf("A", "B", "C"))).all)
        assertEquals(listOf("A1", "B2", "C1"), items.withoutHidden(CategoryLayout(hidden = setOf("B")), { it.take(1) }, { it == "B2" }))
    }

    @Test
    fun mesuresDuDiagnostic() = runBlocking {
        val pages = mapOf(
            "/fichier" to (200 to ByteArray(2_000_000)),
            "/refus" to (403 to ByteArray(1)),
            "/player_api.php" to (200 to """{"user_info":{"auth":1,"status":"Active","active_cons":"1","max_connections":"2"}}""".toByteArray()),
            "/guide/player_api.php" to (200 to """{"epg_listings":[{"title":"TWF0Y2g=","description":"","start_timestamp":"1800000000","stop_timestamp":"1800003600"}]}""".toByteArray()),
            "/vieux/player_api.php" to (200 to """{"user_info":{"auth":1,"status":"Expired"}}""".toByteArray())
        )
        val server = ServerSocket(0)
        thread(isDaemon = true) {
            while (!server.isClosed) runCatching {
                server.accept().use { client ->
                    val input = client.getInputStream().bufferedReader()
                    val path = input.readLine().split(" ")[1].substringBefore("?")
                    while (input.readLine().isNotEmpty()) Unit
                    val (code, body) = pages.getValue(path)
                    client.getOutputStream().run {
                        write("HTTP/1.1 $code X\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n".toByteArray())
                        write(body)
                        flush()
                    }
                }
            }
        }
        try {
            val base = "http://127.0.0.1:${server.localPort}"
            assertTrue(Diagnostics.internetMillis("$base/refus")!! >= 0)
            assertNull(Diagnostics.internetMillis("http://127.0.0.1:1"))
            assertTrue(Diagnostics.megabits(listOf("$base/refus", "$base/fichier")) {}!! > 0)
            assertNull(Diagnostics.megabits(listOf("$base/refus")) {})
            fun playlist(url: String) = PlaylistConfigEntity(deviceMac = "", name = "P", protocol = "XTREAM", serverUrl = url, username = "u", password = "p")
            // Un lien M3U d'un serveur Xtream donne aussi le guide de ce serveur.
            val m3u = PlaylistConfigEntity(deviceMac = "", name = "P", protocol = "M3U", serverUrl = "$base/guide/get.php?username=u&password=p&type=m3u_plus")
            fun chaine(url: String) = LiveChannelEntity(playlistId = 1, channelNumber = 1, name = "C", category = "", logoUrl = "", streamUrl = url)
            assertEquals(listOf("Match"), IptvProtocolService.fetchGuide(m3u, chaine("$base/guide/u/p/12.ts")).map { it.title })
            assertEquals(0, IptvProtocolService.fetchGuide(m3u.copy(serverUrl = "$base/liste.m3u"), chaine("$base/12.ts")).size)
            val good = IptvProtocolService.check(playlist(base))
            assertEquals(listOf(1, 2, null), listOf(good.connections, good.maxConnections, good.error))
            assertEquals("Compte Xtream non actif : Expired", IptvProtocolService.check(playlist("$base/vieux")).error)
            assertEquals("Connexion refusée par le serveur", IptvProtocolService.check(playlist("http://127.0.0.1:1")).error)
        } finally {
            server.close()
        }
    }
}
