package com.example.remote

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.IOException
import java.io.InputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/** Ce que la télécommande peut demander à l'app. Appelé hors du fil principal. */
interface RemoteTarget {
    fun page(): String
    fun state(): JSONObject
    fun favorites(): JSONArray

    /** Faux si la commande est inconnue ou impossible maintenant. */
    fun command(command: JSONObject): Boolean
}

/**
 * Petit serveur web de la télévision, joint par le téléphone sur le même réseau.
 * Sans la clé reçue en scannant le QR code, seule la page vide est servie.
 */
class RemoteServer(private val pairing: RemotePairing, private val target: RemoteTarget) {
    private var socket: ServerSocket? = null
    private val workers = ThreadPoolExecutor(0, MAX_CONNECTIONS, 10, TimeUnit.SECONDS, SynchronousQueue())

    /** Port ouvert, ou 0 quand le serveur est arrêté. */
    val port: Int get() = socket?.localPort ?: 0

    @Synchronized
    fun start(): Boolean {
        if (socket != null) return true
        val opened = PORTS.firstNotNullOfOrNull { number ->
            val server = ServerSocket()
            try {
                server.reuseAddress = true
                server.bind(InetSocketAddress(number))
                server
            } catch (_: IOException) {
                server.close()
                null
            }
        } ?: return false
        socket = opened
        thread(name = "orient-remote", isDaemon = true) {
            while (!opened.isClosed) {
                val client = try { opened.accept() } catch (_: IOException) { continue }
                try {
                    workers.execute { client.use(::serve) }
                } catch (_: RejectedExecutionException) {
                    client.close()
                }
            }
        }
        return true
    }

    @Synchronized
    fun stop() {
        socket?.close()
        socket = null
    }

    private fun serve(client: Socket) = try {
        client.soTimeout = TIMEOUT_MS
        val request = if (client.inetAddress.isLocal()) Request.read(BufferedInputStream(client.getInputStream())) else null
        val response = if (request == null) Response(400) else answer(request)
        client.getOutputStream().apply { write(response.bytes()); flush() }
    } catch (_: IOException) {
        // Le téléphone est parti : rien à lui répondre.
    }

    private fun answer(request: Request): Response = try {
        when {
            request.method == "GET" && request.path == "/" -> Response(200, target.page(), "text/html")
            request.method == "POST" && request.path == "/pair" -> {
                val body = JSONObject(request.body)
                val reply = pairing.ask(body.optString("code"), body.optString("name"))
                if (reply == null) Response(403) else Response(200, JSONObject().put("key", reply.key).put("number", reply.number).toString())
            }
            // L'accord n'est pas encore donné sur la télévision.
            pairing.isWaiting(request.headers["x-orient-key"].orEmpty()) -> Response(202)
            // L'en-tête spécial empêche aussi un autre site ouvert sur le téléphone d'envoyer des commandes.
            !pairing.isAllowed(request.headers["x-orient-key"].orEmpty()) -> Response(401)
            request.method == "GET" && request.path == "/state" -> Response(200, target.state().toString())
            request.method == "GET" && request.path == "/favorites" -> Response(200, target.favorites().toString())
            // Un téléphone déjà connecté ne doit pas pouvoir répondre « Autoriser » à la place de la télévision.
            request.method == "POST" && request.path == "/command" && pairing.request != null -> Response(200, """{"done":false}""")
            request.method == "POST" && request.path == "/command" ->
                Response(200, JSONObject().put("done", target.command(JSONObject(request.body))).toString())
            else -> Response(404)
        }
    } catch (_: JSONException) {
        Response(400)
    }

    private class Request(val method: String, val path: String, val headers: Map<String, String>, val body: String) {
        companion object {
            fun read(input: InputStream): Request? {
                val first = input.line()?.split(' ') ?: return null
                if (first.size < 2) return null
                val headers = HashMap<String, String>()
                while (true) {
                    val line = input.line() ?: return null
                    if (line.isEmpty()) break
                    if (headers.size >= MAX_HEADERS) return null
                    headers[line.substringBefore(':').trim().lowercase()] = line.substringAfter(':', "").trim()
                }
                val length = headers["content-length"]?.toIntOrNull() ?: 0
                if (length !in 0..MAX_BODY) return null
                val body = ByteArray(length)
                var read = 0
                while (read < length) {
                    val count = input.read(body, read, length - read)
                    if (count < 0) return null
                    read += count
                }
                return Request(first[0], first[1].substringBefore('?'), headers, String(body, Charsets.UTF_8))
            }

            private fun InputStream.line(): String? {
                val text = StringBuilder()
                while (true) {
                    when (val char = read()) {
                        -1 -> return null
                        '\n'.code -> return text.toString().trimEnd('\r')
                        else -> if (text.length >= MAX_LINE) return null else text.append(char.toChar())
                    }
                }
            }
        }
    }

    private class Response(val status: Int, val body: String = "{}", val type: String = "application/json") {
        fun bytes(): ByteArray {
            val content = body.toByteArray(Charsets.UTF_8)
            val head = "HTTP/1.1 $status ${if (status < 300) "OK" else "Error"}\r\nContent-Type: $type; charset=utf-8\r\n" +
                "Content-Length: ${content.size}\r\nCache-Control: no-store\r\nReferrer-Policy: no-referrer\r\n" +
                "X-Content-Type-Options: nosniff\r\nX-Frame-Options: DENY\r\nConnection: close\r\n\r\n"
            return head.toByteArray(Charsets.US_ASCII) + content
        }
    }

    companion object {
        private val PORTS = 8710..8719
        private const val MAX_CONNECTIONS = 12
        private const val TIMEOUT_MS = 5_000
        private const val MAX_LINE = 4_096
        private const val MAX_HEADERS = 60
        private const val MAX_BODY = 8_192

        /** Le port n'est ouvert qu'au réseau de la maison, même si la box a une adresse publique. */
        internal fun InetAddress.isLocal() =
            isLoopbackAddress || isSiteLocalAddress || isLinkLocalAddress || (address.size == 16 && address[0].toInt() and 0xFE == 0xFC)
    }
}
