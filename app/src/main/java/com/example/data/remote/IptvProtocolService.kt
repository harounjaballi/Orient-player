package com.example.data.remote

import com.example.core.OldDeviceCertificates
import com.example.core.i18n.tr
import android.util.Base64
import android.util.JsonReader
import android.util.JsonToken
import com.example.data.local.CatchUpProgram
import com.example.data.local.EpgProgramEntity
import com.example.data.local.EpisodeEntity
import com.example.data.local.LiveChannelEntity
import com.example.data.local.PlaylistConfigEntity
import com.example.data.local.SeriesEntity
import com.example.data.local.VodMovieEntity
import com.example.data.local.epgKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.Reader
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.URLEncoder
import java.net.UnknownHostException
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException

data class ParsedPlaylistData(
    val channels: List<LiveChannelEntity>,
    val movies: List<VodMovieEntity>,
    val series: List<Pair<SeriesEntity, List<EpisodeEntity>>>,
    val epgUrl: String = ""
)

object IptvProtocolService {
    private val httpClient = OldDeviceCertificates.applyTo(OkHttpClient.Builder())
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    /** Assez pour une journée, sans demander tout le guide. */
    private const val GUIDE_PROGRAMS = 48

    private val adultPattern = Regex("(?:\\badult|xxx|\\+\\s?18|\\b18\\s?\\+|\\bporn|للكبار)", RegexOption.IGNORE_CASE)

    fun isAdultLabel(label: String): Boolean = adultPattern.containsMatchIn(label)

    /** Télécharge le catalogue complet d'une playlist, quel que soit son protocole. */
    suspend fun fetchCatalog(playlist: PlaylistConfigEntity): Result<ParsedPlaylistData> = withContext(Dispatchers.IO) {
        try {
            val catalog = when (playlist.protocol) {
                "XTREAM" -> fetchXtream(playlist)
                "STALKER" -> fetchStalker(playlist)
                else -> fetchM3u(playlist)
            }
            if (catalog.channels.isEmpty() && catalog.movies.isEmpty() && catalog.series.isEmpty()) {
                Result.failure(Exception(tr("Le serveur a répondu, mais la playlist est vide")))
            } else {
                Result.success(catalog)
            }
        } catch (e: Exception) {
            Result.failure(Exception(describeError(e), e))
        } catch (e: OutOfMemoryError) {
            Result.failure(Exception(tr("Playlist trop volumineuse pour la mémoire de cet appareil"), e))
        }
    }

    private fun describeError(error: Exception): String = when (error) {
        is UnknownHostException -> tr("Serveur introuvable. Vérifiez le lien et la connexion Internet")
        is SocketTimeoutException -> tr("Le serveur met trop de temps à répondre")
        is ConnectException -> tr("Connexion refusée par le serveur")
        is SSLException -> tr("Connexion https impossible. Essayez avec http://")
        is IllegalArgumentException -> tr("Lien incorrect")
        else -> error.localizedMessage ?: tr("Erreur inconnue (%1)", error.javaClass.simpleName)
    }

    /** Corrige un lien saisi au clavier du téléphone : espaces, « Http:// » ou préfixe oublié. */
    fun normalizeUrl(input: String): String {
        val url = input.filterNot { it.isWhitespace() }
        val scheme = url.substringBefore("://", "").lowercase()
        return when {
            url.isEmpty() -> ""
            scheme.isEmpty() -> "http://$url"
            else -> "$scheme://${url.substringAfter("://")}"
        }
    }

    fun looksLikeM3uUrl(url: String): Boolean =
        listOf(".m3u", "get.php", "type=m3u").any { url.contains(it, ignoreCase = true) }

    /** Serveur, utilisateur et mot de passe contenus dans un lien M3U fourni par un serveur Xtream. */
    fun xtreamCredentials(url: String): Triple<String, String, String>? {
        val parsed = url.toHttpUrlOrNull() ?: return null
        val username = parsed.queryParameter("username").orEmpty()
        val password = parsed.queryParameter("password").orEmpty()
        if (!parsed.encodedPath.endsWith("/get.php") || username.isEmpty() || password.isEmpty()) return null
        return Triple(url.substringBefore("/get.php"), username, password)
    }

    // --- DIAGNOSTIC ---

    /** [millis] vaut -1 pour un fichier importé, sans serveur. [error] : raison de l'échec, déjà traduite. */
    data class ServerCheck(val millis: Long, val connections: Int = 0, val maxConnections: Int = 0, val error: String? = null)

    /** Interroge le serveur sans télécharger la playlist. */
    suspend fun check(playlist: PlaylistConfigEntity): ServerCheck = withContext(Dispatchers.IO) {
        if (!playlist.serverUrl.startsWith("http", ignoreCase = true)) return@withContext ServerCheck(-1)
        val quick = httpClient.newBuilder().callTimeout(20, TimeUnit.SECONDS).build()
        val url = when (playlist.protocol) {
            "XTREAM" -> xtreamUrl(playlist, null)
            "STALKER" -> baseUrl(playlist)
            else -> playlist.serverUrl.trim()
        }
        try {
            val start = System.nanoTime()
            quick.newCall(Request.Builder().url(url).build()).execute().use { response ->
                val account = if (playlist.protocol == "XTREAM" && response.isSuccessful) JSONObject(response.body?.string() ?: "{}").optJSONObject("user_info") else null
                val millis = (System.nanoTime() - start) / 1_000_000
                when {
                    !response.isSuccessful && playlist.protocol != "STALKER" -> ServerCheck(millis, error = tr("Le serveur a répondu avec l'erreur HTTP %1", response.code))
                    playlist.protocol != "XTREAM" -> ServerCheck(millis)
                    account == null || account.optString("auth", "1") == "0" -> ServerCheck(millis, error = tr("Identifiants Xtream refusés"))
                    !account.optString("status", "Active").equals("Active", ignoreCase = true) -> ServerCheck(millis, error = tr("Compte Xtream non actif : %1", account.optString("status")))
                    else -> ServerCheck(millis, account.optInt("active_cons"), account.optInt("max_connections"))
                }
            }
        } catch (e: Exception) {
            // Une réponse illisible citerait son contenu.
            ServerCheck(0, error = if (e is org.json.JSONException) tr("Réponse du serveur illisible") else describeError(e))
        }
    }

    // --- M3U ---

    private fun fetchM3u(playlist: PlaylistConfigEntity): ParsedPlaylistData =
        get(playlist.serverUrl) { response ->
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
                playlist.id
            )
            if (!hasM3uHeader) throw Exception(tr("Ce lien ne renvoie pas une playlist M3U"))
            parsed
        }.withServerCategoryOrder(playlist)

    /**
     * Un lien M3U range les chaînes à sa façon, pas selon les bouquets. Quand il vient d'un serveur Xtream,
     * on demande à ce serveur l'ordre de ses bouquets ; s'il ne répond pas, l'ordre du fichier est gardé.
     */
    private fun ParsedPlaylistData.withServerCategoryOrder(playlist: PlaylistConfigEntity): ParsedPlaylistData {
        val (server, username, password) = xtreamCredentials(playlist.serverUrl) ?: return this
        val account = playlist.copy(serverUrl = server, username = username, password = password)
        fun ranks(action: String): Map<String, Int> {
            val ranks = HashMap<String, Int>()
            xtreamCategories(account, action).values.forEach { ranks.merge(it.name.trim(), it.rank, ::minOf) }
            return ranks
        }
        return try {
            val live = ranks("get_live_categories")
            if (live.isEmpty()) return this
            val movie = if (movies.isEmpty()) emptyMap() else ranks("get_vod_categories")
            val show = if (series.isEmpty()) emptyMap() else ranks("get_series_categories")
            // Un bouquet inconnu du serveur vient après les autres, dans l'ordre du fichier.
            copy(
                channels = channels.map { it.copy(categoryRank = live[it.category] ?: (live.size + it.categoryRank)) },
                movies = movies.map { it.copy(categoryRank = movie[it.category] ?: (movie.size + it.categoryRank)) },
                series = series.map { (item, episodes) -> item.copy(categoryRank = show[item.category] ?: (show.size + item.categoryRank)) to episodes }
            )
        } catch (_: Exception) {
            this
        }
    }

    /** Analyse un contenu M3U ligne par ligne, sans limite de taille. */
    fun parseM3uContent(rawLines: Sequence<String>, playlistId: Long): ParsedPlaylistData {
        val channels = ArrayList<LiveChannelEntity>()
        val movies = ArrayList<VodMovieEntity>()
        val series = LinkedHashMap<String, Pair<SeriesEntity, MutableList<EpisodeEntity>>>()
        var epgUrl = ""

        var name = "Sans nom"
        var group = ""
        var logo = ""
        var epgId = ""
        var catchUpDays = 0

        for (rawLine in rawLines) {
            val line = rawLine.trim().removePrefix("\uFEFF")
            if (line.startsWith("#EXTM3U", ignoreCase = true)) {
                epgUrl = extractAttribute(line, "url-tvg").ifEmpty { extractAttribute(line, "x-tvg-url") }
                    .split(",").first().trim()
            } else if (line.startsWith("#EXTINF:", ignoreCase = true)) {
                name = line.substringAfterLast(",", "").trim().ifEmpty { extractAttribute(line, "tvg-name") }.ifEmpty { "Sans nom" }
                group = extractAttribute(line, "group-title").ifEmpty { "Général" }
                logo = extractAttribute(line, "tvg-logo")
                epgId = extractAttribute(line, "tvg-id")
                val days = extractAttribute(line, "catchup-days").toIntOrNull() ?: 0
                catchUpDays = if (days == 0 && extractAttribute(line, "catchup").isNotEmpty()) 3 else days
            } else if (streamSchemes.any { line.startsWith(it, ignoreCase = true) }) {
                val path = line.substringBefore('?').lowercase()
                val lowerGroup = group.lowercase()
                val adult = isAdultLabel(group) || isAdultLabel(name)
                val episode = episodePattern.find(name)
                val isFile = videoExtensions.any { path.endsWith(it) }
                when {
                    episode != null || "/series/" in path ||
                        (isFile && ("serie" in lowerGroup || "série" in lowerGroup)) -> {
                        val title = (episode?.let { name.substring(0, it.range.first) } ?: name).trim(' ', '-', '|', ':', '.').ifEmpty { name }
                        val entry = series.getOrPut(title.lowercase()) {
                            SeriesEntity(
                                playlistId = playlistId, title = title, category = group, posterUrl = logo, backdropUrl = logo,
                                year = 0, genre = group, rating = 0.0, seasonsCount = 1, description = "", isAdult = adult
                            ) to ArrayList()
                        }
                        entry.second.add(
                            EpisodeEntity(
                                seriesId = 0,
                                seasonNumber = episode?.groupValues?.get(1)?.toIntOrNull() ?: 1,
                                episodeNumber = episode?.groupValues?.get(2)?.toIntOrNull() ?: (entry.second.size + 1),
                                title = name, overview = "", durationMinutes = 0, thumbnailUrl = logo, streamUrl = line
                            )
                        )
                    }

                    isFile || "/movie/" in path -> movies.add(
                        VodMovieEntity(
                            playlistId = playlistId, title = name, category = group, posterUrl = logo, backdropUrl = logo,
                            streamUrl = line, year = yearIn(name), genre = group, rating = 0.0, durationMinutes = 0,
                            director = "", cast = "", description = "", isAdult = adult
                        )
                    )

                    else -> channels.add(
                        LiveChannelEntity(
                            playlistId = playlistId, channelNumber = channels.size + 1, name = name, category = group,
                            logoUrl = logo, streamUrl = line, streamFormat = if (path.endsWith(".m3u8")) "HLS" else "MPEG-TS",
                            epgChannelId = epgId, hasCatchUp = false, catchUpDays = catchUpDays, isAdult = adult
                        )
                    )
                }
            }
        }
        // Bouquets dans l'ordre où le fichier les cite.
        val channelRanks = HashMap<String, Int>()
        val movieRanks = HashMap<String, Int>()
        val seriesRanks = HashMap<String, Int>()
        return ParsedPlaylistData(
            channels.map { it.copy(categoryRank = channelRanks.getOrPut(it.category) { channelRanks.size }) },
            movies.map { it.copy(categoryRank = movieRanks.getOrPut(it.category) { movieRanks.size }) },
            series.values.map { (item, episodes) ->
                item.copy(
                    seasonsCount = episodes.map { it.seasonNumber }.distinct().size,
                    categoryRank = seriesRanks.getOrPut(item.category) { seriesRanks.size }
                ) to episodes
            },
            epgUrl
        )
    }

    // --- XTREAM CODES ---

    private fun fetchXtream(playlist: PlaylistConfigEntity): ParsedPlaylistData {
        val account = getJson(xtreamUrl(playlist, null)).optJSONObject("user_info")
        if (account == null || account.optString("auth", "1") == "0") throw Exception(tr("Identifiants Xtream refusés"))
        val status = account.optString("status", "Active")
        if (!status.equals("Active", ignoreCase = true)) throw Exception(tr("Compte Xtream non actif : %1", status))

        val base = baseUrl(playlist)
        val credentials = "${playlist.username}/${playlist.password}"

        val liveCategories = xtreamCategories(playlist, "get_live_categories")
        val channels = ArrayList<LiveChannelEntity>()
        xtreamList(playlist, "get_live_streams") { index, item ->
            val streamId = item["stream_id"] ?: return@xtreamList
            val name = item["name"].orEmpty().ifBlank { "Chaîne $streamId" }
            val (category, rank) = (liveCategories[item["category_id"]] ?: otherCategory).let { it.name to it.rank }
            channels.add(
                LiveChannelEntity(
                    playlistId = playlist.id,
                    channelNumber = item["num"]?.toIntOrNull() ?: (index + 1),
                    name = name,
                    category = category,
                    logoUrl = item["stream_icon"].orEmpty(),
                    streamUrl = "$base/live/$credentials/$streamId.m3u8",
                    epgChannelId = item["epg_channel_id"].orEmpty(),
                    hasCatchUp = item["tv_archive"] == "1",
                    catchUpDays = item["tv_archive_duration"]?.toIntOrNull() ?: 0,
                    isAdult = item["is_adult"] == "1" || isAdultLabel(category) || isAdultLabel(name),
                    remoteId = streamId,
                    categoryRank = rank
                )
            )
        }

        val movies = ArrayList<VodMovieEntity>()
        val movieCategories = xtreamCategories(playlist, "get_vod_categories")
        xtreamList(playlist, "get_vod_streams") { _, item ->
            val streamId = item["stream_id"] ?: return@xtreamList
            val name = item["name"].orEmpty().ifBlank { "Film $streamId" }
            val (category, rank) = (movieCategories[item["category_id"]] ?: otherCategory).let { it.name to it.rank }
            val poster = item["stream_icon"].orEmpty()
            movies.add(
                VodMovieEntity(
                    playlistId = playlist.id, title = name, category = category, posterUrl = poster, backdropUrl = poster,
                    streamUrl = "$base/movie/$credentials/$streamId.${item["container_extension"].orEmpty().ifBlank { "mp4" }}",
                    year = item["year"]?.toIntOrNull() ?: yearIn(name),
                    genre = item["genre"].orEmpty().ifBlank { category },
                    rating = item["rating"]?.toDoubleOrNull() ?: 0.0,
                    durationMinutes = 0, director = "", cast = "", description = item["plot"].orEmpty(),
                    isAdult = item["is_adult"] == "1" || isAdultLabel(category) || isAdultLabel(name),
                    categoryRank = rank
                )
            )
        }

        val series = ArrayList<Pair<SeriesEntity, List<EpisodeEntity>>>()
        val seriesCategories = xtreamCategories(playlist, "get_series_categories")
        xtreamList(playlist, "get_series") { _, item ->
            val seriesId = item["series_id"] ?: return@xtreamList
            val name = item["name"].orEmpty().ifBlank { "Série $seriesId" }
            val (category, rank) = (seriesCategories[item["category_id"]] ?: otherCategory).let { it.name to it.rank }
            val cover = item["cover"].orEmpty()
            series.add(
                SeriesEntity(
                    playlistId = playlist.id, title = name, category = category, posterUrl = cover, backdropUrl = cover,
                    year = (item["releaseDate"] ?: item["release_date"]).orEmpty().take(4).toIntOrNull() ?: yearIn(name),
                    genre = item["genre"].orEmpty().ifBlank { category },
                    rating = item["rating"]?.toDoubleOrNull() ?: 0.0,
                    seasonsCount = 0, description = item["plot"].orEmpty(), remoteId = seriesId,
                    isAdult = isAdultLabel(category) || isAdultLabel(name),
                    categoryRank = rank
                ) to emptyList()
            )
        }
        return ParsedPlaylistData(channels, movies, series)
    }

    /** Fiche d'un film Xtream, ou null si le serveur n'en donne pas. Son numéro est à la fin de son adresse. */
    suspend fun fetchXtreamMovieDetails(playlist: PlaylistConfigEntity, movie: VodMovieEntity): MediaDetails? =
        withContext(Dispatchers.IO) {
            val streamId = movie.streamUrl.substringBefore('?').substringAfterLast('/').substringBeforeLast('.')
            if (playlist.username.isEmpty() || streamId.isEmpty() || !streamId.all(Char::isDigit)) return@withContext null
            try {
                getJson(xtreamUrl(playlist, "get_vod_info", "vod_id" to streamId)).optJSONObject("info")?.let(MediaDetails::of)
            } catch (_: Exception) {
                null
            }
        }

    /** Épisodes et fiche d'une série Xtream, chargés à son ouverture. */
    suspend fun fetchXtreamEpisodes(playlist: PlaylistConfigEntity, series: SeriesEntity): Result<Pair<List<EpisodeEntity>, MediaDetails?>> =
        withContext(Dispatchers.IO) {
            try {
                val root = getJson(xtreamUrl(playlist, "get_series_info", "series_id" to series.remoteId))
                Result.success(parseXtreamEpisodes(root, playlist, series) to root.optJSONObject("info")?.let(MediaDetails::of))
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    private fun parseXtreamEpisodes(root: JSONObject, playlist: PlaylistConfigEntity, series: SeriesEntity): List<EpisodeEntity> {
        // Selon les serveurs : { "1": [...], "2": [...] } ou [[...], [...]]
        val seasons: List<JSONArray> = root.optJSONObject("episodes")?.let { byNumber ->
            byNumber.keys().asSequence().toList().mapNotNull { byNumber.optJSONArray(it) }
        } ?: root.optJSONArray("episodes")?.let { list ->
            (0 until list.length()).mapNotNull { list.optJSONArray(it) }
        } ?: emptyList()

        return seasons.flatMap { season ->
            (0 until season.length()).mapNotNull { index ->
                val item = season.optJSONObject(index) ?: return@mapNotNull null
                val id = item.optString("id").ifEmpty { return@mapNotNull null }
                val info = item.optJSONObject("info")
                EpisodeEntity(
                    seriesId = series.id,
                    seasonNumber = item.optInt("season", 1),
                    episodeNumber = item.optInt("episode_num", index + 1),
                    title = item.optString("title").ifEmpty { "Épisode ${index + 1}" },
                    overview = info?.optString("plot").orEmpty(),
                    durationMinutes = (info?.optInt("duration_secs") ?: 0) / 60,
                    thumbnailUrl = info?.optString("movie_image").orEmpty().ifEmpty { series.posterUrl },
                    streamUrl = "${baseUrl(playlist)}/series/${playlist.username}/${playlist.password}/$id." +
                        item.optString("container_extension").ifEmpty { "mp4" }
                )
            }
        }
    }

    private class Category(val name: String, val rank: Int)

    private val otherCategory get() = Category(tr("Autres"), Int.MAX_VALUE)

    private fun xtreamCategories(playlist: PlaylistConfigEntity, action: String): Map<String?, Category> {
        val categories = HashMap<String?, Category>()
        xtreamList(playlist, action) { _, item ->
            categories[item["category_id"]] = Category(item["category_name"].orEmpty().ifBlank { tr("Autres") }, categories.size)
        }
        return categories
    }

    private fun xtreamList(playlist: PlaylistConfigEntity, action: String, onItem: (Int, Map<String, String>) -> Unit) {
        get(xtreamUrl(playlist, action)) { response ->
            response.body?.charStream()?.let { forEachJsonObject(it, onObject = onItem) }
        }
    }

    private fun xtreamUrl(playlist: PlaylistConfigEntity, action: String?, vararg extra: Pair<String, String>): String {
        val params = listOf("username" to playlist.username, "password" to playlist.password) +
            listOfNotNull(action?.let { "action" to it }) + extra
        return "${baseUrl(playlist)}/player_api.php?" +
            params.joinToString("&") { (key, value) -> "$key=${URLEncoder.encode(value, "UTF-8")}" }
    }

    private fun baseUrl(playlist: PlaylistConfigEntity) =
        playlist.serverUrl.trim().substringBefore("/player_api.php").substringBefore("/get.php").trimEnd('/')

    // --- GUIDE TV ET REPLAY ---

    /** Programmes en cours et à venir d'une chaîne Xtream. */
    suspend fun fetchXtreamEpg(playlist: PlaylistConfigEntity, channel: LiveChannelEntity, limit: Int = 12): List<EpgProgramEntity> =
        withContext(Dispatchers.IO) {
            try {
                val url = xtreamUrl(playlist, "get_short_epg", "stream_id" to channel.remoteId, "limit" to limit.toString())
                epgListings(getJson(url)).mapNotNull { item ->
                    val start = item.optLong("start_timestamp") * 1000
                    val end = item.optLong("stop_timestamp") * 1000
                    if (start <= 0L || end <= start) return@mapNotNull null
                    EpgProgramEntity(
                        0, playlist.id, channel.epgKey, decodeBase64(item.optString("title")),
                        decodeBase64(item.optString("description")), start, end
                    )
                }
            } catch (_: Exception) {
                emptyList()
            }
        }

    /** Programmes d'une journée. Un lien M3U fourni par un serveur Xtream donne aussi accès au guide de ce serveur. */
    suspend fun fetchGuide(playlist: PlaylistConfigEntity, channel: LiveChannelEntity): List<EpgProgramEntity> {
        if (playlist.protocol == "XTREAM") return fetchXtreamEpg(playlist, channel, GUIDE_PROGRAMS)
        if (playlist.protocol != "M3U") return emptyList()
        val (server, username, password) = xtreamCredentials(playlist.serverUrl) ?: return emptyList()
        val streamId = Regex("/(\\d+)(?:\\.\\w+)?$").find(channel.streamUrl.substringBefore('?'))?.groupValues?.get(1) ?: return emptyList()
        val account = playlist.copy(serverUrl = server, username = username, password = password)
        return fetchXtreamEpg(account, channel.copy(remoteId = streamId), GUIDE_PROGRAMS)
    }

    /** Émissions passées encore disponibles en replay sur une chaîne Xtream, de la plus récente à la plus ancienne. */
    suspend fun fetchXtreamCatchUp(playlist: PlaylistConfigEntity, channel: LiveChannelEntity): Result<List<CatchUpProgram>> =
        withContext(Dispatchers.IO) {
            try {
                val now = System.currentTimeMillis()
                val url = xtreamUrl(playlist, "get_simple_data_table", "stream_id" to channel.remoteId)
                val hour = SimpleDateFormat("HH:mm", Locale.FRANCE)
                val programs = epgListings(getJson(url)).mapNotNull { item ->
                    val start = item.optLong("start_timestamp") * 1000
                    val end = item.optLong("stop_timestamp") * 1000
                    // "start" est exprimé dans le fuseau du serveur, comme l'attend l'adresse timeshift.
                    val serverStart = serverTimePattern.find(item.optString("start"))?.groupValues
                    if (serverStart == null || start <= 0L || end <= start || end > now || item.optInt("has_archive") != 1) {
                        return@mapNotNull null
                    }
                    val minutes = (end - start) / 60_000
                    start to CatchUpProgram(
                        id = start,
                        channelName = channel.name,
                        channelLogo = channel.logoUrl,
                        category = channel.category,
                        title = decodeBase64(item.optString("title")),
                        description = decodeBase64(item.optString("description")),
                        dayLabel = dayLabel(start, now),
                        timeSlot = "${hour.format(Date(start))} - ${hour.format(Date(end))}",
                        streamUrl = "${baseUrl(playlist)}/timeshift/${playlist.username}/${playlist.password}/$minutes/" +
                            "${serverStart[1]}:${serverStart[2]}-${serverStart[3]}/${channel.remoteId}.ts"
                    )
                }
                Result.success(programs.distinctBy { it.first }.sortedByDescending { it.first }.map { it.second })
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    /** Guide XMLTV annoncé par une playlist M3U. */
    suspend fun fetchXmltv(
        epgUrl: String,
        playlistId: Long,
        channelIds: Set<String>,
        onBatch: (List<EpgProgramEntity>) -> Unit
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val now = System.currentTimeMillis()
            get(epgUrl) { response ->
                response.body?.byteStream()?.let {
                    XmltvParser.parse(it, playlistId, channelIds, now - 3 * HOUR_MS, now + 36 * HOUR_MS, onBatch)
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun epgListings(root: JSONObject): List<JSONObject> {
        val listings = root.optJSONArray("epg_listings") ?: return emptyList()
        return (0 until listings.length()).mapNotNull { listings.optJSONObject(it) }
    }

    private fun decodeBase64(value: String): String = try {
        String(Base64.decode(value, Base64.DEFAULT), Charsets.UTF_8).trim()
    } catch (_: IllegalArgumentException) {
        value
    }

    private fun dayLabel(time: Long, now: Long): String {
        fun midnight(millis: Long) = Calendar.getInstance().apply {
            timeInMillis = millis
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        return when (val days = Math.round((midnight(now) - midnight(time)) / 86_400_000.0).toInt()) {
            0 -> tr("Aujourd'hui")
            1 -> tr("Hier")
            else -> tr("Il y a %1 jours", days)
        }
    }

    // --- STALKER / MINISTRA ---

    private fun fetchStalker(playlist: PlaylistConfigEntity): ParsedPlaylistData {
        val cleanBase = playlist.serverUrl.trim().trimEnd('/')
        val endpoint = when {
            cleanBase.endsWith(".php") -> cleanBase
            cleanBase.endsWith("/c") -> cleanBase.removeSuffix("/c") + "/server/load.php"
            else -> "$cleanBase/server/load.php"
        }
        val headers = mutableMapOf(
            "Cookie" to "mac=${playlist.stalkerMac}; stb_lang=fr; timezone=Europe/Paris",
            "User-Agent" to "Mozilla/5.0 (QtEmbedded; U; Linux; C) AppleWebKit/533.3 (KHTML, like Gecko) MAG200 stbapp ver: 2 rev: 250 Safari/533.3",
            "X-User-Agent" to "Model: MAG250; Link: WiFi"
        )
        val token = getJson("$endpoint?type=stb&action=handshake&token=&JsHttpRequest=1-xml", headers)
            .optJSONObject("js")?.optString("token").orEmpty()
        if (token.isEmpty()) throw Exception(tr("Portail Stalker : MAC %1 refusée", playlist.stalkerMac))
        headers["Authorization"] = "Bearer $token"

        val genres = LinkedHashMap<String?, String>()
        val censoredGenres = HashSet<String?>()
        try {
            get("$endpoint?type=itv&action=get_genres&JsHttpRequest=1-xml", headers) { response ->
                response.body?.charStream()?.let { reader ->
                    forEachJsonObject(reader, "js") { _, item ->
                        genres[item["id"]] = item["title"].orEmpty()
                        if (item["censored"] == "1") censoredGenres.add(item["id"])
                    }
                }
            }
        } catch (_: Exception) {
            // Les catégories sont facultatives : les chaînes restent utilisables sans elles.
        }

        val genreRanks = genres.keys.withIndex().associate { (rank, id) -> id to rank }
        val channels = ArrayList<LiveChannelEntity>()
        get("$endpoint?type=itv&action=get_all_channels&JsHttpRequest=1-xml", headers) { response ->
            response.body?.charStream()?.let { reader ->
                forEachJsonObject(reader, "js", "data") { index, item ->
                    val url = item["cmd"].orEmpty().substringAfter(" ").trim()
                    if (!url.startsWith("http")) return@forEachJsonObject
                    val name = item["name"].orEmpty().ifBlank { "Chaîne ${index + 1}" }
                    val genreId = item["tv_genre_id"]
                    val category = genres[genreId].orEmpty().ifBlank { "Portail Stalker" }
                    channels.add(
                        LiveChannelEntity(
                            playlistId = playlist.id,
                            channelNumber = item["number"]?.toIntOrNull() ?: (index + 1),
                            name = name,
                            category = category,
                            logoUrl = item["logo"].orEmpty().takeIf { it.startsWith("http") }.orEmpty(),
                            streamUrl = url,
                            epgChannelId = item["xmltv_id"].orEmpty(),
                            categoryRank = genreRanks[genreId] ?: Int.MAX_VALUE,
                            isAdult = item["censored"] == "1" || genreId in censoredGenres ||
                                isAdultLabel(category) || isAdultLabel(name)
                        )
                    )
                }
            }
        }
        return ParsedPlaylistData(channels, emptyList(), emptyList())
    }

    // --- OUTILS ---

    private fun <T> get(url: String, headers: Map<String, String> = emptyMap(), read: (Response) -> T): T {
        val request = Request.Builder().url(url.trim())
        headers.forEach { (name, value) -> request.header(name, value) }
        return httpClient.newCall(request.build()).execute().use { response ->
            if (!response.isSuccessful) throw Exception(tr("Le serveur a répondu avec l'erreur HTTP %1", response.code))
            read(response)
        }
    }

    private fun getJson(url: String, headers: Map<String, String> = emptyMap()): JSONObject =
        get(url, headers) { JSONObject(it.body?.string() ?: "{}") }

    /**
     * Lit un tableau JSON d'objets (éventuellement imbriqué sous [path]) élément par élément, sans
     * charger toute la réponse en mémoire.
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
        // Un serveur sans films ou sans séries répond parfois {} ou null au lieu d'un tableau vide.
        if (reader.peek() != JsonToken.BEGIN_ARRAY) return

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

    private const val HOUR_MS = 3_600_000L
    private val streamSchemes = listOf("http://", "https://", "rtmp://", "rtsp://")
    private val videoExtensions = listOf(".mp4", ".mkv", ".avi", ".mov", ".wmv", ".flv", ".m4v")
    private val episodePattern = Regex("\\bs(\\d{1,2})\\s*\\.?\\s*e(\\d{1,4})", RegexOption.IGNORE_CASE)
    private val yearPattern = Regex("\\b(19[3-9]\\d|20[0-4]\\d)\\b")
    private val serverTimePattern = Regex("^(\\d{4}-\\d{2}-\\d{2}) (\\d{2}):(\\d{2})")

    private fun yearIn(name: String): Int = yearPattern.findAll(name).lastOrNull()?.value?.toInt() ?: 0

    private val attributeRegexes = listOf(
        "group-title", "tvg-logo", "tvg-id", "tvg-name", "catchup", "catchup-days", "url-tvg", "x-tvg-url"
    ).associateWith { Regex("$it=\"([^\"]*)\"", RegexOption.IGNORE_CASE) }

    private fun extractAttribute(line: String, attribute: String): String =
        attributeRegexes.getValue(attribute).find(line)?.groupValues?.get(1)?.trim().orEmpty()
}
