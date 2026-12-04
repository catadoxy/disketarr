package io.github.catadoxy.disketarr.data.model

import java.util.Locale

/**
 * Order used by the "Appears on" sheet: the most populated lists first, with a
 * stable name (then id) tie-break.
 */
fun List<CustomList>.sortedForAppearsOn(): List<CustomList> =
    sortedWith(
        compareByDescending<CustomList> { it.itemsCount }
            .thenBy { it.name.lowercase(Locale.US) }
            .thenBy { it.id },
    )

/** Case-insensitive list-name search used by the list picker. */
fun List<CustomList>.filteredByListName(query: String): List<CustomList> {
    val trimmed = query.trim()
    if (trimmed.isEmpty()) return this
    return filter { it.name.contains(trimmed, ignoreCase = true) }
}
