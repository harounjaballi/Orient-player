package com.example.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Mesures de la page de diagnostic. Null : pas de réponse. */
object Diagnostics {
    private const val SPEED_MS = 7_000L
    private const val SMALLEST_SAMPLE = 200_000L
    private const val PING = "https://www.gstatic.com/generate_204"
    private val SPEED_FILES = listOf(
        "https://speed.cloudflare.com/__down?bytes=50000000",
        // Si le premier site refuse : notre propre fichier d'installation.
        "https://github.com/harounjaballi/Orient-player/releases/latest/download/OrientPlayer.apk"
    )

    private val client by lazy {
        OldDeviceCertificates.applyTo(OkHttpClient.Builder())
            .connectTimeout(8, TimeUnit.SECONDS).readTimeout(8, TimeUnit.SECONDS).callTimeout(20, TimeUnit.SECONDS).build()
    }

    /** Temps de réponse d'Internet en millisecondes, une fois la connexion ouverte. */
    suspend fun internetMillis(address: String = PING): Long? = withContext(Dispatchers.IO) {
        try {
            var best = Long.MAX_VALUE
            repeat(3) {
                val start = System.nanoTime()
                client.newCall(Request.Builder().url(address).build()).execute().close()
                best = minOf(best, (System.nanoTime() - start) / 1_000_000)
            }
            best
        } catch (_: IOException) {
            null
        }
    }

    /** Débit en mégabits par seconde, mesuré pendant quelques secondes. [onProgress] reçoit le débit provisoire. */
    suspend fun megabits(files: List<String> = SPEED_FILES, onProgress: (Double) -> Unit): Double? = withContext(Dispatchers.IO) {
        files.firstNotNullOfOrNull { file ->
            try {
                client.newCall(Request.Builder().url(file).build()).execute().use { response ->
                    val body = response.body
                    if (!response.isSuccessful || body == null) return@use null
                    val input = body.byteStream()
                    val buffer = ByteArray(64 * 1024)
                    val start = System.nanoTime()
                    var total = 0L
                    var shownAt = 0L
                    fun millis() = (System.nanoTime() - start) / 1_000_000
                    fun rate() = total * 8 / 1_000.0 / millis().coerceAtLeast(1)
                    while (millis() < SPEED_MS) {
                        ensureActive()
                        val read = input.read(buffer)
                        if (read < 0) break
                        total += read
                        if (millis() - shownAt > 400) {
                            shownAt = millis()
                            onProgress(rate())
                        }
                    }
                    if (total < SMALLEST_SAMPLE) null else rate()
                }
            } catch (_: IOException) {
                null
            }
        }
    }
}
