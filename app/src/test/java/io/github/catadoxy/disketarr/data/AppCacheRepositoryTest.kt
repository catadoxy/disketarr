package io.github.catadoxy.disketarr.data

import io.github.catadoxy.disketarr.data.model.StatisticsOverview
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Statistics must be cached per selected range, not as one shared payload. */
class AppCacheRepositoryTest {

    @Test
    fun keeps_statistics_for_each_range_separate() {
        val cache = AppCacheRepository()
        val today = StatisticsOverview(
            rangeName = "Today",
            types = listOf(StatisticsOverview.TypeStats(type = "tv", label = "Shows", tracked = 1)),
        )
        val week = StatisticsOverview(
            rangeName = "Last 7 Days",
            types = listOf(StatisticsOverview.TypeStats(type = "movie", label = "Movies", tracked = 2)),
        )

        cache.putStatistics(today, "preset|Today", now = 1_000L)
        cache.putStatistics(week, "preset|Last 7 Days", now = 2_000L)

        assertEquals("Today", cache.statistics("preset|Today")?.value?.rangeName)
        assertEquals("Last 7 Days", cache.statistics("preset|Last 7 Days")?.value?.rangeName)
        assertEquals(1_000L, cache.statistics("preset|Today")?.at)
        assertEquals(2_000L, cache.statistics("preset|Last 7 Days")?.at)
        assertNull(cache.statistics("preset|Yesterday"))
    }

    @Test
    fun no_arg_statistics_still_uses_the_default_key() {
        val cache = AppCacheRepository()
        val overview = StatisticsOverview(rangeName = "All Time")

        cache.putStatistics(overview, now = 1_000L)

        assertEquals("All Time", cache.statistics()?.value?.rangeName)
        assertEquals(1_000L, cache.statistics()?.at)
    }
}
