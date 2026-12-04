package io.github.catadoxy.disketarr.data.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UntrackPolicyTest {

    private fun detail(
        status: Int,
        progress: Double? = 0.0,
        entries: Int = 1,
        consumptionsNumber: Int? = null,
    ): MediaDetail = MediaDetail(
        consumptions = List(entries) { index ->
            Consumption(
                consumptionId = index + 1,
                status = status,
                progress = progress,
            )
        },
        consumptionsNumber = consumptionsNumber ?: entries,
    )

    @Test
    fun untracked_title_is_not_safe_to_untrack() {
        assertFalse(MediaDetail().isSafeToUntrack())
    }

    @Test
    fun planned_title_with_no_plays_is_safe_to_untrack() {
        assertTrue(detail(MediaStatus.PLANNING).isSafeToUntrack())
    }

    @Test
    fun planned_title_with_null_progress_is_safe_to_untrack() {
        assertTrue(detail(MediaStatus.PLANNING, progress = null).isSafeToUntrack())
    }

    @Test
    fun planned_title_with_progress_is_not_safe_to_untrack() {
        assertFalse(detail(MediaStatus.PLANNING, progress = 1.0).isSafeToUntrack())
    }

    @Test
    fun planned_title_with_history_is_not_safe_to_untrack() {
        assertFalse(detail(MediaStatus.PLANNING, entries = 2).isSafeToUntrack())
    }

    @Test
    fun planned_title_with_a_score_is_not_safe_to_untrack() {
        assertFalse(
            MediaDetail(
                consumptions = listOf(
                    Consumption(
                        consumptionId = 1,
                        status = MediaStatus.PLANNING,
                        progress = 0.0,
                        score = 8.0,
                    ),
                ),
                consumptionsNumber = 1,
            ).isSafeToUntrack(),
        )
    }

    @Test
    fun planned_title_with_watch_dates_is_not_safe_to_untrack() {
        assertFalse(
            MediaDetail(
                consumptions = listOf(
                    Consumption(
                        consumptionId = 1,
                        status = MediaStatus.PLANNING,
                        progress = 0.0,
                        startDate = "2026-01-01",
                    ),
                ),
                consumptionsNumber = 1,
            ).isSafeToUntrack(),
        )
    }

    @Test
    fun reported_history_count_blocks_untrack_even_when_list_is_short() {
        assertFalse(
            detail(
                status = MediaStatus.PLANNING,
                entries = 1,
                consumptionsNumber = 3,
            ).isSafeToUntrack(),
        )
    }

    @Test
    fun watched_statuses_are_not_safe_to_untrack() {
        listOf(
            MediaStatus.IN_PROGRESS,
            MediaStatus.PAUSED,
            MediaStatus.COMPLETED,
            MediaStatus.DROPPED,
        ).forEach { status ->
            assertFalse(detail(status).isSafeToUntrack())
        }
    }
}
