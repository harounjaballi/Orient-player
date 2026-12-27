package com.example.data.remote

import org.json.JSONArray
import org.json.JSONObject

/** Fiche complète d'un film ou d'une série, demandée au serveur à l'ouverture. Vide quand le fournisseur ne donne rien. */
data class MediaDetails(
    val backdropUrl: String = "",
    val posterUrl: String = "",
    val description: String = "",
    val cast: String = "",
    val director: String = "",
    val genre: String = "",
    val country: String = "",
    val year: Int = 0,
    val rating: Double = 0.0,
    val durationMinutes: Int = 0
) {
    companion object {
        /** [info] vient de get_vod_info ou get_series_info ; le nom des champs change selon les serveurs. */
        fun of(info: JSONObject): MediaDetails {
            fun text(vararg names: String) = names.firstNotNullOfOrNull { name ->
                info.opt(name)?.takeUnless { it == JSONObject.NULL || it is JSONArray || it is JSONObject }?.toString()?.trim()?.takeIf { it.isNotEmpty() && it != "null" }
            }.orEmpty()
            val backdrop = info.optJSONArray("backdrop_path")?.let { list ->
                (0 until list.length()).map { list.optString(it) }.firstOrNull { it.startsWith("http") }
            } ?: text("backdrop_path").takeIf { it.startsWith("http") }
            return MediaDetails(
                backdropUrl = backdrop.orEmpty(),
                posterUrl = text("cover_big", "movie_image", "cover"),
                description = text("plot", "description"),
                cast = text("cast", "actors"),
                director = text("director"),
                genre = text("genre"),
                country = text("country"),
                year = YEAR.find(text("releasedate", "releaseDate", "release_date"))?.value?.toInt() ?: 0,
                rating = text("rating").toDoubleOrNull() ?: 0.0,
                durationMinutes = (text("duration_secs").toDoubleOrNull()?.toInt() ?: 0) / 60
            )
        }

        private val YEAR = Regex("(19|20)\\d\\d")
    }
}

private val TMDB_SIZE = Regex("(image\\.tmdb\\.org/t/p/)[^/]+/")

/** Beaucoup de fournisseurs donnent les images de TMDB en petite taille : on demande celle qui convient à l'écran. */
fun String.imageSize(size: String): String = replace(TMDB_SIZE, "$1$size/")
