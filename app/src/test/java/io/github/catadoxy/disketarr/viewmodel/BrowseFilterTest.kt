package io.github.catadoxy.disketarr.viewmodel

import io.github.catadoxy.disketarr.data.model.MediaStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowseFilterTest {

    @Test
    fun a_custom_rating_range_is_an_active_filter() {
        val exact = BrowseFilter(ratingMin = 7.0, ratingMax = 7.0)
        val range = BrowseFilter(ratingMin = 6.5, ratingMax = 8.0)

        assertTrue(exact.isActive)
        assertTrue(range.isActive)
        assertFalse(BrowseFilter().isActive)
    }

    @Test
    fun the_rating_max_changes_the_cache_key() {
        val minOnly = BrowseFilter(ratingMin = 5.0)
        val range = BrowseFilter(ratingMin = 5.0, ratingMax = 9.0)

        assertNotEquals(
            browseCacheKey("movie", "", minOnly, BrowseTab.WATCHED),
            browseCacheKey("movie", "", range, BrowseTab.WATCHED),
        )
    }

    @Test
    fun all_movie_history_statuses_exclude_planning() {
        assertEquals(
            listOf(
                MediaStatus.IN_PROGRESS.toString(),
                MediaStatus.PAUSED.toString(),
                MediaStatus.COMPLETED.toString(),
                MediaStatus.DROPPED.toString(),
            ),
            movieHistoryStatuses(null),
        )
    }

    @Test
    fun one_movie_history_status_is_sent_on_its_own() {
        assertEquals(
            listOf(MediaStatus.PAUSED.toString()),
            movieHistoryStatuses(MediaStatus.PAUSED.toString()),
        )
    }

    @Test
    fun the_default_movie_history_status_is_completed() {
        assertEquals(
            MediaStatus.COMPLETED.toString(),
            MOVIE_HISTORY_DEFAULT_STATUS,
        )
    }
}
