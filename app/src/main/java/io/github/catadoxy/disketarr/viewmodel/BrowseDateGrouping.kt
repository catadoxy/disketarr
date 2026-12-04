package io.github.catadoxy.disketarr.viewmodel

import io.github.catadoxy.disketarr.data.model.SearchResult
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Watched-date windows for the History tab.
 *
 * These map onto the history endpoint's `start_date`/`end_date` parameters, so
 * the filter applies to the whole history - not just the page that has already
 * been downloaded.
 */
enum class HistoryDateFilter(val label: String) {
    ALL("All time"),
    TODAY("Today"),
    LAST_7_DAYS("Last 7 days"),
    LAST_30_DAYS("Last 30 days"),
    THIS_MONTH("This month"),
}

/** Inclusive watched-date bounds; either end may be open. */
internal data class BrowseDateRange(val start: LocalDate?, val end: LocalDate?)

internal fun HistoryDateFilter.range(today: LocalDate): BrowseDateRange = when (this) {
    HistoryDateFilter.ALL -> BrowseDateRange(start = null, end = null)
    HistoryDateFilter.TODAY -> BrowseDateRange(start = today, end = today)
    // "Last 7 days" includes today, so it reaches back six days.
    HistoryDateFilter.LAST_7_DAYS -> BrowseDateRange(start = today.minusDays(6), end = today)
    HistoryDateFilter.LAST_30_DAYS -> BrowseDateRange(start = today.minusDays(29), end = today)
    HistoryDateFilter.THIS_MONTH -> BrowseDateRange(start = today.withDayOfMonth(1), end = today)
}

/**
 * Which calendar months the Upcoming tab asks for.
 *
 * The calendar endpoint is month-based; there is no arbitrary date range, so
 * this is the only filter that genuinely narrows what the server returns.
 */
enum class UpcomingMonthFilter(val label: String) {
    THIS_AND_NEXT("This and next month"),
    THIS_MONTH("This month only"),
    NEXT_MONTH("Next month only"),
}

internal fun UpcomingMonthFilter.months(today: LocalDate): List<YearMonth> {
    val thisMonth = YearMonth.from(today)
    return when (this) {
        UpcomingMonthFilter.THIS_AND_NEXT -> listOf(thisMonth, thisMonth.plusMonths(1))
        UpcomingMonthFilter.THIS_MONTH -> listOf(thisMonth)
        UpcomingMonthFilter.NEXT_MONTH -> listOf(thisMonth.plusMonths(1))
    }
}

/**
 * One day's watched entries, or the leftover entries whose date could not be
 * parsed. [date] is null only for the leftover group.
 */
internal data class BrowseDateGroup(
    val date: LocalDate?,
    val label: String,
    val items: List<SearchResult>,
) {
    val key: String
        get() = date?.toString() ?: UNDATED_GROUP_KEY
}

internal const val UNDATED_GROUP_KEY = "undated"
internal const val UNDATED_GROUP_LABEL = "Unknown date"

private val GROUP_DATE_FORMAT: DateTimeFormatter =
    DateTimeFormatter.ofPattern("EEE, d MMM yyyy", Locale.ENGLISH)

/**
 * The watched/air date of a history or calendar row.
 *
 * Floppy can return an offset timestamp (`played_at_local`, the calendar's
 * `datetime`), a local timestamp or a plain date depending on the endpoint, so
 * all of them are accepted. An unparseable value is treated as undated rather
 * than dropping the row.
 */
internal fun parseBrowseDate(raw: String?): LocalDate? {
    val text = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    // Django can emit a space instead of the ISO `T` separator.
    val iso = text.replace(' ', 'T')
    return runCatching { OffsetDateTime.parse(iso).toLocalDate() }.getOrNull()
        ?: runCatching {
            Instant.parse(iso).atZone(ZoneId.systemDefault()).toLocalDate()
        }.getOrNull()
        ?: runCatching { LocalDateTime.parse(iso).toLocalDate() }.getOrNull()
        ?: runCatching { LocalDate.parse(text) }.getOrNull()
}

/**
 * Groups watched entries by their calendar day, keeping the server's order both
 * between and inside the groups. Undated entries are collected into one final
 * group so a missing date never hides a row.
 */
internal fun groupWatchedByDate(
    items: List<SearchResult>,
    today: LocalDate,
): List<BrowseDateGroup> {
    val dated = LinkedHashMap<LocalDate, MutableList<SearchResult>>()
    val undated = mutableListOf<SearchResult>()

    items.forEach { item ->
        val date = parseBrowseDate(item.lastWatchedAt)
        if (date == null) {
            undated += item
        } else {
            dated.getOrPut(date) { mutableListOf() } += item
        }
    }

    val groups = dated.map { (date, groupItems) ->
        BrowseDateGroup(
            date = date,
            label = dateGroupLabel(date, today),
            items = groupItems,
        )
    }.toMutableList()

    if (undated.isNotEmpty()) {
        groups += BrowseDateGroup(
            date = null,
            label = UNDATED_GROUP_LABEL,
            items = undated,
        )
    }
    return groups
}

internal fun dateGroupLabel(date: LocalDate, today: LocalDate): String = when (date) {
    today -> "Today"
    today.minusDays(1) -> "Yesterday"
    today.plusDays(1) -> "Tomorrow"
    else -> GROUP_DATE_FORMAT.format(date)
}
