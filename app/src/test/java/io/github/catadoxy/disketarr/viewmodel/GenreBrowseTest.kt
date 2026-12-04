package io.github.catadoxy.disketarr.viewmodel

import io.github.catadoxy.disketarr.data.model.SearchResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GenreBrowseTest {

    private fun result(mediaType: String) = SearchResult(mediaType = mediaType)

    @Test
    fun keeps_only_movie_tv_and_anime_rows_in_order() {
        val rows = listOf(
            result("book"),
            result("movie"),
            result("tv"),
            result("game"),
            result("anime"),
            result("season"),
        )

        assertEquals(
            listOf("movie", "tv", "anime"),
            rows.forGenreBrowse().map { it.mediaType },
        )
    }

    @Test
    fun media_type_matching_is_case_insensitive() {
        assertEquals(listOf("TV"), listOf(result("TV")).forGenreBrowse().map { it.mediaType })
    }

    @Test
    fun unrelated_media_types_are_filtered_out() {
        val rows = listOf(result("book"), result("game"), result("comic"))

        assertTrue(rows.forGenreBrowse().isEmpty())
    }
}
