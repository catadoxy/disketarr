package io.github.catadoxy.disketarr.widget

import io.github.catadoxy.disketarr.data.model.MediaStatus
import io.github.catadoxy.disketarr.data.model.SearchResult
import io.github.catadoxy.disketarr.data.model.SeasonSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The Shows widget lists what can be watched now. A show whose aired episodes
 * are all watched but which has more still to come has nothing to offer, so it
 * is left out until the next episode is out.
 */
class WidgetShowFilterTest {

    @Test
    fun caught_up_shows_with_announced_episodes_are_left_out() {
        assertTrue(result(status = MediaStatus.IN_PROGRESS, episodesLeft = 0, totalLeft = 12).isCaughtUpWithUpcoming())
    }

    @Test
    fun a_show_with_something_to_watch_stays() {
        assertFalse(result(status = MediaStatus.IN_PROGRESS, episodesLeft = 2, totalLeft = 12).isCaughtUpWithUpcoming())
    }

    @Test
    fun an_in_progress_show_with_nothing_left_is_left_out() {
        // Nothing aired left to watch, whatever the announced total says:
        // both payloads can report total 0 despite a further unaired season.
        assertTrue(result(status = MediaStatus.IN_PROGRESS, episodesLeft = 0, totalLeft = 0).isCaughtUpWithUpcoming())
        assertTrue(result(status = MediaStatus.IN_PROGRESS, episodesLeft = 0, totalLeft = 12).isCaughtUpWithUpcoming())
    }

    @Test
    fun planned_shows_are_not_affected() {
        // A planned show has watched nothing, so it is not caught up - and the
        // "Planned only" filter is explicit about wanting it.
        assertFalse(result(status = MediaStatus.PLANNING, episodesLeft = 0, totalLeft = 12).isCaughtUpWithUpcoming())
    }

    @Test
    fun a_row_without_episode_counts_is_kept() {
        assertFalse(result(status = MediaStatus.IN_PROGRESS, episodesLeft = null, totalLeft = null).isCaughtUpWithUpcoming())
    }

    @Test
    fun season_counts_expose_an_unaired_announced_season() {
        // The list payload reports 0/0 here (Fallout-like): every aired
        // episode watched, next season announced but unaired. Only the
        // season rows carry the announced episode.
        val enriched = result(status = MediaStatus.IN_PROGRESS, episodesLeft = 0, totalLeft = 0)
            .withSeasonLeftCounts(
                listOf(
                    SeasonSummary(seasonNumber = 1, episodesLeft = 0, totalEpisodesLeft = 0),
                    SeasonSummary(seasonNumber = 2, episodesLeft = 0, totalEpisodesLeft = 0),
                    SeasonSummary(seasonNumber = 3, episodesLeft = 0, totalEpisodesLeft = 1),
                )
            )

        assertEquals(0, enriched.episodesLeft)
        assertEquals(1, enriched.totalEpisodesLeft)
        assertTrue(enriched.isCaughtUpWithUpcoming())
    }

    @Test
    fun season_counts_for_an_ended_show_stay_zero() {
        val enriched = result(status = MediaStatus.IN_PROGRESS, episodesLeft = 0, totalLeft = 0)
            .withSeasonLeftCounts(
                listOf(
                    SeasonSummary(seasonNumber = 1, episodesLeft = 0, totalEpisodesLeft = 0),
                    SeasonSummary(seasonNumber = 2, episodesLeft = 0, totalEpisodesLeft = 0),
                )
            )

        assertEquals(0, enriched.episodesLeft)
        assertEquals(0, enriched.totalEpisodesLeft)
        // Still hidden: an in-progress show with nothing aired left to watch
        // has no actionable next episode for the widget.
        assertTrue(enriched.isCaughtUpWithUpcoming())
    }

    @Test
    fun empty_summaries_leave_the_row_unchanged() {
        val row = result(status = MediaStatus.IN_PROGRESS, episodesLeft = 3, totalLeft = 5)

        assertEquals(row, row.withSeasonLeftCounts(emptyList()))
    }

    private fun result(status: Int, episodesLeft: Int?, totalLeft: Int?) = SearchResult(
        mediaId = "1",
        source = "tmdb",
        mediaType = "tv",
        title = "Title",
        status = status,
        episodesLeft = episodesLeft,
        totalEpisodesLeft = totalLeft,
    )
}
