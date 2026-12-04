package io.github.catadoxy.disketarr.data.model

/** How title collections are laid out on person, list, genre and search pages. */
enum class TitleLayout {
    LIST,
    GRID,
    ;

    companion object {
        val DEFAULT = LIST

        fun fromStorage(value: String?, default: TitleLayout = DEFAULT): TitleLayout =
            entries.firstOrNull { it.name == value } ?: default
    }
}

/** The phone column count for poster grids. Tablets always use the adaptive grid. */
enum class TitleGridColumns {
    AUTO,
    THREE,
    FOUR,
    ;

    companion object {
        val DEFAULT = AUTO

        fun fromStorage(value: String?): TitleGridColumns =
            entries.firstOrNull { it.name == value } ?: DEFAULT
    }
}
