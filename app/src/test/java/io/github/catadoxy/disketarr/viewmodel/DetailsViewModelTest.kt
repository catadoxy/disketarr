package io.github.catadoxy.disketarr.viewmodel

import io.github.catadoxy.disketarr.data.model.LibraryType
import io.github.catadoxy.disketarr.data.model.MediaDetail
import io.github.catadoxy.disketarr.data.model.MediaStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Floppy keeps one tracked entry per *library*, so the library is part of
 * every request. These guard the mapping between the app's media types and
 * Floppy's libraries - getting it wrong files an anime in the TV library,
 * where it shows up in the Shows tab instead of the Anime one.
 */
class LibraryTypeTest {

    @Test
    fun anime_is_its_own_library_even_though_the_item_is_a_tv_show() {
        // A TMDB anime is a "tv" item that lives in the Anime library.
        assertEquals(LibraryType.ANIME, LibraryType.forMediaType("anime"))
        assertEquals(LibraryType.TV, LibraryType.forMediaType("tv"))
        assertEquals(LibraryType.MOVIE, LibraryType.forMediaType("movie"))
    }

    @Test
    fun only_floppys_libraries_are_accepted() {
        assertTrue(LibraryType.isSupported("anime"))
        assertTrue(LibraryType.isSupported("TV"))
        assertTrue(LibraryType.isSupported("season"))
        assertEquals(false, LibraryType.isSupported("manga"))
        assertEquals(false, LibraryType.isSupported(null))
        assertEquals(false, LibraryType.isSupported(""))
    }

    /**
     * Floppy's `media_type` filter is about the item, not the library, so the
     * app has to ask for the item types a library can hold and then filter by
     * the library itself.
     */
    /**
     * A show's seasons and episodes live in their own library, not in the one
     * of the show: a TV show's seasons are in the TV Seasons library and its
     * episodes in the episode library, while an anime keeps everything in the
     * Anime library. Asking for the wrong one hides the watched state.
     */
    @Test
    fun seasons_and_episodes_are_asked_for_in_their_own_library() {
        assertEquals(LibraryType.SEASON, LibraryType.seasonLibrary(LibraryType.TV))
        assertEquals(LibraryType.EPISODE, LibraryType.episodeLibrary(LibraryType.TV))
        assertEquals(LibraryType.ANIME, LibraryType.seasonLibrary(LibraryType.ANIME))
        assertEquals(LibraryType.ANIME, LibraryType.episodeLibrary(LibraryType.ANIME))
        assertNull(LibraryType.seasonLibrary(LibraryType.MOVIE))
        assertNull(LibraryType.episodeLibrary(LibraryType.MOVIE))
    }

    @Test
    fun only_the_anime_library_has_to_be_asked_for_by_name() {
        // The detail routes name the library, so every library is sent.
        assertEquals("anime", LibraryType.apiParam("Anime"))
        assertEquals("tv", LibraryType.apiParam("TV"))
        assertEquals("movie", LibraryType.apiParam("movie"))
        assertNull(LibraryType.apiParam("manga"))
        assertNull(LibraryType.apiParam(null))
    }
}

class DetailsViewModelTest {

    @Test
    fun buildTrackRequest_keepsSourceAndMediaIdAndMapsMediaType() {
        val request = buildTrackRequest(
            mediaType = "movie",
            source = "tmdb",
            mediaId = "123",
            title = "Sample Movie",
            image = "https://example.com/poster.jpg",
            score = 8.5,
            status = 2,
            progress = 100.0,
        )

        assertEquals("tmdb", request.source)
        assertEquals("123", request.mediaId)
        assertEquals("movie", request.libraryMediaType)
        assertEquals(8.5, request.score ?: 0.0, 0.0)
        assertEquals(2, (request.status as? Number)?.toInt())
        assertEquals("https://example.com/poster.jpg", request.imageUrl)
    }

    @Test
    fun buildTrackRequest_does_not_send_a_relative_image_as_image_url() {
        // Floppy's form rejects a relative path in `image_url` and fails the
        // whole request, which used to surface as a bare HTTP 400 on rate.
        val request = buildTrackRequest(
            mediaType = "movie",
            source = "tmdb",
            mediaId = "123",
            image = "/api/v1/image/poster.jpg",
            status = MediaStatus.IN_PROGRESS,
            progress = 0.0,
        )

        assertNull(request.imageUrl)
        assertEquals("/api/v1/image/poster.jpg", request.image)
    }

    @Test
    fun buildTrackRequest_files_an_anime_in_the_anime_library() {
        // The item is a TMDB "tv" show, but the user is tracking it as anime:
        // the library decides which tab it shows up in.
        val request = buildTrackRequest(
            mediaType = "tv",
            source = "tmdb",
            mediaId = "253811",
            status = 1,
            progress = 0.0,
            libraryMediaType = LibraryType.ANIME,
        )

        assertEquals("anime", request.libraryMediaType)
    }

    @Test
    fun buildTrackRequest_carries_the_season_for_season_level_entries() {
        val request = buildTrackRequest(
            mediaType = "season",
            source = "tmdb",
            mediaId = "253811",
            seasonNumber = 2,
            status = 1,
            progress = 0.0,
            libraryMediaType = LibraryType.ANIME,
        )

        assertEquals(2, request.seasonNumber)
        assertEquals("anime", request.libraryMediaType)
    }

    @Test
    fun adding_a_title_does_not_copy_floppys_community_score_into_the_users_rating() {
        val detail = MediaDetail(
            id = 1,
            mediaId = "253811",
            source = "tmdb",
            mediaType = "tv",
            title = "Fool Night",
            score = 8.2, // Floppy's community score, not the user's rating.
            maxProgress = 12,
        )

        val request = buildNewConsumptionRequest(
            detail = detail,
            status = MediaStatus.PLANNING,
            progress = 0.0,
            library = LibraryType.TV,
        )

        assertNull(request.score)
        assertEquals("Fool Night", request.title)
        assertEquals("tv", request.libraryMediaType)
    }

    @Test
    fun rating_an_untracked_title_creates_a_statusless_entry() {
        val detail = MediaDetail(
            mediaId = "603",
            source = "tmdb",
            mediaType = "movie",
            title = "The Matrix",
        )

        val request = buildRatingRequest(detail, 5.0, LibraryType.MOVIE)

        assertEquals("", request.status)
        assertEquals(5.0, request.score ?: 0.0, 0.0)
        assertEquals(0.0, request.progress ?: -1.0, 0.0)
    }

    @Test
    fun a_movie_always_resolves_to_the_movie_library() {
        // The movie route implies its library, so callers often omit the hint.
        // Treating a missing hint as TV made list removals target TV.
        assertEquals(LibraryType.MOVIE, preferredLibraryFor("movie", ""))
        assertEquals(LibraryType.MOVIE, preferredLibraryFor("movie", LibraryType.TV))
    }

    @Test
    fun a_show_keeps_its_requested_library() {
        assertEquals(LibraryType.ANIME, preferredLibraryFor("tv", LibraryType.ANIME))
        assertEquals(LibraryType.TV, preferredLibraryFor("tv", ""))
    }

    @Test
    fun slider_float_noise_is_rounded_to_one_decimal() {
        assertEquals(8.5, normalizedRatingScore(8.500000953674316), 0.0)
        assertEquals(0.0, normalizedRatingScore(0.049), 0.0)
        assertEquals(10.0, normalizedRatingScore(9.96), 0.0)
    }
}
