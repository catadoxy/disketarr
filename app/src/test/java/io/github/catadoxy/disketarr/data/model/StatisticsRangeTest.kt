package io.github.catadoxy.disketarr.data.model

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

/** Mapping from the Statistics range picker to Floppy's query parameters. */
class StatisticsRangeTest {

    @Test
    fun predefined_ranges_match_floppys_names_in_order() {
        assertEquals(
            listOf(
                "Today",
                "Yesterday",
                "This Week",
                "Last 7 Days",
                "This Month",
                "Last 30 Days",
                "Last 90 Days",
                "This Year",
                "Last 6 Months",
                "Last 12 Months",
                "All Time",
            ),
            StatisticsRanges.PRESETS,
        )
    }

    @Test
    fun default_leaves_every_range_parameter_unset() {
        val range = StatisticsRange.Default

        assertNull(range.rangeName)
        assertNull(range.startDate)
        assertNull(range.endDate)
        assertEquals("default", range.cacheKey)
    }

    @Test
    fun preset_sends_only_range_name() {
        val range = StatisticsRange.Preset("Last 7 Days")

        assertEquals("Last 7 Days", range.rangeName)
        assertNull(range.startDate)
        assertNull(range.endDate)
        assertEquals("preset|Last 7 Days", range.cacheKey)
    }

    @Test
    fun custom_sends_inclusive_iso_dates() {
        val range = StatisticsRange.Custom(
            start = LocalDate.of(2026, 2, 1),
            end = LocalDate.of(2026, 2, 28),
        )

        assertNull(range.rangeName)
        assertEquals("2026-02-01", range.startDate)
        assertEquals("2026-02-28", range.endDate)
        assertEquals("custom|2026-02-01|2026-02-28", range.cacheKey)
    }

    @Test
    fun cache_keys_are_distinct_for_ranges_and_dates() {
        val keys = setOf(
            StatisticsRange.Default.cacheKey,
            StatisticsRange.Preset("Today").cacheKey,
            StatisticsRange.Preset("Yesterday").cacheKey,
            StatisticsRange.Custom(LocalDate.of(2026, 2, 1), LocalDate.of(2026, 2, 2)).cacheKey,
            StatisticsRange.Custom(LocalDate.of(2026, 2, 1), LocalDate.of(2026, 2, 3)).cacheKey,
        )

        assertEquals(5, keys.size)
    }

    @Test
    fun custom_range_rejects_end_before_start() {
        assertThrows(IllegalArgumentException::class.java) {
            StatisticsRange.Custom(
                start = LocalDate.of(2026, 2, 2),
                end = LocalDate.of(2026, 2, 1),
            )
        }
    }

    @Test
    fun custom_range_allows_a_single_day() {
        val day = LocalDate.of(2026, 2, 1)
        val range = StatisticsRange.Custom(start = day, end = day)

        assertEquals("2026-02-01", range.startDate)
        assertEquals("2026-02-01", range.endDate)
    }
}
