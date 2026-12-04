package io.github.catadoxy.disketarr.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ListAddPolicyTest {

    @Test
    fun tmdb_anime_is_a_tv_item_but_mal_anime_stays_anime() {
        val tmdbAnime = result(mediaType = "anime", source = "tmdb")
        val malAnime = result(mediaType = "anime", source = "mal")

        assertEquals("tv", tmdbAnime.listAddMediaType())
        assertEquals("anime", malAnime.listAddMediaType())
    }

    @Test
    fun season_and_episode_hits_use_the_tv_route() {
        assertEquals("tv", result(mediaType = "season").listAddMediaType())
        assertEquals("tv", result(mediaType = "episode").listAddMediaType())
    }

    @Test
    fun searched_library_picks_the_tmdb_anime_and_movie_copy() {
        val untracked = result(mediaType = "anime", source = "tmdb")

        assertEquals("anime", untracked.listAddLibrary("anime"))
        assertEquals("movie", result(mediaType = "movie").listAddLibrary("movie"))
    }

    @Test
    fun tv_and_other_catalogues_leave_the_library_off() {
        val untrackedTv = result(mediaType = "tv")
        val manga = result(mediaType = "manga", source = "mal")

        assertNull(untrackedTv.listAddLibrary("tv"))
        assertNull(manga.listAddLibrary("tv"))
    }

    @Test
    fun a_tracked_library_wins_over_the_search_tab() {
        val tracked = result(mediaType = "tv", libraryMediaType = "anime")

        assertEquals("anime", tracked.listAddLibrary("tv"))
    }

    @Test
    fun add_key_distinguishes_library_copies() {
        val tvCopy = result(mediaType = "tv", libraryMediaType = "tv")
        val animeCopy = tvCopy.copy(libraryMediaType = "anime")

        assertTrue(tvCopy.listAddKey() != animeCopy.listAddKey())
    }

    @Test
    fun a_hit_without_ids_cannot_be_added() {
        assertTrue(result(mediaId = "81723").canAddToList())
        assertTrue(!result(mediaId = "").canAddToList())
        assertTrue(!result(source = "").canAddToList())
    }

    private fun result(
        mediaType: String = "movie",
        source: String = "tmdb",
        mediaId: String = "603",
        libraryMediaType: String? = null,
    ) = SearchResult(
        mediaId = mediaId,
        source = source,
        mediaType = mediaType,
        libraryMediaType = libraryMediaType,
    )
}
