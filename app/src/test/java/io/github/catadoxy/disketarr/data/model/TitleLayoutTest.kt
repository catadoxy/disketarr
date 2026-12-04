package io.github.catadoxy.disketarr.data.model

import org.junit.Assert.assertEquals
import org.junit.Test

class TitleLayoutTest {

    @Test
    fun default_is_list_and_unknown_values_fall_back() {
        assertEquals(TitleLayout.LIST, TitleLayout.DEFAULT)
        assertEquals(TitleLayout.LIST, TitleLayout.fromStorage(null))
        assertEquals(TitleLayout.LIST, TitleLayout.fromStorage(""))
        assertEquals(TitleLayout.LIST, TitleLayout.fromStorage("unexpected"))
    }

    @Test
    fun stored_values_round_trip() {
        TitleLayout.entries.forEach { layout ->
            assertEquals(layout, TitleLayout.fromStorage(layout.name))
        }
    }

    @Test
    fun explicit_default_is_used_for_missing_or_unknown_values() {
        assertEquals(TitleLayout.GRID, TitleLayout.fromStorage(null, TitleLayout.GRID))
        assertEquals(TitleLayout.GRID, TitleLayout.fromStorage("unknown", TitleLayout.GRID))
    }

    @Test
    fun grid_columns_default_to_auto_and_round_trip() {
        assertEquals(TitleGridColumns.AUTO, TitleGridColumns.DEFAULT)
        assertEquals(TitleGridColumns.AUTO, TitleGridColumns.fromStorage(null))
        assertEquals(TitleGridColumns.AUTO, TitleGridColumns.fromStorage("unknown"))
        TitleGridColumns.entries.forEach { columns ->
            assertEquals(columns, TitleGridColumns.fromStorage(columns.name))
        }
    }
}
