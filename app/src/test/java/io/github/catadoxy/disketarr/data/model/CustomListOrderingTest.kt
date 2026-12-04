package io.github.catadoxy.disketarr.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CustomListOrderingTest {

    private fun list(id: Int, name: String, items: Int) = CustomList(
        id = id,
        name = name,
        itemsCount = items,
    )

    @Test
    fun appears_on_lists_sort_by_item_count_descending() {
        val sorted = listOf(
            list(1, "Small", 2),
            list(2, "Large", 50),
            list(3, "Medium", 10),
        ).sortedForAppearsOn()

        assertEquals(listOf("Large", "Medium", "Small"), sorted.map { it.name })
    }

    @Test
    fun appears_on_ties_sort_by_name_then_id() {
        val sorted = listOf(
            list(3, "Beta", 5),
            list(2, "Alpha", 5),
            list(1, "Alpha", 5),
        ).sortedForAppearsOn()

        assertEquals(listOf(1, 2, 3), sorted.map { it.id })
    }

    @Test
    fun list_search_is_case_insensitive_and_matches_partial_names() {
        val lists = listOf(
            list(1, "Favorites", 3),
            list(2, "Watchlist", 7),
            list(3, "Sci-Fi Favorites", 4),
        )

        assertEquals(
            listOf("Favorites", "Sci-Fi Favorites"),
            lists.filteredByListName("fAvOrItEs").map { it.name },
        )
    }

    @Test
    fun blank_list_search_keeps_everything() {
        val lists = listOf(list(1, "Favorites", 3), list(2, "Watchlist", 7))

        assertEquals(lists, lists.filteredByListName("  "))
        assertTrue(lists.filteredByListName("missing").isEmpty())
    }
}
