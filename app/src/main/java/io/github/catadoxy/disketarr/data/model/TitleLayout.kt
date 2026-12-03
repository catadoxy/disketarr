package io.github.catadoxy.disketarr.data.model

/** How title collections are laid out on person and list pages. */
enum class TitleLayout {
    LIST,
    GRID,
    ;

    companion object {
        val DEFAULT = LIST

        fun fromStorage(value: String?): TitleLayout =
            entries.firstOrNull { it.name == value } ?: DEFAULT
    }
}
