package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.core.AppUpdater
import com.example.core.UpdateState
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.ServerSocket
import kotlin.concurrent.thread

/** Mise à jour depuis l'app, avec un faux GitHub. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppUpdaterTest {
    private fun avecServeur(version: Int, test: suspend (AppUpdater) -> Unit) = ServerSocket(0).use { server ->
        thread(isDaemon = true) {
            runCatching {
                while (true) server.accept().use { client ->
                    val request = client.getInputStream().bufferedReader().readLine().orEmpty()
                    val answer = if ("/latest" in request) "HTTP/1.1 302 Found\r\nLocation: http://x/releases/tag/v1.0.$version\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
                    else "HTTP/1.1 200 OK\r\nContent-Length: 4\r\nConnection: close\r\n\r\nfaux"
                    client.getOutputStream().write(answer.toByteArray())
                }
            }
        }
        runBlocking { test(AppUpdater(ApplicationProvider.getApplicationContext<Context>(), "http://127.0.0.1:${server.localPort}")) }
    }

    @Test
    fun uneNouvelleVersionEstProposee() = avecServeur(BuildConfig.VERSION_CODE + 1) { updater ->
        updater.check(announce = false)
        assertEquals(UpdateState.Available(BuildConfig.VERSION_CODE + 1), updater.state.value)
        // Un fichier qui n'est pas Orient Player n'est jamais installé.
        updater.download(BuildConfig.VERSION_CODE + 1)
        assertEquals(UpdateState.Failed(BuildConfig.VERSION_CODE + 1), updater.state.value)
    }

    @Test
    fun laMemeVersionNEstPasProposee() = avecServeur(BuildConfig.VERSION_CODE) { updater ->
        updater.check(announce = false)
        assertEquals(UpdateState.None, updater.state.value)
        updater.check(announce = true)
        assertEquals(UpdateState.UpToDate, updater.state.value)
    }

    @Test
    fun sansInternetRienNeSAffiche() = runBlocking {
        val updater = AppUpdater(ApplicationProvider.getApplicationContext<Context>(), "http://127.0.0.1:1")
        assertEquals(false, updater.check(announce = false))
        assertEquals(UpdateState.None, updater.state.value)
        updater.check(announce = true)
        assertEquals(UpdateState.CheckFailed, updater.state.value)
    }

    @Test
    fun numeroDeVersion() {
        assertEquals(108, AppUpdater.buildOf("https://github.com/harounjaballi/Orient-player/releases/tag/v1.0.108"))
        assertNull(AppUpdater.buildOf("https://github.com/login"))
    }
}
