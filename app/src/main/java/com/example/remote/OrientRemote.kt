package com.example.remote

import android.app.Instrumentation
import android.content.Context
import android.media.AudioManager
import android.view.KeyEvent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.core.i18n.AppText
import com.example.core.i18n.tr
import com.example.ui.player.NowPlaying
import com.example.ui.viewmodel.OrientNavTab
import com.example.ui.viewmodel.OrientViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import java.net.Inet4Address
import java.net.NetworkInterface
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock

/** Orient Remote : le téléphone commande cette app, tant qu'elle est à l'écran. */
class OrientRemote(private val context: Context, private val model: OrientViewModel) : RemoteTarget {
    val pairing = RemotePairing(context)
    private val server = RemoteServer(pairing, this)
    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val keys = ReentrantLock()
    private val keySender = Instrumentation()

    /** Adresse à mettre dans le QR code, ou null sans réseau. */
    var address by mutableStateOf<String?>(null)
        private set

    /** Au retour à l'écran. Aucun port n'est ouvert tant qu'aucun téléphone n'est connecté. */
    fun onStart() {
        if (pairing.phones.isNotEmpty()) server.start()
    }

    fun onStop() = server.stop()

    /** Prépare un nouveau QR code. */
    fun openPairing() {
        val ip = localAddress()
        address = if (ip != null && server.start()) "http://$ip:${server.port}/#${pairing.newCode()}" else null
    }

    fun closePairing() {
        pairing.cancelCode()
        pairing.refuse()
        address = null
        if (pairing.phones.isEmpty()) server.stop()
    }

    // --- Demandes du téléphone ---

    private val pageSource by lazy { context.assets.open("remote.html").bufferedReader().use { it.readText() } }

    override fun page(): String = pageSource.replace("__LANG__", AppText.language)

    override fun state(): JSONObject = onMain {
        val session = NowPlaying.session
        val volume = JSONObject().put("fixed", audio.isVolumeFixed)
            .put("level", audio.getStreamVolume(AudioManager.STREAM_MUSIC)).put("max", audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC))
        val state = JSONObject().put("volume", volume).put("screen", tr(model.currentTab.value.titleFr))
            .put("favorite", model.shownFavorite() ?: JSONObject.NULL)
        if (session != null) state.put(
            "playing", JSONObject().put("title", session.item.title).put("subtitle", session.item.subtitle)
                .put("live", session.item.isLiveChannel).put("running", session.player.isPlaying)
                .put("position", session.player.currentPosition.coerceAtLeast(0L)).put("duration", session.player.duration.coerceAtLeast(0L))
                .put("next", session.item.nextEpisode != null)
        )
        state
    }

    override fun favorites(): JSONArray = onMain {
        val list = JSONArray()
        fun add(type: String, id: Long, name: String, image: String) {
            if (list.length() < MAX_FAVORITES) list.put(JSONObject().put("type", type).put("id", id).put("name", name).put("image", image))
        }
        model.visibleChannels.value.filter { it.isFavorite }.forEach { add("channel", it.id, it.name, it.logoUrl) }
        model.movies.value.filter { it.isFavorite }.forEach { add("movie", it.id, it.title, it.posterUrl) }
        model.seriesList.value.filter { it.isFavorite }.forEach { add("series", it.id, it.title, it.posterUrl) }
        list
    }

    override fun command(command: JSONObject): Boolean {
        val action = command.optString("action")
        KEYS[action]?.let { return press(it) }
        return onMain {
            val player = NowPlaying.session?.player
            when (action) {
                "home" -> { clearScreen(); model.selectTab(OrientNavTab.HOME_HUB) }
                "menu" -> if (player == null) model.setShowQuickMenuModal(true) else return@onMain false
                "volume_up" -> return@onMain volume(AudioManager.ADJUST_RAISE)
                "volume_down" -> return@onMain volume(AudioManager.ADJUST_LOWER)
                "mute" -> return@onMain volume(AudioManager.ADJUST_TOGGLE_MUTE)
                "channel_up" -> model.remoteChannel(1)
                "channel_down" -> model.remoteChannel(-1)
                "play_pause" -> (player ?: return@onMain false).run { if (isPlaying) pause() else play() }
                "seek_by" -> (player ?: return@onMain false).run { seekTo((currentPosition + command.optLong("ms")).coerceIn(0L, duration.coerceAtLeast(0L))) }
                "seek_to" -> (player ?: return@onMain false).seekTo(command.optLong("ms").coerceAtLeast(0L))
                "next" -> (NowPlaying.session ?: return@onMain false).onNextEpisode()
                "favorite" -> model.toggleShownFavorite()
                "search" -> { clearScreen(); model.remoteSearch(command.optString("text").take(MAX_QUERY)) }
                "open" -> { clearScreen(); return@onMain model.remoteOpen(command.optString("type"), command.optLong("id")) }
                "unfavorite" -> return@onMain model.removeFavorite(command.optString("type"), command.optLong("id"))
                else -> return@onMain false
            }
            true
        }
    }

    /** Ferme les fenêtres et le lecteur, qui cacheraient la page demandée. */
    private fun clearScreen() {
        model.setShowQuickMenuModal(false)
        model.setShowMacActivationModal(false)
        model.setShowRemotePairing(false)
        val player = NowPlaying.session?.player ?: return
        model.savePlaybackProgressAndClose(player.currentPosition.coerceAtLeast(0L), player.duration.coerceAtLeast(0L))
    }

    private fun volume(direction: Int): Boolean {
        if (audio.isVolumeFixed) return false
        audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, if (android.os.Build.VERSION.SDK_INT < 23 && direction == AudioManager.ADJUST_TOGGLE_MUTE) AudioManager.ADJUST_LOWER else direction, AudioManager.FLAG_SHOW_UI)
        return true
    }

    /** Appuie comme la vraie télécommande : l'écran affiché réagit pareil, fenêtres et menus compris. */
    private fun press(code: Int): Boolean {
        // Une touche à la fois ; si l'app est occupée, les appuis en trop sont oubliés au lieu de s'accumuler.
        if (!keys.tryLock(KEY_WAIT_MS, TimeUnit.MILLISECONDS)) return false
        return try {
            keySender.sendKeyDownUpSync(code)
            true
        } catch (_: SecurityException) {
            false // une autre app est passée devant
        } finally {
            keys.unlock()
        }
    }

    private fun <T> onMain(block: () -> T): T = runBlocking(Dispatchers.Main) { block() }

    companion object {
        private const val MAX_FAVORITES = 300
        private const val MAX_QUERY = 80
        private const val KEY_WAIT_MS = 400L
        private val KEYS = mapOf(
            "up" to KeyEvent.KEYCODE_DPAD_UP, "down" to KeyEvent.KEYCODE_DPAD_DOWN, "left" to KeyEvent.KEYCODE_DPAD_LEFT,
            "right" to KeyEvent.KEYCODE_DPAD_RIGHT, "ok" to KeyEvent.KEYCODE_DPAD_CENTER, "back" to KeyEvent.KEYCODE_BACK
        )

        /** Adresse de l'appareil sur le réseau de la maison ; le Wi-Fi et le câble passent avant le reste. */
        fun localAddress(): String? = runCatching {
            NetworkInterface.getNetworkInterfaces().toList()
                .filter { it.isUp && !it.isLoopback && !it.isPointToPoint && !it.name.startsWith("rmnet") }
                .sortedBy { net -> listOf("wlan", "eth").indexOfFirst { net.name.startsWith(it) }.let { if (it < 0) 9 else it } }
                .flatMap { it.inetAddresses.toList() }
                .firstOrNull { it is Inet4Address && it.isSiteLocalAddress }?.hostAddress
        }.getOrNull()
    }
}
