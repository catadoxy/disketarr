package io.github.catadoxy.disketarr.data

/**
 * The destinations that can appear in the bottom navigation bar.
 *
 * `tv`, `movie` and `anime` are also the category keys used by Settings: a
 * category only appears when the user has it enabled and Floppy has it. Lists,
 * Stats and Settings are always available.
 */
object BottomNav {
    const val TV = "tv"
    const val MOVIE = "movie"
    const val ANIME = "anime"
    const val LISTS = "lists"
    const val STATISTICS = "statistics"
    const val SETTINGS = "settings"

    /** Every destination the reorder editor knows about. */
    val ALL = listOf(TV, MOVIE, ANIME, LISTS, STATISTICS, SETTINGS)

    /** Destinations controlled by the library category selection. */
    val CATEGORIES = setOf(TV, MOVIE, ANIME)

    /** The order used until the user rearranges the bar. */
    val DEFAULT = listOf(TV, MOVIE, ANIME, LISTS, STATISTICS, SETTINGS)

    /**
     * Keeps the user's order, drops duplicates/unknown entries, and appends any
     * destination that is missing so an app update cannot lose a tab.
     */
    fun normalize(order: List<String>): List<String> {
        val known = order.filter { it in ALL }.distinct()
        return known + ALL.filterNot { it in known }
    }

    fun label(id: String): String = when (id) {
        TV -> "Shows"
        MOVIE -> "Movies"
        ANIME -> "Anime"
        LISTS -> "Lists"
        STATISTICS -> "Stats"
        SETTINGS -> "Settings"
        else -> id
    }
}
