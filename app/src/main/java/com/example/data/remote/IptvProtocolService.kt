package com.example.data.remote

import android.util.JsonReader
import android.util.JsonToken
import com.example.data.local.LiveChannelEntity
import com.example.data.local.VodMovieEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.Reader
import java.util.concurrent.TimeUnit

data class ParsedPlaylistData(
    val channels: List<LiveChannelEntity>,
    val movies: List<VodMovieEntity>,
    val seriesCount: Int,
    val serverMessage: String
)

object IptvProtocolService {
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    /**
     * Parses M3U / M3U8 content line by line (downloaded from URL or imported from a local file),
     * without any limit on the number of channels or movies.
     */
    fun parseM3uContent(
        rawLines: Sequence<String>,
        playlistId: Long,
        startingChannelNumber: Int = 100
    ): ParsedPlaylistData {
        val lines = rawLines.map { it.trim() }.filter { it.isNotEmpty() }
        val channels = mutableListOf<LiveChannelEntity>()
        val movies = mutableListOf<VodMovieEntity>()
        var seriesCount = 0

        var currentName = "Chaîne IPTV"
        var currentGroup = "Général"
        var currentLogo = "https://images.unsplash.com/photo-1508098682722-e99c43a406b2?w=300&q=80"
        var currentEpgId = ""
        var currentCatchUp = false
        var currentCatchUpDays = 0
        var channelNum = startingChannelNumber

        val episodePattern = Regex("s\\d{1,2}\\s*e\\d{1,2}", RegexOption.IGNORE_CASE)

        for (line in lines) {
            if (line.startsWith("#EXTINF:", ignoreCase = true)) {
                currentName = line.substringAfterLast(",", "Chaîne Direct").trim()
                currentGroup = extractAttribute(line, "group-title").ifBlank { "Bouquet M3U" }
                currentLogo = extractAttribute(line, "tvg-logo").ifBlank {
                    "https://images.unsplash.com/photo-1518709268805-4e9042af9f23?w=300&q=80"
                }
                currentEpgId = extractAttribute(line, "tvg-id")
                val catchupAttr = extractAttribute(line, "catchup")
                val catchupDaysAttr = extractAttribute(line, "catchup-days").toIntOrNull() ?: 0
                currentCatchUp = catchupAttr.isNotBlank() || catchupDaysAttr > 0
                currentCatchUpDays = if (catchupDaysAttr > 0) catchupDaysAttr else if (currentCatchUp) 3 else 0
            } else if (!line.startsWith("#") && (line.startsWith("http://") || line.startsWith("https://") || line.startsWith("rtmp://"))) {
                val lowerUrl = line.lowercase()
                val lowerGroup = currentGroup.lowercase()
                val isSeries = episodePattern.containsMatchIn(currentName) ||
                    lowerGroup.contains("serie") || lowerGroup.contains("série")
                val isMovie = (!isSeries) && (
                    lowerUrl.endsWith(".mp4") || lowerUrl.endsWith(".mkv") ||
                        lowerGroup.contains("vod") || lowerGroup.contains("movie") || lowerGroup.contains("film")
                    )

                if (isSeries) {
                    seriesCount++
                } else if (isMovie) {
                    movies.add(
                        VodMovieEntity(
                            playlistId = playlistId,
                            title = currentName,
                            category = currentGroup,
                            posterUrl = currentLogo,
                            backdropUrl = currentLogo,
                            streamUrl = line,
                            year = 2025,
                            genre = currentGroup,
                            rating = 8.0,
                            durationMinutes = 110,
                            director = "Catalogue M3U",
                            cast = "VOD Stream",
                            description = "Film importé depuis la playlist M3U ($currentGroup)."
                        )
                    )
                } else {
                    val format = when {
                        lowerUrl.contains(".m3u8") -> "HLS"
                        lowerUrl.contains(".ts") -> "MPEG-TS"
                        else -> "HLS"
                    }
                    channels.add(
                        LiveChannelEntity(
                            playlistId = playlistId,
                            channelNumber = channelNum++,
                            name = currentName,
                            category = currentGroup,
                            logoUrl = currentLogo,
                            streamUrl = line,
                            streamFormat = format,
                            epgChannelId = currentEpgId,
                            currentProgramTitle = "Direct : $currentName",
                            currentProgramDesc = "Flux en direct ($format) • Catégorie $currentGroup",
                            currentProgramStart = "21:00",
                            currentProgramEnd = "23:00",
                            currentProgramProgress = 0.5f,
                            nextProgramTitle = "Programme Suivant",
                            nextProgramTime = "23:00 - 00:30",
                            hasCatchUp = currentCatchUp,
                            catchUpDays = currentCatchUpDays,
                            isAdult = lowerGroup.contains("adult") || lowerGroup.contains("+18") || lowerGroup.contains("xxx")
                        )
                    )
                }
            }
        }

        return ParsedPlaylistData(
            channels = channels,
            movies = movies,
            seriesCount = seriesCount,
            serverMessage = "M3U analysé : ${channels.size} chaînes, ${movies.size} films, $seriesCount épisodes"
        )
    }

    suspend fun fetchAndParseM3uUrl(url: String, playlistId: Long): Result<ParsedPlaylistData> =
        withContext(Dispatchers.IO) {
            try {
                val request = Request.Builder()
                    .url(url.trim())
                    .header("User-Agent", "OrientPlayer/2.0 (Android; IPTV)")
                    .get()
                    .build()

                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        return@withContext Result.failure(Exception("Erreur HTTP ${response.code} lors du téléchargement M3U"))
                    }
                    var hasM3uHeader = false
                    val lines = response.body?.charStream()?.buffered()?.lineSequence() ?: emptySequence()
                    val parsed = parseM3uContent(
                        lines.onEach { line ->
                            if (!hasM3uHeader &&
                                (line.contains("#EXTM3U", ignoreCase = true) || line.contains("#EXTINF", ignoreCase = true))
                            ) {
                                hasM3uHeader = true
                            }
                        },
                        playlistId
                    )
                    if (!hasM3uHeader) {
                        return@withContext Result.failure(Exception("Le fichier distant ne contient pas d'en-tête M3U valide"))
                    }
                    Result.success(parsed)
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    /**
     * Xtream Codes API authentication + Live & VOD catalog sync.
     */
    suspend fun syncXtreamCodes(
        serverUrl: String,
        username: String,
        password: String,
        playlistId: Long
    ): Result<ParsedPlaylistData> = withContext(Dispatchers.IO) {
        try {
            val baseUrl = serverUrl.trim().trimEnd('/')
            val authUrl = "$baseUrl/player_api.php?username=$username&password=$password"
            val authReq = Request.Builder()
                .url(authUrl)
                .header("User-Agent", "OrientPlayer/2.0 (Android; XtreamAPI)")
                .get()
                .build()

            httpClient.newCall(authReq).execute().use { authResp ->
                if (!authResp.isSuccessful) {
                    return@withContext Result.failure(Exception("Serveur Xtream injoignable (HTTP ${authResp.code})"))
                }
                val bodyStr = authResp.body?.string() ?: "{}"
                val rootJson = JSONObject(bodyStr)
                val userInfo = rootJson.optJSONObject("user_info")
                val status = userInfo?.optString("status", "Active") ?: "Active"
                if (!status.equals("Active", ignoreCase = true)) {
                    return@withContext Result.failure(Exception("Compte Xtream Codes non actif : $status"))
                }
            }

            // Fetch Live Streams
            val liveUrl = "$baseUrl/player_api.php?username=$username&password=$password&action=get_live_streams"
            val liveReq = Request.Builder().url(liveUrl).get().build()
            val channels = mutableListOf<LiveChannelEntity>()

            httpClient.newCall(liveReq).execute().use { liveResp ->
                if (liveResp.isSuccessful) {
                    val reader = liveResp.body?.charStream() ?: "[]".reader()
                    forEachJsonObject(reader) { i, obj ->
                        val streamId = obj["stream_id"]?.toIntOrNull() ?: (i + 1)
                        val name = obj["name"] ?: "Chaîne #$streamId"
                        val icon = obj["stream_icon"].orEmpty().ifBlank {
                            "https://images.unsplash.com/photo-1508098682722-e99c43a406b2?w=300&q=80"
                        }
                        val tvArchive = obj["tv_archive"] == "1"
                        val archiveDuration = obj["tv_archive_duration"]?.toIntOrNull() ?: 0
                        val streamUrl = "$baseUrl/live/$username/$password/$streamId.m3u8"

                        channels.add(
                            LiveChannelEntity(
                                playlistId = playlistId,
                                channelNumber = obj["num"]?.toIntOrNull() ?: (i + 1),
                                name = name,
                                category = "Xtream Direct",
                                logoUrl = icon,
                                streamUrl = streamUrl,
                                streamFormat = "HLS",
                                epgChannelId = obj["epg_channel_id"].orEmpty(),
                                currentProgramTitle = "Direct : $name",
                                currentProgramDesc = "Flux Xtream Codes API Ultra HD",
                                currentProgramStart = "21:00",
                                currentProgramEnd = "23:00",
                                currentProgramProgress = 0.5f,
                                nextProgramTitle = "Programme Suivant",
                                nextProgramTime = "23:00 - 00:30",
                                hasCatchUp = tvArchive,
                                catchUpDays = archiveDuration
                            )
                        )
                    }
                }
            }

            Result.success(
                ParsedPlaylistData(
                    channels = channels,
                    movies = emptyList(),
                    seriesCount = 0,
                    serverMessage = "Xtream Codes synchronisé (${channels.size} chaînes)"
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Stalker Portal / Ministra handshake & channel list sync using Virtual MAC.
     */
    suspend fun syncStalkerPortal(
        portalUrl: String,
        virtualMac: String,
        playlistId: Long
    ): Result<ParsedPlaylistData> = withContext(Dispatchers.IO) {
        try {
            val cleanBase = portalUrl.trim().trimEnd('/')
            val loadEndpoint = if (cleanBase.endsWith("load.php") || cleanBase.endsWith("portal.php")) {
                cleanBase
            } else {
                "$cleanBase/server/load.php"
            }

            val cookieHeader = "mac=$virtualMac; stb_lang=fr; timezone=Europe/Paris"
            val handshakeUrl = "$loadEndpoint?type=stb&action=handshake&token=&JsHttpRequest=1-xml"
            val handshakeReq = Request.Builder()
                .url(handshakeUrl)
                .header("Cookie", cookieHeader)
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (QtEmbedded; U; Linux; C) AppleWebKit/533.3 (KHTML, like Gecko) MAG200 stbapp ver: 2 rev: 250 Safari/533.3"
                )
                .header("X-User-Agent", "Model: MAG250; Link: WiFi")
                .get()
                .build()

            var bearerToken = ""
            httpClient.newCall(handshakeReq).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(Exception("Portail Stalker HTTP ${resp.code}"))
                }
                val json = JSONObject(resp.body?.string() ?: "{}")
                bearerToken = json.optJSONObject("js")?.optString("token") ?: ""
            }

            if (bearerToken.isBlank()) {
                return@withContext Result.failure(Exception("Token Ministra/Stalker refusé pour la MAC $virtualMac"))
            }

            val channelsUrl = "$loadEndpoint?type=itv&action=get_all_channels&JsHttpRequest=1-xml"
            val channelsReq = Request.Builder()
                .url(channelsUrl)
                .header("Cookie", cookieHeader)
                .header("Authorization", "Bearer $bearerToken")
                .header("X-User-Agent", "Model: MAG250; Link: WiFi")
                .get()
                .build()

            val channels = mutableListOf<LiveChannelEntity>()
            httpClient.newCall(channelsReq).execute().use { resp ->
                if (resp.isSuccessful) {
                    val reader = resp.body?.charStream() ?: "{}".reader()
                    forEachJsonObject(reader, "js", "data") { i, ch ->
                        val name = ch["name"] ?: "Chaîne MAG #${i + 1}"
                        val cmd = ch["cmd"].orEmpty().replace("ffmpeg ", "").trim()
                        val logo = ch["logo"].orEmpty().ifBlank {
                            "https://images.unsplash.com/photo-1508098682722-e99c43a406b2?w=300&q=80"
                        }
                        if (cmd.startsWith("http")) {
                            channels.add(
                                LiveChannelEntity(
                                    playlistId = playlistId,
                                    channelNumber = ch["number"]?.toIntOrNull() ?: (i + 1),
                                    name = name,
                                    category = "Portail Stalker",
                                    logoUrl = logo,
                                    streamUrl = cmd,
                                    streamFormat = "HLS",
                                    currentProgramTitle = "Direct : $name",
                                    currentProgramDesc = "Flux Stalker Portal MAG ($virtualMac)",
                                    currentProgramStart = "21:00",
                                    currentProgramEnd = "23:00",
                                    currentProgramProgress = 0.5f,
                                    nextProgramTitle = "Programme Suivant",
                                    nextProgramTime = "23:00 - 00:30"
                                )
                            )
                        }
                    }
                }
            }

            Result.success(
                ParsedPlaylistData(
                    channels = channels,
                    movies = emptyList(),
                    seriesCount = 0,
                    serverMessage = "Portail Stalker connecté avec MAC $virtualMac (${channels.size} chaînes)"
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Streams a JSON array of objects (optionally nested under [path]) one element at a time, so that
     * catalogs of any size can be read without loading the whole response in memory.
     */
    private fun forEachJsonObject(
        source: Reader,
        vararg path: String,
        onObject: (index: Int, fields: Map<String, String>) -> Unit
    ) {
        val reader = JsonReader(source)
        reader.isLenient = true
        for (key in path) {
            if (reader.peek() != JsonToken.BEGIN_OBJECT) return
            reader.beginObject()
            var found = false
            while (!found && reader.hasNext()) {
                if (reader.nextName() == key) found = true else reader.skipValue()
            }
            if (!found) return
        }
        if (path.isNotEmpty() && reader.peek() != JsonToken.BEGIN_ARRAY) return

        reader.beginArray()
        var index = 0
        while (reader.hasNext()) {
            val fields = HashMap<String, String>()
            reader.beginObject()
            while (reader.hasNext()) {
                val fieldName = reader.nextName()
                when (reader.peek()) {
                    JsonToken.STRING, JsonToken.NUMBER -> fields[fieldName] = reader.nextString()
                    else -> reader.skipValue()
                }
            }
            reader.endObject()
            onObject(index++, fields)
        }
        reader.endArray()
    }

    private val attributeRegexes = listOf("group-title", "tvg-logo", "tvg-id", "catchup", "catchup-days")
        .associateWith { Regex("$it=\"([^\"]*)\"", RegexOption.IGNORE_CASE) }

    private fun extractAttribute(line: String, attribute: String): String {
        val regex = attributeRegexes.getValue(attribute)
        return regex.find(line)?.groupValues?.getOrNull(1)?.trim() ?: ""
    }
}
