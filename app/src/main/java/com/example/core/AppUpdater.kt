package com.example.core

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

/** Où en est la mise à jour. [build] est le numéro de la version proposée. */
sealed interface UpdateState {
    data object None : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data object CheckFailed : UpdateState
    data class Available(val build: Int) : UpdateState
    data class Downloading(val build: Int, val percent: Int) : UpdateState
    /** Android demande d'autoriser Orient Player à installer des applications. */
    data class NeedsPermission(val build: Int) : UpdateState
    data class Ready(val build: Int) : UpdateState
    data class Failed(val build: Int) : UpdateState
}

/**
 * Cherche la dernière version publiée sur GitHub, la télécharge et la confie à l'installateur d'Android.
 * Android refuse lui-même un fichier qui n'est pas signé avec la même clé que l'application installée.
 */
class AppUpdater(private val context: Context, private val releases: String = RELEASES) {
    private val _state = MutableStateFlow<UpdateState>(UpdateState.None)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    private val folder: File
        // Avant Android 7, l'installateur ne lit que les fichiers ouverts à tous.
        get() = File(if (Build.VERSION.SDK_INT < 24) context.externalCacheDir ?: context.cacheDir else context.cacheDir, "updates")

    private val client by lazy {
        OldDeviceCertificates.applyTo(OkHttpClient.Builder()).connectTimeout(15, TimeUnit.SECONDS).readTimeout(30, TimeUnit.SECONDS).build()
    }

    /** Pour le diagnostic, sans rien proposer à l'écran. Null si GitHub n'a pas répondu. */
    suspend fun hasNewer(): Boolean? = withContext(Dispatchers.IO) {
        try { latestBuild()?.let { it > BuildConfig.VERSION_CODE } } catch (_: IOException) { null }
    }

    /** Avec [announce], dit aussi qu'il n'y a rien de nouveau : l'utilisateur vient de le demander. Faux si GitHub n'a pas répondu. */
    suspend fun check(announce: Boolean): Boolean {
        val before = _state.value
        if (before is UpdateState.Downloading || before is UpdateState.Checking) return true
        if (announce) _state.value = UpdateState.Checking
        val latest = withContext(Dispatchers.IO) {
            try { latestBuild() } catch (_: IOException) { null }
        }
        _state.value = when {
            latest == null -> if (announce) UpdateState.CheckFailed else before
            latest > BuildConfig.VERSION_CODE -> if (before.isAbout(latest)) before else UpdateState.Available(latest)
            else -> {
                withContext(Dispatchers.IO) { folder.deleteRecursively() } // fichiers des mises à jour déjà installées
                if (announce) UpdateState.UpToDate else UpdateState.None
            }
        }
        return latest != null
    }

    private fun UpdateState.isAbout(build: Int) =
        this is UpdateState.Ready && this.build == build || this is UpdateState.NeedsPermission && this.build == build

    /** L'adresse « latest » de GitHub renvoie vers …/tag/v1.0.<numéro>. */
    private fun latestBuild(): Int? {
        val request = Request.Builder().url("$releases/latest").head().build()
        return client.newBuilder().followRedirects(false).build().newCall(request).execute().use { buildOf(it.header("Location").orEmpty()) }
    }

    suspend fun download(build: Int) {
        if (_state.value is UpdateState.Downloading) return
        _state.value = UpdateState.Downloading(build, 0)
        val done = withContext(Dispatchers.IO) {
            try {
                isComplete(build) || fetch(build)
            } catch (_: IOException) {
                false
            }
        }
        if (done) install(build) else _state.value = UpdateState.Failed(build)
    }

    private fun file(build: Int) = File(folder, "OrientPlayer-$build.apk")

    private suspend fun fetch(build: Int): Boolean {
        folder.deleteRecursively()
        folder.mkdirs()
        val part = File(folder, "download.part")
        client.newCall(Request.Builder().url("$releases/download/v1.0.$build/OrientPlayer.apk").build()).execute().use { response ->
            val body = response.body
            if (!response.isSuccessful || body == null) return false
            val total = body.contentLength()
            var read = 0L
            body.byteStream().use { input ->
                part.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        coroutineContext.ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        output.write(buffer, 0, count)
                        read += count
                        if (total > 0) _state.value = UpdateState.Downloading(build, (read * 100 / total).toInt())
                    }
                }
            }
            if (total > 0 && read != total) return false
        }
        return part.renameTo(file(build)) && isComplete(build)
    }

    /** Le fichier est bien Orient Player, entier et dans la version attendue. */
    private fun isComplete(build: Int): Boolean {
        val file = file(build)
        if (!file.exists()) return false
        val info = context.packageManager.getPackageArchiveInfo(file.path, 0) ?: return false
        @Suppress("DEPRECATION")
        return info.packageName == context.packageName && info.versionCode == build
    }

    @SuppressLint("SetWorldReadable")
    fun install(build: Int) {
        if (Build.VERSION.SDK_INT >= 26 && !context.packageManager.canRequestPackageInstalls()) {
            _state.value = UpdateState.NeedsPermission(build)
            return
        }
        _state.value = UpdateState.Ready(build)
        val file = file(build)
        val uri = if (Build.VERSION.SDK_INT >= 24) FileProvider.getUriForFile(context, "${context.packageName}.updates", file)
        else Uri.fromFile(file.apply { setReadable(true, false) })
        open(
            Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ) || run { _state.value = UpdateState.Failed(build); false }
    }

    /** Ouvre la page d'Android où l'on autorise l'installation. Certaines télés n'ont que la page générale. */
    fun openPermissionSettings() {
        if (Build.VERSION.SDK_INT < 26) return
        open(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))) ||
            open(Intent(Settings.ACTION_SECURITY_SETTINGS)) || open(Intent(Settings.ACTION_SETTINGS))
    }

    /** Retour à l'écran après les réglages : l'installation continue toute seule. */
    fun onReturn() {
        val state = _state.value
        if (Build.VERSION.SDK_INT >= 26 && state is UpdateState.NeedsPermission && context.packageManager.canRequestPackageInstalls()) install(state.build)
    }

    fun dismiss() {
        if (_state.value !is UpdateState.Downloading) _state.value = UpdateState.None
    }

    private fun open(intent: Intent): Boolean = try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }

    companion object {
        const val RELEASES = "https://github.com/harounjaballi/Orient-player/releases"

        /** Seules les versions publiées se mettent à jour, pas celles compilées pour un essai. */
        val isEnabled: Boolean get() = !BuildConfig.DEBUG && BuildConfig.VERSION_CODE > 1

        internal fun buildOf(location: String): Int? = Regex("/tag/v1\\.0\\.(\\d+)$").find(location)?.groupValues?.get(1)?.toIntOrNull()
    }
}
