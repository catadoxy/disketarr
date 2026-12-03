package io.github.catadoxy.disketarr.data

/**
 * The destinations that can appear in the bottom navigation bar.
 *
 * `tv`, `movie` and `anime` are also the category keys used by Settings: a
 * category only appears when the user has it enabled and Floppy has it. Lists
 * and Stats can be hidden independently. Settings is always shown and pinned
 * to the end of the bar.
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

    /** Destinations that can be hidden independently of the library categories. */
    val HIDEABLE = setOf(LISTS, STATISTICS)

    /** Settings is always shown and always stays at the end of the bar. */
    val PINNED = SETTINGS

    /** The order used until the user rearranges the bar. */
    val DEFAULT = listOf(TV, MOVIE, ANIME, LISTS, STATISTICS, SETTINGS)

    /**
     * Keeps the user's order, drops duplicates/unknown entries, and appends any
     * destination that is missing so an app update cannot lose a tab.
     *
     * Settings is deliberately removed from the supplied order and appended
     * last; it is a fixed destination, not a rearrangeable one.
     */
    fun normalize(order: List<String>): List<String> {
        val known = order.filter { it in ALL && it != PINNED }.distinct()
        val missing = ALL.filter { it != PINNED && it !in known }
        return known + missing + PINNED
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
