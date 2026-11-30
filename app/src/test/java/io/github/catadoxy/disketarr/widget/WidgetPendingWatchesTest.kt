package io.github.catadoxy.disketarr.widget

import io.github.catadoxy.disketarr.data.model.LibraryType
import io.github.catadoxy.disketarr.data.model.NextEpisode
import io.github.catadoxy.disketarr.data.model.SearchResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The widget hides a row as soon as its check is tapped and only then sends the
 * API call. The row has to stay hidden while that call is in flight, without
 * hiding the same episode in another library or the next episode.
 */
class WidgetPendingWatchesTest {

    @Test
    fun a_watch_is_scoped_by_library_and_episode() {
        val tv = widgetWatchKey("tmdb", "253811", LibraryType.TV, 1, 5)
        val anime = widgetWatchKey("tmdb", "253811", LibraryType.ANIME, 1, 5)
        val nextEpisode = widgetWatchKey("tmdb", "253811", LibraryType.TV, 1, 6)

        assertEquals(tv, widgetWatchKey("tmdb", "253811", "TV", 1, 5))
        assertNotEquals(tv, anime)
        assertNotEquals(tv, nextEpisode)
    }

    @Test
    fun a_row_without_a_library_is_the_tv_copy() {
        assertEquals(
            widgetWatchKey("tmdb", "253811", LibraryType.TV, 2, 3),
            widgetWatchKey("tmdb", "253811", null, 2, 3),
        )
    }

    @Test
    fun the_pending_episode_is_filtered_out() {
        val row = row(library = LibraryType.ANIME, season = 2, episode = 3)
        val pending = setOf(widgetWatchKey("tmdb", "253811", LibraryType.ANIME, 2, 3))

        assertTrue(row.matchesPendingWatch(pending))
    }

    @Test
    fun another_library_or_episode_is_not_filtered() {
        val row = row(library = LibraryType.ANIME, season = 2, episode = 3)

        assertFalse(
            row.matchesPendingWatch(
                setOf(widgetWatchKey("tmdb", "253811", LibraryType.TV, 2, 3)),
            ),
        )
        assertFalse(
            row.matchesPendingWatch(
                setOf(widgetWatchKey("tmdb", "253811", LibraryType.ANIME, 2, 4)),
            ),
        )
        assertFalse(row.matchesPendingWatch(emptySet()))
    }

    @Test
    fun a_row_without_a_next_episode_has_nothing_to_hide() {
        val row = row(library = LibraryType.TV, season = null, episode = null)

        assertFalse(row.matchesPendingWatch(setOf("anything")))
    }

    private fun row(library: String, season: Int?, episode: Int?) = SearchResult(
        source = "tmdb",
        mediaId = "253811",
        mediaType = "tv",
        libraryMediaType = library,
        nextEpisode = NextEpisode(seasonNumber = season, episodeNumber = episode),
    )
}
