package io.github.catadoxy.disketarr.data.model

/**
 * The order Floppy returns custom lists in.
 *
 * These are the same five options the web UI offers. The API expects the field
 * and direction in one value (`name_asc`, `update_desc`, ...).
 */
enum class ListSort(
    val apiValue: String,
    val label: String,
) {
    LAST_ITEM_ADDED("update_desc", "Last item added"),
    LAST_WATCHED("watched_desc", "Last watched"),
    NAME("name_asc", "Name"),
    ITEMS_COUNT("items_desc", "Items count"),
    NEWEST_FIRST("new_desc", "Newest first"),
    ;

    companion object {
        val DEFAULT = NEWEST_FIRST

        fun fromApiValue(value: String?): ListSort =
            entries.firstOrNull { it.apiValue == value } ?: DEFAULT
    }
}
