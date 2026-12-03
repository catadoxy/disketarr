package io.github.catadoxy.disketarr.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BottomNavTest {

    @Test
    fun default_order_keeps_lists_before_stats_and_settings() {
        assertEquals(
            listOf(
                BottomNav.TV,
                BottomNav.MOVIE,
                BottomNav.ANIME,
                BottomNav.LISTS,
                BottomNav.STATISTICS,
                BottomNav.SETTINGS,
            ),
            BottomNav.normalize(BottomNav.DEFAULT),
        )
    }

    @Test
    fun normalize_keeps_user_order_and_appends_missing_destinations() {
        val normalized = BottomNav.normalize(
            listOf(BottomNav.LISTS, BottomNav.MOVIE, BottomNav.LISTS, "unknown"),
        )

        assertEquals(BottomNav.LISTS, normalized.first())
        assertEquals(BottomNav.MOVIE, normalized[1])
        assertEquals(BottomNav.ALL.toSet(), normalized.toSet())
        assertEquals(BottomNav.ALL.size, normalized.size)
    }

    @Test
    fun settings_is_pinned_last_even_when_supplied_first() {
        val normalized = BottomNav.normalize(
            listOf(BottomNav.SETTINGS, BottomNav.MOVIE, BottomNav.TV),
        )

        assertEquals(BottomNav.MOVIE, normalized.first())
        assertEquals(BottomNav.SETTINGS, normalized.last())
        assertEquals(BottomNav.ALL.toSet(), normalized.toSet())
        assertEquals(BottomNav.ALL.size, normalized.size)
    }

    @Test
    fun categories_are_only_the_library_tabs() {
        assertTrue(BottomNav.TV in BottomNav.CATEGORIES)
        assertTrue(BottomNav.MOVIE in BottomNav.CATEGORIES)
        assertTrue(BottomNav.ANIME in BottomNav.CATEGORIES)
        assertEquals(false, BottomNav.LISTS in BottomNav.CATEGORIES)
        assertEquals(false, BottomNav.STATISTICS in BottomNav.CATEGORIES)
        assertEquals(false, BottomNav.SETTINGS in BottomNav.CATEGORIES)
    }
}
