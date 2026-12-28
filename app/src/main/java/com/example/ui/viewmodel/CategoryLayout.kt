package com.example.ui.viewmodel

import org.json.JSONArray
import org.json.JSONObject

/** Rubriques dont les bouquets se rangent. */
enum class CatalogSection(val label: String, val tab: OrientNavTab) {
    LIVE("TV en direct", OrientNavTab.LIVE_TV),
    MOVIES("Films", OrientNavTab.MOVIES),
    SERIES("Séries", OrientNavTab.SERIES)
}

/** Ordre et bouquets masqués choisis par l'utilisateur. Vide : tout est affiché dans l'ordre du serveur. */
data class CategoryLayout(val order: List<String> = emptyList(), val hidden: Set<String> = emptySet()) {

    /** Bouquets de [server] dans l'ordre choisi. Un nouveau bouquet se place après celui qui le précède chez le fournisseur. */
    fun arrange(server: List<String>): List<String> {
        if (order.isEmpty()) return server
        val present = server.toSet()
        val result = order.filterTo(ArrayList()) { it in present }
        val placed = result.toHashSet()
        var previous: String? = null
        for (name in server) {
            if (name !in placed) result.add(previous?.let { result.indexOf(it) + 1 } ?: 0, name)
            previous = name
        }
        return result
    }

    /** Une rubrique n'est jamais vidée : quand tous ses bouquets sont masqués, tous restent affichés. */
    fun hiddenAmong(names: Collection<String>): Set<String> =
        if (hidden.isEmpty()) emptySet() else names.filterTo(HashSet()) { it in hidden }.takeIf { it.size < names.toSet().size }.orEmpty()

    /** Garde les choix faits pour les bouquets des autres playlists, absents de [names]. */
    fun with(names: List<String>, hiddenNames: Set<String>, keepServerOrder: Boolean): CategoryLayout {
        val shown = names.toSet()
        return CategoryLayout(
            (if (keepServerOrder) emptyList() else names) + order.filterNot { it in shown },
            hidden.filterNotTo(LinkedHashSet()) { it in shown } + hiddenNames
        )
    }

    fun toJson(): String = JSONObject().put("order", JSONArray(order)).put("hidden", JSONArray(hidden)).toString()

    companion object {
        fun parse(json: String?): CategoryLayout = runCatching {
            val root = JSONObject(json!!)
            fun names(key: String) = root.getJSONArray(key).let { list -> (0 until list.length()).map(list::getString) }
            CategoryLayout(names("order"), names("hidden").toSet())
        }.getOrDefault(CategoryLayout())
    }
}

/** Retire les bouquets masqués ; un favori reste toujours accessible. */
internal fun <T> List<T>.withoutHidden(layout: CategoryLayout, category: (T) -> String, isFavorite: (T) -> Boolean): List<T> {
    if (layout.hidden.isEmpty()) return this
    val hidden = layout.hiddenAmong(mapTo(HashSet(), category))
    return if (hidden.isEmpty()) this else filter { category(it) !in hidden || isFavorite(it) }
}
