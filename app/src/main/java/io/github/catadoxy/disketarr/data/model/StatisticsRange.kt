package io.github.catadoxy.disketarr.data.model

import java.time.LocalDate

/**
 * The date range requested from `/api/v1/statistics/overview/`.
 *
 * [Default] sends no range parameters, so Floppy applies the range saved in the
 * user's statistics preferences - the app's behaviour before range filtering
 * existed. A [Preset] is sent as `range_name` and resolved on the server (in the
 * account's timezone), while a [Custom] range is sent as inclusive
 * `start_date`/`end_date` values in `YYYY-MM-DD` form.
 */
sealed interface StatisticsRange {
    /**
     * Stable key for the app's statistics cache. Two selections with different
     * parameters must never share a cached payload.
     */
    val cacheKey: String

    /** Value for the endpoint's `range_name` query parameter, when preset. */
    val rangeName: String?
        get() = null

    /** Value for the endpoint's `start_date` query parameter, when custom. */
    val startDate: String?
        get() = null

    /** Value for the endpoint's `end_date` query parameter, when custom. */
    val endDate: String?
        get() = null

    data object Default : StatisticsRange {
        override val cacheKey: String = "default"
    }

    data class Preset(val name: String) : StatisticsRange {
        override val cacheKey: String = "preset|$name"
        override val rangeName: String = name
    }

    data class Custom(val start: LocalDate, val end: LocalDate) : StatisticsRange {
        init {
            require(!end.isBefore(start)) { "End date must not be before start date" }
        }

        override val cacheKey: String = "custom|$start|$end"
        override val startDate: String = start.toString()
        override val endDate: String = end.toString()
    }
}

/** Range names understood by Floppy's `range_name` query parameter. */
object StatisticsRanges {
    val PRESETS: List<String> = listOf(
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
    )
}
