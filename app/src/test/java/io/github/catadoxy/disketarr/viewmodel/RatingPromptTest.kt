package io.github.catadoxy.disketarr.viewmodel

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import io.github.catadoxy.disketarr.data.model.EpisodeWatchRequest
import io.github.catadoxy.disketarr.data.model.LibraryType
import io.github.catadoxy.disketarr.data.model.MediaDetail
import io.github.catadoxy.disketarr.data.model.MediaStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Issue #34 plumbing: the values collected by the rating prompt must reach
 * the write payloads, and a plain (skipped) mark must send no score at all —
 * Floppy reads a present-but-null episode score as "clear the rating".
 */
class RatingPromptTest {

    private val episodeWatchAdapter = Moshi.Builder()
        .add(KotlinJsonAdapterFactory())
        .build()
        .adapter(EpisodeWatchRequest::class.java)

    @Test
    fun an_episode_watch_without_a_rating_sends_no_score_key() {
        assertEquals("{}", episodeWatchAdapter.toJson(EpisodeWatchRequest(score = null)))
    }

    @Test
    fun an_episode_watch_with_a_rating_sends_only_the_score() {
        assertEquals(
            """{"score":8.5}""",
            episodeWatchAdapter.toJson(EpisodeWatchRequest(score = 8.5)),
        )
    }

    @Test
    fun a_new_consumption_carries_the_prompt_rating_and_notes() {
        val detail = MediaDetail(
            mediaId = "603",
            source = "tmdb",
            mediaType = "movie",
            title = "The Matrix",
        )

        val request = buildNewConsumptionRequest(
            detail = detail,
            status = MediaStatus.COMPLETED,
            progress = 100.0,
            library = LibraryType.MOVIE,
            score = 9.0,
            notes = "Still holds up",
        )

        assertEquals(9.0, request.score)
        assertEquals("Still holds up", request.notes)
        assertEquals(MediaStatus.COMPLETED, request.status)
        assertEquals(LibraryType.MOVIE, request.libraryMediaType)
    }

    @Test
    fun a_plain_mark_leaves_score_and_notes_unset() {
        val detail = MediaDetail(
            mediaId = "603",
            source = "tmdb",
            mediaType = "movie",
            title = "The Matrix",
        )

        val request = buildNewConsumptionRequest(
            detail = detail,
            status = MediaStatus.COMPLETED,
            progress = 100.0,
            library = LibraryType.MOVIE,
        )

        assertNull(request.score)
        assertNull(request.notes)
    }
}
