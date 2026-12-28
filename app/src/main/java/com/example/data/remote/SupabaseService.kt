package com.example.data.remote

import com.example.core.CrashReport
import com.example.core.OldDeviceCertificates
import com.example.core.i18n.tr
import com.example.BuildConfig
import com.example.core.security.DeviceIdentity
import com.example.data.local.PlaylistConfigEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/** Message envoyé par l'administrateur depuis le panel. */
data class AdminNotice(val id: Long, val title: String, val body: String)

/** Réponse du panel : notifications non lues, et numéro WhatsApp pour le renouvellement (vide : aucun). */
data class AdminInbox(val notices: List<AdminNotice>, val whatsapp: String)

data class CloudPlaylist(
    val id: String,
    val name: String,
    val protocol: String,
    val serverUrl: String,
    val username: String,
    val password: String,
    val stalkerMac: String
)

data class CloudDeviceState(
    val status: String,
    val plan: String,
    val expiresAtMillis: Long,
    val clientName: String,
    /** null quand l'appareil n'est pas actif : le serveur ne transmet alors aucune playlist. */
    val playlists: List<CloudPlaylist>?
)

sealed interface CloudSyncResult {
    data class Success(val state: CloudDeviceState) : CloudSyncResult
    data object MacConflict : CloudSyncResult
    data class Failure(val message: String) : CloudSyncResult
}

/**
 * Accès au serveur par les fonctions device_* de supabase/schema.sql. L'app n'accède à aucune table :
 * elle prouve son identité avec la MAC et un secret propre à l'installation.
 */
object SupabaseService {
    private val httpClient = OldDeviceCertificates.applyTo(OkHttpClient.Builder())
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val supabaseUrl: String
        get() = BuildConfig.SUPABASE_URL.trim().trimEnd('/')

    private val supabaseAnonKey: String
        get() = BuildConfig.SUPABASE_ANON_KEY.trim()

    fun isConfigured(): Boolean {
        return supabaseUrl.startsWith("https://") &&
            !supabaseUrl.contains("your-project-id") &&
            supabaseAnonKey.length > 20 &&
            supabaseAnonKey != "your-supabase-anon-key"
    }

    suspend fun syncDevice(identity: DeviceIdentity): CloudSyncResult {
        val response = callFunction(
            "device_sync",
            deviceParams(identity)
                .put("p_code", identity.activationCode)
                .put("p_key", identity.deviceKey)
                .put("p_model", identity.deviceModel)
                .put("p_type", identity.deviceType)
        ) ?: return CloudSyncResult.Failure("Serveur injoignable")

        if (!response.optBoolean("ok")) {
            val error = response.optString("error")
            return if (error == "mac_conflict") CloudSyncResult.MacConflict
            else CloudSyncResult.Failure(tr("Réponse du serveur : %1", error))
        }
        val device = response.optJSONObject("device") ?: return CloudSyncResult.Failure("Réponse du serveur illisible")
        val playlists = response.optJSONArray("playlists")?.let { array ->
            (0 until array.length()).map { index ->
                val item = array.getJSONObject(index)
                CloudPlaylist(
                    id = item.getString("id"),
                    name = item.optString("name"),
                    protocol = item.optString("protocol"),
                    serverUrl = item.optString("server_url"),
                    username = item.optString("username"),
                    password = item.optString("password"),
                    stalkerMac = item.optString("stalker_mac")
                )
            }
        }
        return CloudSyncResult.Success(
            CloudDeviceState(
                status = device.optString("status", "PENDING"),
                plan = device.optString("plan"),
                expiresAtMillis = device.optLong("expires_at_ms"),
                clientName = device.optString("client_name"),
                playlists = playlists
            )
        )
    }

    /** Renvoie l'identifiant de la playlist créée sur le serveur, ou null en cas d'échec. */
    suspend fun savePlaylist(identity: DeviceIdentity, playlist: PlaylistConfigEntity): String? {
        val response = callFunction(
            "device_save_playlist",
            deviceParams(identity)
                .put("p_name", playlist.name)
                .put("p_protocol", playlist.protocol)
                .put("p_server_url", playlist.serverUrl)
                .put("p_username", playlist.username)
                .put("p_password", playlist.password)
                .put("p_stalker_mac", playlist.stalkerMac)
        )
        return response?.takeIf { it.optBoolean("ok") }?.optString("id")?.takeIf { it.isNotEmpty() }
    }

    suspend fun deletePlaylist(identity: DeviceIdentity, cloudId: String): Boolean =
        callFunction("device_delete_playlist", deviceParams(identity).put("p_id", cloudId))?.optBoolean("ok") == true

    /** Notifications du panel que cet appareil n'a pas encore fermées. Null : pas de réponse. */
    suspend fun inbox(identity: DeviceIdentity): AdminInbox? {
        val answer = callFunction("device_notices", deviceParams(identity)) ?: return null
        val list = answer.optJSONArray("notices") ?: return null
        return AdminInbox(
            (0 until list.length()).map { list.getJSONObject(it).run { AdminNotice(getLong("id"), optString("title"), optString("body")) } },
            answer.optString("whatsapp")
        )
    }

    /** Vrai aussi quand le serveur refuse le contenu : le renvoyer ne servirait à rien. */
    suspend fun sendCrash(identity: DeviceIdentity, report: CrashReport): Boolean {
        val answer = callFunction(
            "device_crash",
            deviceParams(identity).put("p_kind", report.kind).put("p_version", report.version).put("p_android", report.android)
                .put("p_trace", report.trace).put("p_at_ms", report.atMillis)
        ) ?: return false
        return answer.optBoolean("ok") || answer.optString("error") == "invalid_request"
    }

    /** Temps de réponse du serveur Orient Player, ou null s'il ne répond pas. */
    suspend fun responseMillis(identity: DeviceIdentity): Long? {
        if (!isConfigured()) return null
        val start = System.nanoTime()
        return callFunction("device_notices", deviceParams(identity))?.let { (System.nanoTime() - start) / 1_000_000 }
    }

    suspend fun noticeRead(identity: DeviceIdentity, id: Long): Boolean =
        callFunction("device_notice_read", deviceParams(identity).put("p_id", id))?.optBoolean("ok") == true

    private fun deviceParams(identity: DeviceIdentity) = JSONObject()
        .put("p_mac", identity.virtualMac)
        .put("p_secret", identity.installationId)

    private suspend fun callFunction(name: String, params: JSONObject): JSONObject? = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url("$supabaseUrl/rest/v1/rpc/$name")
                .header("apikey", supabaseAnonKey)
                .header("Authorization", "Bearer $supabaseAnonKey")
                .post(params.toString().toRequestBody(jsonMediaType))
                .build()
            httpClient.newCall(request).execute().use { response ->
                if (response.isSuccessful) JSONObject(response.body?.string() ?: "{}") else null
            }
        } catch (_: Exception) {
            null
        }
    }
}
