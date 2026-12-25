package com.example.ui.viewmodel

/** Contenu d'une rubrique déjà trié par catégorie, préparé hors de l'écran pour qu'il s'ouvre aussitôt. */
class Catalog<T> private constructor(
    val all: List<T>,
    val favorites: List<T>,
    /** Chaînes de l'historique ou films commencés, du plus récent au plus ancien. */
    val recent: List<T>,
    private val byCategory: Map<String, List<T>>
) {
    val categoryCounts: List<Pair<String, Int>> = byCategory.map { it.key to it.value.size }

    fun category(name: String): List<T> = byCategory[name].orEmpty()

    companion object {
        fun <T> empty() = Catalog<T>(emptyList(), emptyList(), emptyList(), emptyMap())

        /** [recentRank] vaut 0 pour un élément qui n'a pas été regardé. */
        fun <T> of(all: List<T>, category: (T) -> String, isFavorite: (T) -> Boolean, recentRank: (T) -> Long = { 0L }) = Catalog(
            all,
            all.filter(isFavorite),
            all.filter { recentRank(it) > 0L }.sortedByDescending(recentRank),
            all.groupBy(category)
        )
    }
}
