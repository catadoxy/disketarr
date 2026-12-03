package io.github.catadoxy.disketarr.data.model

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import org.junit.Assert.assertEquals
import org.junit.Test

class StudioProfileTest {

    @Test
    fun the_studio_contract_parses_with_credit_titles() {
        val json = """
            {
              "studio": {
                "name": "Radar Films",
                "logoUrl": "https://example.com/radar.png",
                "description": "A studio",
                "founded": "2008",
                "mediaLabel": "Movies",
                "titleCount": 1
              },
              "counts": [{"label": "1 movie"}],
              "showBiography": true,
              "source": "tmdb",
              "studioId": "123",
              "titles": [
                {
                  "id": "movie:701",
                  "title": "The Hunchback, Soul of Paris",
                  "mediaType": "movie",
                  "mediaTypeLabel": "Movie",
                  "source": "tmdb",
                  "mediaId": "701",
                  "year": 2026,
                  "role": "Production",
                  "watched": false
                }
              ]
            }
        """.trimIndent()

        val profile = Moshi.Builder()
            .add(KotlinJsonAdapterFactory())
            .build()
            .adapter(StudioProfile::class.java)
            .fromJson(json)

        assertEquals("Radar Films", profile?.studio?.name)
        assertEquals("1 movie", profile?.counts?.first()?.label)
        assertEquals(1, profile?.studio?.titleCount)
        assertEquals("The Hunchback, Soul of Paris", profile?.titles?.first()?.title)
        assertEquals("2026", profile?.titles?.first()?.yearLabel)
    }

    @Test
    fun linked_studios_parse_from_the_detail_page_secondary_block() {
        val json = """
            {
              "secondary": {
                "studios_linked": [
                  {
                    "source": "tmdb",
                    "studio_id": "20",
                    "name": "Radar Films",
                    "logo": "https://example.com/radar.png"
                  }
                ]
              }
            }
        """.trimIndent()

        val page = Moshi.Builder()
            .add(KotlinJsonAdapterFactory())
            .build()
            .adapter(MediaDetailPage::class.java)
            .fromJson(json)

        val studio = page?.secondary?.studiosLinked?.first()
        assertEquals("Radar Films", studio?.name)
        assertEquals("20", studio?.studioId)
    }
}
