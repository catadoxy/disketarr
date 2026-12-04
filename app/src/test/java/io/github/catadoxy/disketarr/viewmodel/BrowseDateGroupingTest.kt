package io.github.catadoxy.disketarr.viewmodel

import io.github.catadoxy.disketarr.data.model.SearchResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

/**
 * The History and Upcoming tabs group diary rows by day, and their filters map
 * onto the endpoints' date parameters. These tests pin both behaviours without
 * needing a server.
 */
class BrowseDateGroupingTest {

    private val today = LocalDate.of(2026, 10, 16)

    @Test
    fun history_date_filters_map_to_inclusive_ranges() {
        assertEquals(BrowseDateRange(null, null), HistoryDateFilter.ALL.range(today))
        assertEquals(
            BrowseDateRange(today, today),
            HistoryDateFilter.TODAY.range(today),
        )
        // Seven days including today means today minus six.
        assertEquals(
            BrowseDateRange(LocalDate.of(2026, 10, 10), today),
            HistoryDateFilter.LAST_7_DAYS.range(today),
        )
        assertEquals(
            BrowseDateRange(LocalDate.of(2026, 9, 17), today),
            HistoryDateFilter.LAST_30_DAYS.range(today),
        )
        assertEquals(
            BrowseDateRange(LocalDate.of(2026, 10, 1), today),
            HistoryDateFilter.THIS_MONTH.range(today),
        )
    }

    @Test
    fun upcoming_windows_select_the_months_to_fetch() {
        val thisMonth = YearMonth.of(2026, 10)
        val nextMonth = YearMonth.of(2026, 11)

        assertEquals(
            listOf(thisMonth, nextMonth),
            UpcomingMonthFilter.THIS_AND_NEXT.months(today),
        )
        assertEquals(listOf(thisMonth), UpcomingMonthFilter.THIS_MONTH.months(today))
        assertEquals(listOf(nextMonth), UpcomingMonthFilter.NEXT_MONTH.months(today))
    }

    @Test
    fun watched_dates_accept_the_shapes_the_endpoints_return() {
        assertEquals(
            LocalDate.of(2026, 10, 16),
            parseBrowseDate("2026-10-16T15:14:34.650580+03:00"),
        )
        assertEquals(
            LocalDate.of(2026, 10, 18),
            parseBrowseDate("2026-10-18T11:30:00Z"),
        )
        assertEquals(
            LocalDate.of(2026, 10, 16),
            parseBrowseDate("2026-10-16T15:14:34"),
        )
        assertEquals(LocalDate.of(2026, 10, 16), parseBrowseDate("2026-10-16"))
        assertNull(parseBrowseDate(null))
        assertNull(parseBrowseDate(""))
        assertNull(parseBrowseDate("not a date"))
    }

    @Test
    fun entries_group_by_day_in_server_order() {
        val firstToday = item("2316", "2026-10-16T15:14:34+03:00")
        val yesterday = item("100", "2026-10-15T20:00:00+03:00")
        val secondToday = item("2316", "2026-10-16T09:00:00+03:00")

        val groups = groupWatchedByDate(listOf(firstToday, yesterday, secondToday), today)

        assertEquals(listOf("Today", "Yesterday"), groups.map { it.label })
        assertEquals(listOf("2316", "2316"), groups[0].items.map { it.mediaId })
        assertEquals(listOf("100"), groups[1].items.map { it.mediaId })
        assertEquals("2026-10-16", groups[0].key)
        assertEquals("2026-10-15", groups[1].key)
    }

    @Test
    fun undated_entries_are_kept_in_one_final_group() {
        val dated = item("1", "2026-10-16T12:00:00+03:00")
        val undatedFirst = item("2", null)
        val undatedSecond = item("3", "junk")

        val groups = groupWatchedByDate(listOf(undatedFirst, dated, undatedSecond), today)

        assertEquals(2, groups.size)
        assertEquals("Today", groups[0].label)
        assertEquals(UNDATED_GROUP_LABEL, groups[1].label)
        assertNull(groups[1].date)
        assertEquals(UNDATED_GROUP_KEY, groups[1].key)
        assertEquals(listOf("2", "3"), groups[1].items.map { it.mediaId })
    }

    @Test
    fun older_dates_use_the_short_label_and_tomorrow_is_named() {
        assertEquals("Tomorrow", dateGroupLabel(today.plusDays(1), today))
        assertEquals("Fri, 16 Oct 2026", dateGroupLabel(today, today.plusDays(10)))
    }

    private fun item(mediaId: String, watchedAt: String?) = SearchResult(
        mediaId = mediaId,
        source = "tmdb",
        mediaType = "episode",
        title = "Episode $mediaId",
        lastWatchedAt = watchedAt,
    )
}
