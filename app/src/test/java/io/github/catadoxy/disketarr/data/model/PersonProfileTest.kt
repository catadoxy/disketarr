package io.github.catadoxy.disketarr.data.model

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PersonProfileTest {

    @Test
    fun the_person_contract_parses_from_floppy_json() {
        val json = """
            {
              "person": {
                "name": "Jane Star",
                "imageUrl": "https://example.com/jane.jpg",
                "biography": "Bio text",
                "knownForDepartment": "Acting",
                "birthDate": "1 Jan 1990",
                "placeOfBirth": "Los Angeles"
              },
              "counts": [{"label": "2 movies"}],
              "showBiography": true,
              "source": "tmdb",
              "personId": "123",
              "watchedTotal": 1,
              "filmographyTotal": 2,
              "watchedNextPage": 3,
              "filmographyNextPage": 2,
              "watched": [
                {
                  "id": "movie:701",
                  "title": "Movie 1",
                  "mediaType": "movie",
                  "mediaTypeLabel": "Movie",
                  "source": "tmdb",
                  "mediaId": "701",
                  "year": 2020,
                  "role": "Lead",
                  "watched": true
                }
              ],
              "filmography": [
                {
                  "id": "movie:701",
                  "title": "Movie 1",
                  "mediaType": "movie",
                  "mediaTypeLabel": "Movie",
                  "source": "tmdb",
                  "mediaId": "701",
                  "year": 2020,
                  "role": "Lead",
                  "imageUrl": "https://example.com/poster.jpg",
                  "watched": true,
                  "watchedRuntimeLabel": "2h"
                }
              ]
            }
        """.trimIndent()

        val profile = Moshi.Builder()
            .add(KotlinJsonAdapterFactory())
            .build()
            .adapter(PersonProfile::class.java)
            .fromJson(json)

        assertEquals("Jane Star", profile?.person?.name)
        assertEquals("Acting", profile?.person?.knownForDepartment)
        assertEquals(1, profile?.counts?.size)
        assertEquals(3, profile?.watchedNextPage)
        assertEquals(2, profile?.filmographyNextPage)
        assertEquals("Movie 1", profile?.watched?.first()?.title)
        assertEquals("Movie 1", profile?.filmography?.first()?.title)
        assertTrue(profile?.filmography?.first()?.watched == true)
    }

    @Test
    fun a_numeric_year_is_shown_without_a_decimal() {
        assertEquals("2020", PersonCredit(year = 2020).yearLabel)
        assertEquals("2020", PersonCredit(year = 2020.0).yearLabel)
    }

    @Test
    fun a_date_shaped_year_keeps_just_the_year() {
        assertEquals("1999", PersonCredit(year = "1999-05-01").yearLabel)
        assertNull(PersonCredit(year = null).yearLabel)
    }

    @Test
    fun the_credit_key_falls_back_when_floppy_omits_the_id() {
        val credit = PersonCredit(
            title = "Movie 1",
            source = "tmdb",
            mediaType = "movie",
            mediaId = "701",
            role = "Lead",
        )

        assertEquals("tmdb|movie|701|Lead", credit.key)
    }
}
