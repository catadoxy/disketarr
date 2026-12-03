package io.github.catadoxy.disketarr.data.model

import org.junit.Assert.assertEquals
import org.junit.Test

/** The Lists screen stores the API value, which must survive a restart. */
class ListSortTest {

    @Test
    fun every_web_sort_option_has_a_distinct_api_value() {
        val values = ListSort.entries.map { it.apiValue }

        assertEquals(values.size, values.distinct().size)
        assertEquals(
            listOf("update_desc", "watched_desc", "name_asc", "items_desc", "new_desc"),
            values,
        )
    }

    @Test
    fun newest_first_is_the_default() {
        assertEquals(ListSort.NEWEST_FIRST, ListSort.DEFAULT)
        assertEquals(ListSort.NEWEST_FIRST, ListSort.fromApiValue(null))
        assertEquals(ListSort.NEWEST_FIRST, ListSort.fromApiValue("not_a_sort"))
    }

    @Test
    fun a_saved_api_value_maps_back_to_its_option() {
        ListSort.entries.forEach { sort ->
            assertEquals(sort, ListSort.fromApiValue(sort.apiValue))
        }
    }
}
