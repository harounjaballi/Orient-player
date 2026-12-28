package com.example.core

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import androidx.annotation.RequiresApi
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

/** [kind] : CRASH (application), NATIVE (lecteur vidéo ou système) ou ANR (application bloquée). */
data class CrashReport(val kind: String, val version: String, val android: String, val trace: String, val atMillis: Long)

/**
 * Garde chaque plantage sur l'appareil, puis l'envoie au panel à l'ouverture suivante.
 * Aucune adresse de serveur, aucun identifiant ni mot de passe ne part avec le rapport.
 */
class CrashReports(private val context: Context) {
    private val folder = File(context.filesDir, "crashes")
    private val prefs = context.getSharedPreferences("orient_crashes", Context.MODE_PRIVATE)

    /** À appeler au démarrage. L'arrêt normal d'Android a toujours lieu ensuite. */
    fun install() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { save(CrashReport("CRASH", BuildConfig.VERSION_NAME, ANDROID, clean(error.stackTraceToString()), System.currentTimeMillis())) }
            previous?.uncaughtException(thread, error)
        }
    }

    fun save(report: CrashReport) {
        folder.mkdirs()
        // Un plantage en boucle ne doit pas remplir l'appareil.
        if (folder.list().orEmpty().size >= MAX_KEPT) return
        val json = JSONObject().put("kind", report.kind).put("version", report.version).put("android", report.android)
            .put("trace", report.trace).put("at", report.atMillis)
        File(folder, "${System.nanoTime()}.json").writeText(json.toString())
    }

    /** [upload] renvoie vrai quand le serveur a reçu le rapport ; sinon il est gardé pour la prochaine fois. */
    suspend fun send(upload: suspend (CrashReport) -> Boolean) = withContext(Dispatchers.IO) {
        runCatching { collectSystemExits() }
        for (file in folder.listFiles().orEmpty().sortedBy { it.lastModified() }) {
            val report = runCatching {
                JSONObject(file.readText()).run { CrashReport(getString("kind"), getString("version"), getString("android"), getString("trace"), getLong("at")) }
            }.getOrNull()
            if (report != null && !upload(report)) break
            file.delete()
        }
    }

    /** Android 11 et plus : le système garde aussi les plantages que l'application ne peut pas voir elle-même. */
    private fun collectSystemExits() {
        if (Build.VERSION.SDK_INT < 30) return
        val since = prefs.getLong(KEY_SEEN, 0L)
        val version = prefs.getString(KEY_VERSION, null)
        prefs.edit().putLong(KEY_SEEN, System.currentTimeMillis()).putString(KEY_VERSION, BuildConfig.VERSION_NAME).apply()
        // Première ouverture avec les rapports : l'historique vient d'une version inconnue.
        if (version != null) readExits(since).forEach { (kind, trace, at) -> save(CrashReport(kind, version, ANDROID, clean(trace), at)) }
    }

    @RequiresApi(30)
    private fun readExits(since: Long): List<Triple<String, String, Long>> {
        val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        return manager.getHistoricalProcessExitReasons(context.packageName, 0, MAX_KEPT)
            .filter { it.timestamp > since && it.processName == context.packageName }
            .mapNotNull { exit ->
                val file = runCatching { exit.traceInputStream?.use { it.readBytes() } }.getOrNull()?.toString(Charsets.ISO_8859_1).orEmpty()
                when (exit.reason) {
                    ApplicationExitInfo.REASON_CRASH_NATIVE -> {
                        // Le détail est dans un format propre à Android : on y lit les bibliothèques en cause.
                        val libraries = Regex("lib[\\w.+-]+\\.so").findAll(file).map { it.value }.distinct().take(12).joinToString("\n")
                        Triple("NATIVE", "${exit.description ?: "signal ${exit.status}"}\n$libraries".trim(), exit.timestamp)
                    }
                    ApplicationExitInfo.REASON_ANR -> {
                        val main = file.substringAfter("\"main\" prio", "").substringBefore("\n\n")
                        Triple("ANR", "${exit.description ?: "ANR"}\n$main".trim(), exit.timestamp)
                    }
                    else -> null
                }
            }
    }

    companion object {
        private const val MAX_KEPT = 10
        private const val MAX_TRACE = 7_500
        private const val KEY_SEEN = "exits_seen_until"
        private const val KEY_VERSION = "last_version"
        private val ANDROID = "Android ${Build.VERSION.RELEASE}"
        private val address = Regex("""\b[a-zA-Z][a-zA-Z0-9+.-]*://\S+""")
        private val ip = Regex("""\b\d{1,3}(?:\.\d{1,3}){3}(?::\d+)?\b""")
        private val host = Regex("""(?<![\w.$])[\w-]+(?:\.[\w-]+)+(?::\d+)?(?:/\S*)?""")
        private val path = Regex("""/(?:live|movie|series|storage)/\S+""")
        private val codeNames = listOf("java.", "javax.", "kotlin.", "kotlinx.", "android.", "androidx.", "com.android.", "com.example.", "com.aistudio.", "org.videolan.", "org.json.", "okhttp3.", "okio.", "coil.", "dalvik.", "libcore.", "sun.")

        /** Retire toute adresse de serveur, avec les identifiants qu'elle contient, et limite la longueur. */
        internal fun clean(trace: String): String {
            val safe = trace.lineSequence().joinToString("\n") { line ->
                // Une ligne « at … » ne contient que des noms de code.
                if (line.trimStart().startsWith("at ")) line
                else line.replace(address, "[adresse]").replace(ip, "[adresse]").replace(path, "[adresse]").replace(host) { found ->
                    if (codeNames.any { found.value.startsWith(it) } || Regex("""[\d.]+|.*\.(?:kt|java|so)(?::\d+)?""").matches(found.value)) found.value else "[adresse]"
                }
            }
            if (safe.length <= MAX_TRACE) return safe
            val cause = safe.lastIndexOf("\nCaused by: ")
            if (cause < MAX_TRACE / 2) return safe.take(MAX_TRACE)
            return safe.take(MAX_TRACE / 2) + "\n…" + safe.substring(cause).take(MAX_TRACE / 2)
        }
    }
}
