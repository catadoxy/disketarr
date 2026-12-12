package io.github.catadoxy.disketarr.data.network

import io.github.catadoxy.disketarr.data.model.CustomList
import io.github.catadoxy.disketarr.data.model.CreateListRequest
import io.github.catadoxy.disketarr.data.model.EpisodeWatchRequest
import io.github.catadoxy.disketarr.data.model.ListCollaboratorsResponse
import io.github.catadoxy.disketarr.data.model.ListMembership
import io.github.catadoxy.disketarr.data.model.ListPage
import io.github.catadoxy.disketarr.data.model.ListUsernamesRequest
import io.github.catadoxy.disketarr.data.model.ListViewersResponse
import io.github.catadoxy.disketarr.data.model.MediaDetail
import io.github.catadoxy.disketarr.data.model.MediaDetailPage
import io.github.catadoxy.disketarr.data.model.MediaUpdateRequest
import io.github.catadoxy.disketarr.data.model.PersonProfile
import io.github.catadoxy.disketarr.data.model.RewatchActionRequest
import io.github.catadoxy.disketarr.data.model.RewatchState
import io.github.catadoxy.disketarr.data.model.SearchResponse
import io.github.catadoxy.disketarr.data.model.StudioProfile
import io.github.catadoxy.disketarr.data.model.TrackMediaRequest
import io.github.catadoxy.disketarr.data.model.TrackedMediaEnvelope
import io.github.catadoxy.disketarr.data.model.TrackedMediaResponse
import io.github.catadoxy.disketarr.data.model.UpdateListRequest
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Updated to match Disketarr API schema from openapi.yaml.
 * Verified endpoints:
 * - GET /api/v1/search/{media_type}/
 * - GET /api/v1/media/{media_type}/{source}/{media_id}/
 * - POST /api/v1/media/{media_type}/
 * - PATCH /api/v1/media/{media_type}/{source}/{media_id}/history/{consumption_id}/
 * - DELETE /api/v1/media/{media_type}/{source}/{media_id}/history/{consumption_id}/
 * - PUT /api/v1/media/{media_type}/{source}/{media_id}/lists/{list_id}/
 */
interface DisketarrApiService {

    /**
     * Lightweight authenticated probe. Disketarr maps this to ANY_SCOPE, so it
     * answers for any valid credential - including scoped App tokens that do
     * not carry `user:read`. See [ConnectionCheck].
     */
    @GET("api/v1/info/")
    suspend fun getServerInfo(): retrofit2.Response<Map<String, Any?>>

    @GET("api/v1/lists/")
    suspend fun getLists(
        @Query("search") search: String? = null,
        @Query("media_type") mediaType: String? = null,
        @Query("sort") sort: String? = null,
        @Query("limit") limit: Int? = 100,
        @Query("offset") offset: Int? = 0,
    ): ListPage

    @GET("api/v1/lists/{list_id}/")
    suspend fun getList(
        @Path("list_id") listId: String,
    ): CustomList

    @POST("api/v1/lists/")
    suspend fun createList(
        @Body request: CreateListRequest,
    ): CustomList

    @PATCH("api/v1/lists/{list_id}/")
    suspend fun updateList(
        @Path("list_id") listId: String,
        @Body request: UpdateListRequest,
    ): CustomList

    @DELETE("api/v1/lists/{list_id}/")
    suspend fun deleteList(
        @Path("list_id") listId: String,
    ): retrofit2.Response<Unit>

    @GET("api/v1/lists/{list_id}/collaborators/")
    suspend fun getListCollaborators(
        @Path("list_id") listId: String,
    ): ListCollaboratorsResponse

    @PUT("api/v1/lists/{list_id}/collaborators/")
    suspend fun updateListCollaborators(
        @Path("list_id") listId: String,
        @Body request: ListUsernamesRequest,
    ): ListCollaboratorsResponse

    @GET("api/v1/lists/{list_id}/viewers/")
    suspend fun getListViewers(
        @Path("list_id") listId: String,
    ): ListViewersResponse

    @PUT("api/v1/lists/{list_id}/viewers/")
    suspend fun updateListViewers(
        @Path("list_id") listId: String,
        @Body request: ListUsernamesRequest,
    ): ListViewersResponse

    /**
     * Items of one list, with the endpoint's server-side search and sort.
     *
     * [search] matches the title. [sort] is a field and direction such as
     * `title_asc` or `score_desc`; omit it for the list's saved **Custom**
     * order (`date_added`, then item id). The server supports title, rating and
     * the other media sort keys, but not progress/status for list items yet.
     *
     * Do not sort the merged pages client-side; the server order is the source
     * of truth.
     */
    @GET("api/v1/lists/{list_id}/items/")
    suspend fun getListItems(
        @Path("list_id") listId: String,
        @Query("search") search: String? = null,
        @Query("sort") sort: String? = null,
        @Query("limit") limit: Int? = 100,
        @Query("offset") offset: Int? = 0,
    ): Map<String, Any?>

    @GET("api/v1/media/{media_type}/{source}/{media_id}/{season_number}/")
    suspend fun getSeasonDetail(
        @Path("media_type") mediaType: String,
        @Path("source") source: String,
        @Path("media_id") mediaId: String,
        @Path("season_number") seasonNumber: Int,
        @Query("library_media_type") libraryMediaType: String? = null,
    ): MediaDetail

    @GET("api/v1/user/preferences/")
    suspend fun getUserPreferences(): retrofit2.Response<Map<String, Any?>>

    /**
     * Summary figures for the Statistics tab. The full payload is large (every
     * chart section Disketarr renders), so it is cached per selected range.
     * Requires `statistics:read`.
     *
     * Omitting every parameter keeps Floppy's saved statistics defaults. A
     * predefined [rangeName] is resolved by the server in the account's
     * timezone; a custom range uses inclusive [startDate]/[endDate] values in
     * `YYYY-MM-DD` form. [mediaType] (Floppy v26.12.10+) scopes the whole
     * payload server-side to one bucket; older servers ignore the parameter
     * and answer unscoped, which the caller then filters client-side.
     */
    @GET("api/v1/statistics/overview/")
    suspend fun getStatisticsOverview(
        @Query("range_name") rangeName: String? = null,
        @Query("start_date") startDate: String? = null,
        @Query("end_date") endDate: String? = null,
        @Query("media_type") mediaType: String? = null,
    ): Map<String, Any?>

    @GET("api/v1/search/{media_type}/")
    suspend fun searchMedia(
        @Path("media_type") mediaType: String,
        @Query("search") query: String,
        @Query("limit") limit: Int? = 20,
        @Query("offset") offset: Int? = 0,
        @Query("source") source: String? = null,
    ): SearchResponse

    @GET("api/v1/media/")
    suspend fun listTrackedMedia(
        @Query("media_type") mediaType: String? = null,
        @Query("status") statuses: List<String>? = null,
        @Query("limit") limit: Int? = 100,
        @Query("offset") offset: Int? = 0,
    ): TrackedMediaEnvelope

    /**
     * Curated rows ("TV Shows: Trending Right Now"). `media_type` narrows it to
     * `tv` or `movie`. Needs `catalog:read`.
     */
    @GET("api/v1/discover/")
    suspend fun discover(
        @Query("media_type") mediaType: String? = null,
    ): Map<String, Any?>

    /**
     * Upcoming releases ("Upcoming" tab). Needs `watchlist:read`. The response is
     * a single calendar month, which includes days that have already aired.
     */
    @GET("api/v1/calendar/")
    suspend fun upcomingCalendar(
        @Query("month") month: Int? = null,
        @Query("year") year: Int? = null,
        @Query("limit") limit: Int? = 60,
        @Query("offset") offset: Int? = 0,
    ): Map<String, Any?>

    @GET("api/v1/media/")
    suspend fun listTrackedMediaRaw(
        @Query("media_type") mediaType: String? = null,
        @Query("status") statuses: List<String>? = null,
        @Query("rating") rating: String? = null,
        @Query("rating_min") ratingMin: Double? = null,
        @Query("rating_max") ratingMax: Double? = null,
        @Query("genre") genre: String? = null,
        @Query("year") year: String? = null,
        @Query("progress") progress: String? = null,
        @Query("collection") collection: String? = null,
        @Query("search") search: String? = null,
        @Query("sort") sort: String? = null,
        @Query("direction") direction: String? = null,
        @Query("limit") limit: Int? = 100,
        @Query("offset") offset: Int? = 0,
    ): Map<String, Any?>

    @GET("api/v1/media/{media_type}/")
    suspend fun listTrackedMediaByType(
        @Path("media_type") mediaType: String,
        @Query("status") statuses: List<String>? = null,
        @Query("limit") limit: Int? = 100,
        @Query("offset") offset: Int? = 0,
    ): TrackedMediaEnvelope

    @GET("api/v1/media/{media_type}/")
    suspend fun listTrackedMediaByTypeRaw(
        @Path("media_type") mediaType: String,
        @Query("status") statuses: List<String>? = null,
        @Query("limit") limit: Int? = 100,
        @Query("offset") offset: Int? = 0,
    ): Map<String, Any?>

    @GET("api/v1/history/")
    suspend fun listHistory(
        @Query("limit") limit: Int? = 200,
        @Query("offset") offset: Int? = 0,
    ): Map<String, Any?>

    @GET("api/v1/history/")
    suspend fun listHistoryRaw(
        @Query("limit") limit: Int? = 200,
        @Query("offset") offset: Int? = 0,
        /** `1` returns a flat per-entry list instead of day-grouped buckets. */
        @Query("flat") flat: String? = null,
        /** Inclusive lower bound (`YYYY-MM-DD`) on the watched date. */
        @Query("start_date") startDate: String? = null,
        /** Inclusive upper bound (`YYYY-MM-DD`) on the watched date. */
        @Query("end_date") endDate: String? = null,
    ): Map<String, Any?>

    @DELETE("api/v1/media/{media_type}/{source}/{media_id}/")
    suspend fun untrackMedia(
        @Path("media_type") mediaType: String,
        @Path("source") source: String,
        @Path("media_id") mediaId: String,
        @Query("library_media_type") libraryMediaType: String? = null,
    ): retrofit2.Response<Unit>

    @GET("api/v1/media/{media_type}/{source}/{media_id}/")
    suspend fun getMediaDetail(
        @Path("media_type") mediaType: String,
        @Path("source") source: String,
        @Path("media_id") mediaId: String,
        /**
         * The Floppy library the entry lives in. A title can be tracked in more
         * than one library, each with its own status and progress; without this
         * Floppy answers with the TV library's copy.
         */
        @Query("library_media_type") libraryMediaType: String? = null,
    ): MediaDetail

    /**
     * The native detail-page contract. It carries the linked production
     * companies in `secondary.studios_linked`; only that block is used here.
     */
    @GET("api/v1/media/{media_type}/{source}/{media_id}/detail/")
    suspend fun getMediaDetailPage(
        @Path("media_type") mediaType: String,
        @Path("source") source: String,
        @Path("media_id") mediaId: String,
    ): MediaDetailPage

    /**
     * A person or author profile with the first page of their filmography.
     *
     * Floppy runs its web profile and returns the same JSON contract here. A
     * filmography can have hundreds of credits, so later pages are requested
     * with [creditsPage]; [section] narrows the answer to that one grid.
     */
    @GET("api/v1/people/{source}/{person_id}/")
    suspend fun getPerson(
        @Path("source") source: String,
        @Path("person_id") personId: String,
        @Query("section") section: String? = null,
        @Query("credits_page") creditsPage: Int? = null,
        @Query("watched_page") watchedPage: Int? = null,
    ): PersonProfile

    /** A production company profile with the titles it is credited on. */
    @GET("api/v1/studios/{source}/{studio_id}/")
    suspend fun getStudio(
        @Path("source") source: String,
        @Path("studio_id") studioId: String,
    ): StudioProfile

    /**
     * Seasons of a show. Unlike the show detail payload - which only carries an
     * aggregate season count - this lists the real season numbers. Scoped via
     * `watchlist:read`.
     */
    @GET("api/v1/media/{media_type}/{source}/{media_id}/seasons/")
    suspend fun listSeasonsRaw(
        @Path("media_type") mediaType: String,
        @Path("source") source: String,
        @Path("media_id") mediaId: String,
        @Query("library_media_type") libraryMediaType: String? = null,
        @Query("limit") limit: Int? = 100,
    ): Map<String, Any?>

    /**
     * Episodes of one season, each with its own watched state. This is the only
     * place the per-episode status is exposed, so the show screen relies on it
     * rather than guessing from `max_progress`.
     */
    @GET("api/v1/media/{media_type}/{source}/{media_id}/{season_number}/episodes/")
    suspend fun listSeasonEpisodesRaw(
        @Path("media_type") mediaType: String,
        @Path("source") source: String,
        @Path("media_id") mediaId: String,
        @Path("season_number") seasonNumber: Int,
        @Query("library_media_type") libraryMediaType: String? = null,
        @Query("limit") limit: Int? = 100,
        @Query("offset") offset: Int? = 0,
    ): Map<String, Any?>

    /** Marks one episode watched. Needs `watchlist:write`. */
    @POST("api/v1/media/{media_type}/{source}/{media_id}/{season_number}/episodes/{episode_number}/watch/")
    suspend fun markEpisodeWatched(
        @Path("media_type") mediaType: String,
        @Path("source") source: String,
        @Path("media_id") mediaId: String,
        @Path("season_number") seasonNumber: Int,
        @Path("episode_number") episodeNumber: Int,
        /**
         * Floppy files a watch in the library that already tracks the season.
         * Sending the library keeps the request honest; a season that is not
         * tracked in it is created there first.
         */
        @Query("library_media_type") libraryMediaType: String? = null,
        /** Optional rating to save with the play (issue #34 prompt). Always
         *  sent (Retrofit rejects a null body); a null score serialises to an
         *  empty object, which Floppy reads as "no score given". */
        @Body request: EpisodeWatchRequest = EpisodeWatchRequest(),
    ): retrofit2.Response<Unit>

    /** Clears one episode's watched state. Needs `watchlist:write`. */
    @DELETE("api/v1/media/{media_type}/{source}/{media_id}/{season_number}/episodes/{episode_number}/watch/")
    suspend fun unmarkEpisodeWatched(
        @Path("media_type") mediaType: String,
        @Path("source") source: String,
        @Path("media_id") mediaId: String,
        @Path("season_number") seasonNumber: Int,
        @Path("episode_number") episodeNumber: Int,
        @Query("library_media_type") libraryMediaType: String? = null,
    ): retrofit2.Response<Unit>

    /**
     * The current rewatch run for a show. Needs `watchlist:read` (GET) and
     * `watchlist:write` (POST). Floppy older than v26.12.10 has no such route
     * and answers 404, which the caller reads as "rewatch unsupported" because
     * it only asks for tracked shows.
     */
    @GET("api/v1/media/{media_type}/{source}/{media_id}/rewatch/")
    suspend fun getShowRewatch(
        @Path("media_type") mediaType: String,
        @Path("source") source: String,
        @Path("media_id") mediaId: String,
        @Query("library_media_type") libraryMediaType: String? = null,
    ): retrofit2.Response<RewatchState>

    /** Starts, ends or cancels a show rewatch pass; returns the fresh state. */
    @POST("api/v1/media/{media_type}/{source}/{media_id}/rewatch/")
    suspend fun postShowRewatch(
        @Path("media_type") mediaType: String,
        @Path("source") source: String,
        @Path("media_id") mediaId: String,
        @Query("library_media_type") libraryMediaType: String? = null,
        @Body request: RewatchActionRequest,
    ): retrofit2.Response<RewatchState>

    /** The current rewatch run for one season. Same scopes as the show route. */
    @GET("api/v1/media/{media_type}/{source}/{media_id}/{season_number}/rewatch/")
    suspend fun getSeasonRewatch(
        @Path("media_type") mediaType: String,
        @Path("source") source: String,
        @Path("media_id") mediaId: String,
        @Path("season_number") seasonNumber: Int,
        @Query("library_media_type") libraryMediaType: String? = null,
    ): retrofit2.Response<RewatchState>

    /** Starts, ends or cancels a season rewatch pass; returns the fresh state. */
    @POST("api/v1/media/{media_type}/{source}/{media_id}/{season_number}/rewatch/")
    suspend fun postSeasonRewatch(
        @Path("media_type") mediaType: String,
        @Path("source") source: String,
        @Path("media_id") mediaId: String,
        @Path("season_number") seasonNumber: Int,
        @Query("library_media_type") libraryMediaType: String? = null,
        @Body request: RewatchActionRequest,
    ): retrofit2.Response<RewatchState>

    /**
     * The season progress breakdown. Only its per-episode `rewatched` flags
     * are read (see `asRewatchedEpisodes`); the rest of the model is the web
     * progress dialog's payload.
     */
    @GET("api/v1/media/{media_type}/{source}/{media_id}/{season_number}/progress-card/")
    suspend fun getSeasonProgressCard(
        @Path("media_type") mediaType: String,
        @Path("source") source: String,
        @Path("media_id") mediaId: String,
        @Path("season_number") seasonNumber: Int,
    ): Map<String, Any?>

    @POST("api/v1/media/{media_type}/")
    suspend fun trackMedia(
        @Path("media_type") mediaType: String,
        @Body request: TrackMediaRequest,
    ): TrackedMediaResponse

    @PATCH("api/v1/media/{media_type}/{source}/{media_id}/history/{consumption_id}/")
    suspend fun updateMediaConsumption(
        @Path("media_type") mediaType: String,
        @Path("source") source: String,
        @Path("media_id") mediaId: String,
        @Path("consumption_id") consumptionId: String,
        @Query("library_media_type") libraryMediaType: String? = null,
        @Body request: MediaUpdateRequest,
    ): TrackedMediaResponse

    @DELETE("api/v1/media/{media_type}/{source}/{media_id}/history/{consumption_id}/")
    suspend fun deleteMediaConsumption(
        @Path("media_type") mediaType: String,
        @Path("source") source: String,
        @Path("media_id") mediaId: String,
        @Path("consumption_id") consumptionId: String,
        @Query("library_media_type") libraryMediaType: String? = null,
    ): retrofit2.Response<Unit>

    @PUT("api/v1/media/{media_type}/{source}/{media_id}/lists/{list_id}/")
    suspend fun addMediaToList(
        @Path("media_type") mediaType: String,
        @Path("source") source: String,
        @Path("media_id") mediaId: String,
        @Path("list_id") listId: String,
        /**
         * The Floppy library the row came from. A title can be tracked in more
         * than one library, so this keeps the list write on the same copy.
         */
        @Query("library_media_type") libraryMediaType: String? = null,
    ): List<ListMembership>

    @DELETE("api/v1/media/{media_type}/{source}/{media_id}/lists/{list_id}/")
    suspend fun removeMediaFromList(
        @Path("media_type") mediaType: String,
        @Path("source") source: String,
        @Path("media_id") mediaId: String,
        @Path("list_id") listId: String,
        @Query("library_media_type") libraryMediaType: String? = null,
    )

    /**
     * Season entries use the season-scoped list route. Lists never hold single
     * episodes, but a list can hold a whole season.
     */
    @PUT("api/v1/media/{media_type}/{source}/{media_id}/{season_number}/lists/{list_id}/")
    suspend fun addSeasonToList(
        @Path("media_type") mediaType: String,
        @Path("source") source: String,
        @Path("media_id") mediaId: String,
        @Path("season_number") seasonNumber: Int,
        @Path("list_id") listId: String,
        @Query("library_media_type") libraryMediaType: String? = null,
    ): List<ListMembership>

    @DELETE("api/v1/media/{media_type}/{source}/{media_id}/{season_number}/lists/{list_id}/")
    suspend fun removeSeasonFromList(
        @Path("media_type") mediaType: String,
        @Path("source") source: String,
        @Path("media_id") mediaId: String,
        @Path("season_number") seasonNumber: Int,
        @Path("list_id") listId: String,
        @Query("library_media_type") libraryMediaType: String? = null,
    )
}
