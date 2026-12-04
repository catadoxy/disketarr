package io.github.catadoxy.disketarr.viewmodel

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * List items come back as tracked-media envelopes: the media identity lives in
 * a nested `item`, and a season entry carries `season_number`/`season` rather
 * than a distinct media id. These payloads are verbatim shapes captured from
 * Floppy's `/api/v1/lists/{id}/items/`.
 */
class ListPayloadParsingTest {

    private val moshi = Moshi.Builder()
        .add(KotlinJsonAdapterFactory())
        .build()

    @Test
    fun decodes_list_items_from_nested_item_and_reads_total() {
        val payload = requireNotNull(
            moshi.adapter(Map::class.java).fromJson(ITEMS_JSON),
        )

        val items = payload.extractRowsSafely().toSearchResults()

        assertEquals(1, payload.asPaginationTotalOrNull())
        assertEquals(1, items.size)
        with(items.single()) {
            assertEquals("81723", mediaId)
            assertEquals("tmdb", source)
            assertEquals("tv", mediaType)
            assertEquals("tv", libraryMediaType)
            assertEquals("The Gilded Age", title)
        }
    }

    @Test
    fun keeps_the_server_custom_order_of_list_items() {
        val payload = requireNotNull(
            moshi.adapter(Map::class.java).fromJson(CUSTOM_ORDER_ITEMS_JSON),
        )

        val titles = payload.extractRowsSafely().toSearchResults().map { it.title }

        // Floppy's saved Custom order is deliberately not alphabetical, and the
        // app must not re-sort the page it receives.
        assertEquals(listOf("Zeta", "Alpha"), titles)
    }

    @Test
    fun keeps_season_identity_for_season_list_entries() {
        val payload = requireNotNull(
            moshi.adapter(Map::class.java).fromJson(SEASON_ITEMS_JSON),
        )

        val item = payload.extractRowsSafely().toSearchResults().single()

        assertEquals("81723", item.mediaId)
        assertEquals(2, item.seasonNumber)
        assertEquals("season", item.libraryMediaType)
        assertEquals("Season 2", item.title)
    }

    private companion object {
        const val ITEMS_JSON = """
            {"pagination":{"total":1,"limit":20,"offset":0,"next":null,"previous":null},
             "results":[{"id":13549,"item":{"media_id":"81723","source":"tmdb",
             "media_type":"tv","library_media_type":"tv","title":"The Gilded Age",
             "image":"https://image.tmdb.org/t/p/w500/tdsuFe0JVLqjxfptElRA9YFJcUE.jpg",
             "season_number":null},"status":0,"progress":0,"rank":null}]}
        """

        const val SEASON_ITEMS_JSON = """
            {"pagination":{"total":1,"limit":20,"offset":0,"next":null,"previous":null},
             "results":[{"id":13550,"item":{"media_id":"81723","source":"tmdb",
             "media_type":"season","library_media_type":"season","title":"Season 2",
             "season_number":2},"status":0,"progress":0,"rank":null}]}
        """

        const val CUSTOM_ORDER_ITEMS_JSON = """
            {"pagination":{"total":2,"limit":20,"offset":0,"next":null,"previous":null},
             "results":[
              {"id":13549,"item":{"media_id":"1","source":"tmdb","media_type":"movie",
              "library_media_type":"movie","title":"Zeta"},"status":0,"progress":0,"rank":null},
              {"id":13550,"item":{"media_id":"2","source":"tmdb","media_type":"movie",
              "library_media_type":"movie","title":"Alpha"},"status":0,"progress":0,"rank":null}]}
        """
    }
}
