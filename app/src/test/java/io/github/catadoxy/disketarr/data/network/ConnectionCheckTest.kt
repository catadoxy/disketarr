package io.github.catadoxy.disketarr.data.network

import io.github.catadoxy.disketarr.data.model.CreateListRequest
import io.github.catadoxy.disketarr.data.model.CustomList
import io.github.catadoxy.disketarr.data.model.ListMembership
import io.github.catadoxy.disketarr.data.model.ListPage
import io.github.catadoxy.disketarr.data.model.UpdateListRequest
import kotlinx.coroutines.runBlocking
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.net.UnknownHostException

class ConnectionCheckTest {

    @Test
    fun ok_when_info_answers_200() = runBlocking {
        val outcome = ConnectionCheck.verify(
            FakeService(infoResponse = Response.success(emptyMap<String, Any?>())),
        )

        assertEquals(ConnectionCheck.Outcome.Ok, outcome)
    }

    @Test
    fun reports_403_from_info_without_falling_back() = runBlocking {
        val outcome = ConnectionCheck.verify(
            FakeService(infoResponse = Response.error(403, "".toResponseBody(null))),
        )

        assertEquals(ConnectionCheck.Outcome.Failed(403), outcome)
    }

    @Test
    fun falls_back_to_media_list_when_info_is_missing() = runBlocking {
        val outcome = ConnectionCheck.verify(
            FakeService(infoResponse = Response.error(404, "".toResponseBody(null))),
        )

        assertEquals(ConnectionCheck.Outcome.Ok, outcome)
    }

    @Test
    fun reports_media_probe_status_when_info_is_missing() = runBlocking {
        val outcome = ConnectionCheck.verify(
            FakeService(
                infoResponse = Response.error(404, "".toResponseBody(null)),
                mediaThrows = HttpException(Response.error<Map<String, Any?>>(403, "".toResponseBody(null))),
            ),
        )

        assertEquals(ConnectionCheck.Outcome.Failed(403), outcome)
    }

    @Test
    fun reports_transport_failure_when_nothing_answers() = runBlocking {
        val failure = UnknownHostException("no dns")
        val outcome = ConnectionCheck.verify(FakeService(infoThrows = failure, mediaThrows = failure))

        assertEquals(ConnectionCheck.Outcome.Failed(-1, "no dns"), outcome)
    }

    @Test
    fun message_for_403_points_at_token_scopes() {
        val message = connectionErrorMessage(ConnectionCheck.Outcome.Failed(403))

        assertTrue(message, message.contains("watchlist:read"))
        assertTrue(message, message.contains("Integrations"))
    }

    @Test
    fun message_for_transport_failure_includes_the_reason() {
        val message = connectionErrorMessage(ConnectionCheck.Outcome.Failed(-1, "Connection refused"))

        assertTrue(message, message.contains("Connection refused"))
    }

    @Test
    fun message_for_untrusted_certificate_points_at_installing_the_ca() {
        val message = connectionErrorMessage(
            ConnectionCheck.Outcome.Failed(
                -1,
                "java.security.cert.CertPathValidatorException: Trust anchor for " +
                    "certification path not found.",
            ),
        )

        assertTrue(message, message.contains("self-signed"))
        assertTrue(message, message.contains("CA certificate"))
    }

    @Test
    fun hostname_mismatch_is_not_reported_as_a_missing_ca() {
        val message = connectionErrorMessage(
            ConnectionCheck.Outcome.Failed(
                -1,
                "javax.net.ssl.SSLPeerUnverifiedException: Hostname floppy.local not verified",
            ),
        )

        assertTrue(message, message.contains("Could not reach the server"))
    }

    /**
     * Minimal [DisketarrApiService] stand-in. Only the two probe routes are
     * exercised; everything else is unreachable in these tests.
     */
    private class FakeService(
        private val infoResponse: Response<Map<String, Any?>>? = null,
        private val infoThrows: Throwable? = null,
        private val mediaThrows: Throwable? = null,
    ) : DisketarrApiService {

        override suspend fun getServerInfo(): Response<Map<String, Any?>> {
            infoThrows?.let { throw it }
            return requireNotNull(infoResponse)
        }

        override suspend fun listTrackedMediaRaw(
            mediaType: String?,
            statuses: List<String>?,
            rating: String?,
            ratingMin: Double?,
            ratingMax: Double?,
            genre: String?,
            year: String?,
            progress: String?,
            collection: String?,
            search: String?,
            sort: String?,
            direction: String?,
            limit: Int?,
            offset: Int?,
        ): Map<String, Any?> {
            mediaThrows?.let { throw it }
            return emptyMap()
        }

        override suspend fun discover(mediaType: String?) = unsupported()
        override suspend fun upcomingCalendar(month: Int?, year: Int?, limit: Int?, offset: Int?) = unsupported()

        override suspend fun getUserPreferences() = unsupported()
        override suspend fun getStatisticsOverview(
            rangeName: String?,
            startDate: String?,
            endDate: String?,
            mediaType: String?,
        ) = unsupported()
        override suspend fun searchMedia(
            mediaType: String,
            query: String,
            limit: Int?,
            offset: Int?,
            source: String?,
        ) = unsupported()

        override suspend fun listTrackedMedia(mediaType: String?, statuses: List<String>?, limit: Int?, offset: Int?) = unsupported()
        override suspend fun listTrackedMediaByType(mediaType: String, statuses: List<String>?, limit: Int?, offset: Int?) = unsupported()
        override suspend fun listTrackedMediaByTypeRaw(mediaType: String, statuses: List<String>?, limit: Int?, offset: Int?) = unsupported()
        override suspend fun listHistory(limit: Int?, offset: Int?) = unsupported()
        override suspend fun listHistoryRaw(
            limit: Int?,
            offset: Int?,
            flat: String?,
            startDate: String?,
            endDate: String?,
        ) = unsupported()
        override suspend fun getLists(
            search: String?,
            mediaType: String?,
            sort: String?,
            limit: Int?,
            offset: Int?,
        ): ListPage = unsupported()

        override suspend fun getList(listId: String): CustomList = unsupported()
        override suspend fun createList(request: CreateListRequest): CustomList = unsupported()
        override suspend fun updateList(listId: String, request: UpdateListRequest): CustomList = unsupported()
        override suspend fun deleteList(listId: String): Response<Unit> = unsupported()

        override suspend fun getListCollaborators(listId: String) = unsupported()
        override suspend fun updateListCollaborators(
            listId: String,
            request: io.github.catadoxy.disketarr.data.model.ListUsernamesRequest,
        ) = unsupported()
        override suspend fun getListViewers(listId: String) = unsupported()
        override suspend fun updateListViewers(
            listId: String,
            request: io.github.catadoxy.disketarr.data.model.ListUsernamesRequest,
        ) = unsupported()

        override suspend fun getListItems(
            listId: String,
            search: String?,
            sort: String?,
            limit: Int?,
            offset: Int?,
        ): Map<String, Any?> = unsupported()

        override suspend fun getMediaDetail(mediaType: String, source: String, mediaId: String, libraryMediaType: String?) = unsupported()
        override suspend fun getMediaDetailPage(mediaType: String, source: String, mediaId: String) = unsupported()
        override suspend fun getPerson(
            source: String,
            personId: String,
            section: String?,
            creditsPage: Int?,
            watchedPage: Int?,
        ) = unsupported()
        override suspend fun getStudio(source: String, studioId: String) = unsupported()
        override suspend fun getSeasonDetail(
            mediaType: String,
            source: String,
            mediaId: String,
            seasonNumber: Int,
            libraryMediaType: String?,
        ) = unsupported()
        override suspend fun listSeasonsRaw(mediaType: String, source: String, mediaId: String, libraryMediaType: String?, limit: Int?) = unsupported()
        override suspend fun listSeasonEpisodesRaw(mediaType: String, source: String, mediaId: String, seasonNumber: Int, libraryMediaType: String?, limit: Int?, offset: Int?) = unsupported()
        override suspend fun markEpisodeWatched(mediaType: String, source: String, mediaId: String, seasonNumber: Int, episodeNumber: Int, libraryMediaType: String?, request: io.github.catadoxy.disketarr.data.model.EpisodeWatchRequest) = unsupported()
        override suspend fun unmarkEpisodeWatched(mediaType: String, source: String, mediaId: String, seasonNumber: Int, episodeNumber: Int, libraryMediaType: String?) = unsupported()
        override suspend fun getShowRewatch(mediaType: String, source: String, mediaId: String, libraryMediaType: String?) = unsupported()
        override suspend fun postShowRewatch(mediaType: String, source: String, mediaId: String, libraryMediaType: String?, request: io.github.catadoxy.disketarr.data.model.RewatchActionRequest) = unsupported()
        override suspend fun getSeasonRewatch(mediaType: String, source: String, mediaId: String, seasonNumber: Int, libraryMediaType: String?) = unsupported()
        override suspend fun postSeasonRewatch(mediaType: String, source: String, mediaId: String, seasonNumber: Int, libraryMediaType: String?, request: io.github.catadoxy.disketarr.data.model.RewatchActionRequest) = unsupported()
        override suspend fun getSeasonProgressCard(mediaType: String, source: String, mediaId: String, seasonNumber: Int) = unsupported()
        override suspend fun trackMedia(mediaType: String, request: io.github.catadoxy.disketarr.data.model.TrackMediaRequest) = unsupported()
        override suspend fun updateMediaConsumption(
            mediaType: String,
            source: String,
            mediaId: String,
            consumptionId: String,
            libraryMediaType: String?,
            request: io.github.catadoxy.disketarr.data.model.MediaUpdateRequest,
        ) = unsupported()

        override suspend fun deleteMediaConsumption(
            mediaType: String,
            source: String,
            mediaId: String,
            consumptionId: String,
            libraryMediaType: String?,
        ) = unsupported()

        override suspend fun addMediaToList(
            mediaType: String,
            source: String,
            mediaId: String,
            listId: String,
            libraryMediaType: String?,
        ): List<ListMembership> = unsupported()

        override suspend fun removeMediaFromList(
            mediaType: String,
            source: String,
            mediaId: String,
            listId: String,
            libraryMediaType: String?,
        ) = unsupported()

        override suspend fun addSeasonToList(
            mediaType: String,
            source: String,
            mediaId: String,
            seasonNumber: Int,
            listId: String,
            libraryMediaType: String?,
        ): List<ListMembership> = unsupported()

        override suspend fun removeSeasonFromList(
            mediaType: String,
            source: String,
            mediaId: String,
            seasonNumber: Int,
            listId: String,
            libraryMediaType: String?,
        ) = unsupported()

        override suspend fun untrackMedia(mediaType: String, source: String, mediaId: String, libraryMediaType: String?) = unsupported()

        private fun unsupported(): Nothing = throw NotImplementedError("not used in these tests")
    }
}
