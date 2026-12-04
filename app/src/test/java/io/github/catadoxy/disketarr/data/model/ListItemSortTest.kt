package io.github.catadoxy.disketarr.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The list-detail sort menu only offers orders the items endpoint accepts. */
class ListItemSortTest {

    @Test
    fun custom_sends_no_sort_parameter_so_floppy_uses_its_saved_order() {
        assertEquals(ListItemSort.CUSTOM, ListItemSort.DEFAULT)
        assertNull(ListItemSort.CUSTOM.apiValue)
    }

    @Test
    fun title_and_rating_use_the_endpoints_field_direction_values() {
        assertEquals("title_asc", ListItemSort.TITLE.apiValue)
        assertEquals("score_desc", ListItemSort.RATING.apiValue)
    }

    @Test
    fun every_option_has_a_label() {
        ListItemSort.entries.forEach { sort ->
            assertTrue(sort.label.isNotBlank())
        }
    }
}
