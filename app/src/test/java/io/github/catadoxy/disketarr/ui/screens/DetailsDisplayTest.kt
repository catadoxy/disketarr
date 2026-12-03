package io.github.catadoxy.disketarr.ui.screens

import io.github.catadoxy.disketarr.data.model.CrewMember
import io.github.catadoxy.disketarr.data.model.Details
import io.github.catadoxy.disketarr.data.model.MediaDetail
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DetailsDisplayTest {

    @Test
    fun ratings_use_the_source_label_once_and_keep_imdb_separate() {
        val ratings = detailRatings(
            MediaDetail(
                source = "tmdb",
                score = 7.7,
                scoreCount = 547,
                imdbRating = 8.0,
                imdbRatingCount = 123,
            ),
        )

        assertEquals(listOf("TMDB", "IMDb"), ratings.map { it.label })
        assertEquals(7.7, ratings[0].score, 0.0)
        assertEquals(547, ratings[0].count)
        assertEquals(8.0, ratings[1].score, 0.0)
        assertEquals(123, ratings[1].count)
    }

    @Test
    fun imdb_source_does_not_repeat_the_imdb_score() {
        val ratings = detailRatings(
            MediaDetail(
                source = "imdb",
                score = 8.0,
                scoreCount = 100,
                imdbRating = 8.0,
                imdbRatingCount = 100,
            ),
        )

        assertEquals(listOf("IMDb"), ratings.map { it.label })
        assertEquals(8.0, ratings.single().score, 0.0)
    }

    @Test
    fun ratings_are_empty_without_source_or_imdb_scores() {
        assertTrue(detailRatings(MediaDetail(source = "tmdb")).isEmpty())
    }

    @Test
    fun director_names_are_unique_and_ignore_assistant_directors() {
        val detail = MediaDetail(
            crew = listOf(
                CrewMember(name = "Francis Lawrence", job = "Director"),
                CrewMember(name = "Francis Lawrence", job = "Director"),
                CrewMember(name = "Someone Else", job = "Assistant Director"),
            ),
            details = Details(
                crew = listOf(
                    CrewMember(name = "Nina Lopez", job = "Series Director"),
                    CrewMember(name = "Francis Lawrence", job = "Director"),
                ),
            ),
        )

        assertEquals(
            listOf("Francis Lawrence", "Nina Lopez"),
            directorNames(detail),
        )
    }

    @Test
    fun director_names_skip_blank_names() {
        val detail = MediaDetail(
            crew = listOf(
                CrewMember(name = " ", job = "Director"),
                CrewMember(name = null, job = "Director"),
            ),
        )

        assertTrue(directorNames(detail).isEmpty())
    }
}
