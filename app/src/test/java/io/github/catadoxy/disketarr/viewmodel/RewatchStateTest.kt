package io.github.catadoxy.disketarr.viewmodel

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import io.github.catadoxy.disketarr.data.model.RewatchProgress
import io.github.catadoxy.disketarr.data.model.RewatchState
import io.github.catadoxy.disketarr.data.model.SeasonEpisode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The rewatch contract (Floppy v26.12.10): `.../rewatch/` answers with the
 * current run plus a separate lifetime count, and older payloads must degrade
 * to "no run" instead of failing the details screen.
 */
class RewatchStateTest {

    private val adapter = Moshi.Builder()
        .add(KotlinJsonAdapterFactory())
        .build()
        .adapter(RewatchState::class.java)

    @Test
    fun an_explicit_pass_parses_with_its_run_identity() {
        val state = adapter.fromJson(
            """
            {
              "media": {"media_type": "tv", "source": "tmdb", "media_id": "2291"},
              "scope": "season",
              "active": true,
              "kind": "explicit",
              "started_at": "2026-08-01T00:00:00+00:00",
              "run_key": "abc123",
              "season_numbers": [1],
              "rewatch": {"watched": 1, "total": 3, "percent": 33},
              "lifetime": {"watched": 3, "total": 3, "percent": 100},
              "catalogue_unavailable": false,
              "already_active": false,
              "skipped_season_numbers": []
            }
            """.trimIndent(),
        )!!

        assertTrue(state.active)
        assertTrue(state.isExplicit)
        assertFalse(state.isInferred)
        assertEquals("abc123", state.runKey)
        assertEquals(listOf(1), state.seasonNumbers)
        assertEquals(RewatchProgress(1, 3, 33), state.rewatch)
        assertEquals(100, state.lifetime?.percent)
        assertTrue(state.actionable)
        assertFalse(state.isFinished)
    }

    @Test
    fun an_inactive_answer_keeps_lifetime_separate_from_the_pass() {
        val state = adapter.fromJson(
            """
            {
              "active": false,
              "kind": null,
              "started_at": null,
              "run_key": null,
              "season_numbers": [],
              "rewatch": null,
              "lifetime": {"watched": 6, "total": 6, "percent": 100},
              "catalogue_unavailable": false
            }
            """.trimIndent(),
        )!!

        assertFalse(state.active)
        assertNull(state.kind)
        assertNull(state.rewatch)
        assertEquals(100, state.lifetime?.percent)
        assertFalse(state.actionable)
        assertFalse(state.isFinished)
    }

    @Test
    fun a_payload_with_missing_fields_still_decodes_to_no_run() {
        val state = adapter.fromJson("{}")!!

        assertFalse(state.active)
        assertEquals(emptyList<Int>(), state.seasonNumbers)
        assertNull(state.runKey)
        assertFalse(state.catalogueUnavailable)
    }

    @Test
    fun a_fully_replayed_run_reads_as_finished_not_actionable() {
        // One finished season can still read as an active inferred run while a
        // show-level replay continues elsewhere; it must offer no actions.
        val state = RewatchState(
            active = true,
            kind = "inferred",
            rewatch = RewatchProgress(watched = 3, total = 3, percent = 100),
        )

        assertTrue(state.isFinished)
        assertFalse(state.actionable)
    }

    @Test
    fun an_unknown_total_is_neither_finished_nor_zero_progress() {
        val state = RewatchState(
            active = true,
            kind = "explicit",
            rewatch = RewatchProgress(watched = 0, total = null, percent = null),
        )

        assertTrue(state.actionable)
        assertFalse(state.isFinished)
    }

    @Test
    fun the_toggle_uses_watched_once_outside_a_pass() {
        val episode = SeasonEpisode(episodeNumber = 1, watched = true, rewatched = true)

        assertTrue(episodeToggleWatched(episode, seasonRewatch = null))
        assertTrue(
            episodeToggleWatched(
                episode,
                seasonRewatch = RewatchState(
                    active = true,
                    kind = "inferred",
                    rewatch = RewatchProgress(3, 3, 100),
                ),
            )
        )
    }

    @Test
    fun the_toggle_uses_in_pass_state_while_a_pass_is_open() {
        val open = RewatchState(
            active = true,
            kind = "explicit",
            rewatch = RewatchProgress(watched = 0, total = 3, percent = 0),
        )
        // Watched in an earlier pass, not yet in this one: tap must log the
        // rewatch play, not delete the original.
        val watchedOnce = SeasonEpisode(episodeNumber = 1, watched = true, rewatched = false)
        val doneAgain = SeasonEpisode(episodeNumber = 2, watched = true, rewatched = true)
        val neverWatched = SeasonEpisode(episodeNumber = 3, watched = false, rewatched = false)

        assertFalse(episodeToggleWatched(watchedOnce, open))
        assertTrue(episodeToggleWatched(doneAgain, open))
        assertFalse(episodeToggleWatched(neverWatched, open))
    }

    @Test
    fun rewatched_episodes_come_from_the_progress_card_model() {
        val payload = linkedMapOf<String, Any?>(
            "model" to linkedMapOf(
                "seasons" to listOf(
                    linkedMapOf(
                        "number" to 1,
                        "episodes" to listOf(
                            linkedMapOf("number" to 1, "rewatched" to true),
                            linkedMapOf("number" to 2, "rewatched" to false),
                            linkedMapOf("number" to 3.0, "rewatched" to true),
                            linkedMapOf("number" to 4),
                        ),
                    ),
                    linkedMapOf(
                        "number" to 2,
                        "episodes" to listOf(
                            linkedMapOf("number" to 1, "rewatched" to true),
                        ),
                    ),
                ),
            ),
        )

        assertEquals(setOf(1 to 1, 1 to 3, 2 to 1), payload.asRewatchedEpisodes())
    }

    @Test
    fun rewatched_parsing_degrades_to_empty_on_foreign_shapes() {
        assertEquals(emptySet<Pair<Int, Int>>(), null.asRewatchedEpisodes())
        assertEquals(emptySet<Pair<Int, Int>>(), linkedMapOf<String, Any?>().asRewatchedEpisodes())
        assertEquals(
            emptySet<Pair<Int, Int>>(),
            linkedMapOf<String, Any?>("model" to linkedMapOf("seasons" to "nope")).asRewatchedEpisodes(),
        )
    }

    @Test
    fun bad_request_messages_follow_floppys_error_codes() {
        assertEquals(
            "Every episode is already watched from that date.",
            rewatchBadRequestMessage("""{"code":"rewatch_already_complete"}""", 400),
        )
        assertEquals(
            "Enter a rewatch start date in the past.",
            rewatchBadRequestMessage("""{"code":"invalid_rewatch_start"}""", 400),
        )
        assertEquals(
            "Rewatch action failed: HTTP 400",
            rewatchBadRequestMessage("""{"code":"something_else"}""", 400),
        )
        assertEquals("Rewatch action failed: HTTP 400", rewatchBadRequestMessage(null, 400))
        assertEquals("Rewatch action failed: HTTP 418", rewatchBadRequestMessage("not json", 418))
    }
}
