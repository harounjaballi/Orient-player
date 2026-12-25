package com.example.data.remote

import com.example.core.OldDeviceCertificates
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.util.concurrent.TimeUnit

data class RadioStation(
    val id: String,
    val name: String,
    val country: String,
    val genre: String,
    val quality: String,
    val logoUrl: String,
    val streamUrl: String
)

/** Annuaire public et libre de radios : https://www.radio-browser.info */
object RadioService {
    private val servers = listOf("de1.api.radio-browser.info", "all.api.radio-browser.info")

    private val httpClient = OldDeviceCertificates.applyTo(OkHttpClient.Builder())
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    suspend fun fetchStations(countryCodes: List<String>): List<RadioStation> = withContext(Dispatchers.IO) {
        countryCodes.distinct().flatMap { fetchCountry(it) }.distinctBy { it.id }
    }

    private fun fetchCountry(countryCode: String): List<RadioStation> {
        for (server in servers) {
            try {
                val request = Request.Builder()
                    .url("https://$server/json/stations/search?countrycode=$countryCode&hidebroken=true&order=clickcount&reverse=true&limit=60")
                    .header("User-Agent", "OrientPlayer/2.0")
                    .get()
                    .build()
                httpClient.newCall(request).execute().use { response ->
                    if (response.isSuccessful) return parseStations(response.body?.string() ?: "[]")
                }
            } catch (_: Exception) {
                // serveur suivant
            }
        }
        return emptyList()
    }

    fun parseStations(json: String): List<RadioStation> {
        val array = JSONArray(json)
        return (0 until array.length()).mapNotNull { index ->
            val item = array.getJSONObject(index)
            val url = item.optString("url_resolved")
            if (!url.startsWith("http")) return@mapNotNull null
            val bitrate = item.optInt("bitrate")
            RadioStation(
                id = item.optString("stationuuid"),
                name = item.optString("name").trim(),
                country = item.optString("country"),
                genre = item.optString("tags").split(",").map { it.trim() }.filter { it.isNotEmpty() }.take(3).joinToString(" • "),
                quality = listOf(item.optString("codec"), if (bitrate > 0) "$bitrate kbps" else "").filter { it.isNotBlank() }.joinToString(" • "),
                logoUrl = item.optString("favicon"),
                streamUrl = url
            )
        }
    }
}
