package io.github.catadoxy.disketarr.data.model

/**
 * Orders the list-items endpoint supports today.
 *
 * [apiValue] is null for **Custom**, which sends no sort parameter so Floppy
 * returns the list's saved order. Progress and status sorting are offered by
 * Floppy's web list page but are not in the app API's supported sort set yet,
 * so they are deliberately absent here until the server exposes them.
 */
enum class ListItemSort(
    val apiValue: String?,
    val label: String,
) {
    CUSTOM(null, "Custom"),
    TITLE("title_asc", "Title"),
    RATING("score_desc", "Rating"),
    ;

    companion object {
        val DEFAULT = CUSTOM
    }
}
