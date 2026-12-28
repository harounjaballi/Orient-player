package com.example

import androidx.test.core.app.ApplicationProvider
import com.example.remote.RemotePairing
import com.example.remote.RemoteServer
import com.example.remote.RemoteServer.Companion.isLocal
import com.example.remote.RemoteTarget
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.Socket
import java.net.URL

/** Orient Remote : seul un téléphone qui a scanné le QR code peut commander la télévision. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RemoteTest {
    private val received = ArrayList<String>()
    private val pairing = RemotePairing(ApplicationProvider.getApplicationContext()).apply { forgetAll() }
    private val server = RemoteServer(pairing, object : RemoteTarget {
        override fun page() = "<html>é</html>"
        override fun state() = JSONObject().put("screen", "Accueil")
        override fun favorites() = JSONArray()
        override fun command(command: JSONObject) = received.add(command.getString("action"))
    })

    @Before fun ouvrir() = assertTrue(server.start())
    @After fun fermer() = server.stop()

    private fun ask(path: String, body: String? = null, key: String = ""): Pair<Int, String> {
        val connection = URL("http://127.0.0.1:${server.port}$path").openConnection() as HttpURLConnection
        if (key.isNotEmpty()) connection.setRequestProperty("X-Orient-Key", key)
        if (body != null) {
            connection.doOutput = true
            connection.outputStream.use { it.write(body.toByteArray()) }
        }
        val status = connection.responseCode
        return status to (if (status == 200) connection.inputStream else connection.errorStream)?.bufferedReader()?.readText().orEmpty()
    }

    @Test
    fun sansCleRienNestPermis() {
        assertEquals(200 to "<html>é</html>", ask("/"))
        assertEquals(401, ask("/state").first)
        assertEquals(401, ask("/favorites", key = "faux").first)
        assertEquals(401, ask("/command", """{"action":"ok"}""", "faux").first)
        assertEquals(403, ask("/pair", """{"code":"","name":"x"}""").first)
        assertEquals(emptyList<String>(), received)
    }

    @Test
    fun leQrCodeSertUneSeuleFois() {
        val body = JSONObject().put("code", pairing.newCode()).put("name", "iPhone").toString()
        val (status, answer) = ask("/pair", body)
        assertEquals(200, status)
        assertEquals(403, ask("/pair", body).first)
        val key = JSONObject(answer).getString("key")
        // Rien n'est permis avant l'accord donné sur la télévision.
        assertEquals(202, ask("/state", key = key).first)
        assertEquals(202, ask("/command", """{"action":"ok"}""", key).first)
        assertEquals(emptyList<String>(), received)
        val request = pairing.request!!
        assertEquals("iPhone" to JSONObject(answer).getInt("number"), request.phone.name to request.number)
        pairing.approve(request)
        assertEquals("Accueil", JSONObject(ask("/state", key = key).second).getString("screen"))
        assertEquals(200, ask("/command", """{"action":"ok"}""", key).first)
        assertEquals(listOf("ok"), received)
        assertEquals(400, ask("/command", "pas du json", key).first)
        assertEquals("La télévision ne garde pas la clé elle-même", false, pairing.phones.any { it.hash == key })
        pairing.forgetAll()
        assertEquals(401, ask("/state", key = key).first)
    }

    @Test
    fun unTelephoneRefuseNEntrePas() {
        val refused = pairing.ask(pairing.newCode(), "x")!!
        val shown = pairing.request!!
        pairing.refuse()
        assertEquals(401, ask("/state", key = refused.key).first)
        // Un appui en retard n'autorise ni l'ancienne demande, ni la suivante.
        val next = pairing.ask(pairing.newCode(), "y")!!
        pairing.approve(shown)
        assertEquals(202, ask("/state", key = next.key).first)
        pairing.approve(pairing.request!!)
        assertEquals(401, ask("/state", key = refused.key).first)
        assertEquals(200, ask("/state", key = next.key).first)
    }

    /** Un invité déjà connecté ne peut pas faire entrer un autre téléphone. */
    @Test
    fun unTelephoneNEnAutorisePasUnAutre() {
        val first = pairing.ask(pairing.newCode(), "x")!!
        pairing.approve(pairing.request!!)
        pairing.ask(pairing.newCode(), "y")
        assertEquals(200 to """{"done":false}""", ask("/command", """{"action":"ok"}""", first.key))
        assertEquals(emptyList<String>(), received)
        pairing.refuse()
        assertEquals(200 to """{"done":true}""", ask("/command", """{"action":"ok"}""", first.key))
    }

    @Test
    fun unCodePerimeEstRefuse() {
        val code = pairing.newCode(now = 0L)
        assertNull(pairing.ask(code, "x", now = 6 * 60_000L))
        assertNotNull(pairing.ask(code, "x", now = 60_000L))
        val annule = pairing.newCode()
        pairing.cancelCode()
        assertNull(pairing.ask(annule, "x"))
    }

    @Test
    fun uneDemandeEnormeEstRefusee() {
        Socket("127.0.0.1", server.port).use {
            it.getOutputStream().write("POST /pair HTTP/1.1\r\nContent-Length: 99999999\r\n\r\n".toByteArray())
            assertTrue(it.getInputStream().bufferedReader().readLine().contains(" 400 "))
        }
    }

    @Test
    fun seulLeReseauDeLaMaisonEstAccepte() {
        assertTrue(InetAddress.getByName("192.168.1.20").isLocal())
        assertTrue(InetAddress.getByName("10.0.0.4").isLocal())
        assertFalse(InetAddress.getByName("8.8.8.8").isLocal())
    }
}
