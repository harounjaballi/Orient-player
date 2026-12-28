package com.example.ui.viewmodel

/** Contenu d'une rubrique déjà trié par catégorie, préparé hors de l'écran pour qu'il s'ouvre aussitôt. */
class Catalog<T> private constructor(
    val all: List<T>,
    val favorites: List<T>,
    /** Ce qui a été regardé, du plus récent au plus ancien. */
    val recent: List<T>,
    private val byCategory: Map<String, List<T>>,
    /** Tous les bouquets, même masqués, dans l'ordre du fournisseur. */
    val serverCategories: List<Pair<String, Int>>
) {
    val categoryCounts: List<Pair<String, Int>> = byCategory.map { it.key to it.value.size }

    fun category(name: String): List<T> = byCategory[name].orEmpty()

    companion object {
        fun <T> empty() = Catalog<T>(emptyList(), emptyList(), emptyList(), emptyMap(), emptyList())

        /** [recentRank] vaut 0 pour un élément qui n'a pas été regardé. */
        fun <T> of(
            source: List<T>, category: (T) -> String, categoryRank: (T) -> Long, isFavorite: (T) -> Boolean,
            layout: CategoryLayout = CategoryLayout(), recentRank: (T) -> Long = { 0L }
        ): Catalog<T> {
            // Même ordre des bouquets que chez le fournisseur ; à égalité, ordre de la liste.
            val groups = source.groupBy(category).map { (name, items) -> Triple(items.minOf(categoryRank), name, items) }
                .sortedBy { it.first }.associateTo(LinkedHashMap()) { it.second to it.third }
            val hidden = layout.hiddenAmong(groups.keys)
            val shown = if (hidden.isEmpty()) source else source.filter { category(it) !in hidden }
            return Catalog(
                shown,
                source.filter(isFavorite),
                shown.filter { recentRank(it) > 0L }.sortedByDescending(recentRank),
                layout.arrange(groups.keys.toList()).filter { it !in hidden }.associateWithTo(LinkedHashMap()) { groups.getValue(it) },
                groups.map { it.key to it.value.size }
            )
        }
    }
}
