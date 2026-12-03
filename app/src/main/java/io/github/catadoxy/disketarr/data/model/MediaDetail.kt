package io.github.catadoxy.disketarr.data.model

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

/**
 * `GET /api/v1/media/{media_type}/{source}/{media_id}/`.
 *
 * Every property carries a default on purpose. Moshi treats a nullable property
 * **without** a default as required, so a single field the server renames or
 * omits makes the whole response undecodable and the details screen shows
 * nothing at all. Disketarr's payloads also differ per media type (a movie has no
 * `season_number`, an episode has no `budget`), so absent means null here.
 */
@JsonClass(generateAdapter = true)
data class MediaDetail(
    @Json(name = "id") val id: Int? = null,
    @FlexString @Json(name = "media_id") val mediaId: String? = null,
    @Json(name = "source") val source: String? = null,
    @Json(name = "source_url") val sourceUrl: String? = null,
    @Json(name = "media_type") val mediaType: String = "",
    @Json(name = "title") val title: String? = null,
    @Json(name = "max_progress") val maxProgress: Int? = null,
    @Json(name = "episodes_left") val episodesLeft: Int? = null,
    @Json(name = "total_episodes_left") val totalEpisodesLeft: Int? = null,
    @Json(name = "image") val image: String? = null,
    /** Wide artwork, used as the series page background. */
    @Json(name = "backdrop") val backdrop: String? = null,
    @Json(name = "synopsis") val synopsis: String? = null,
    @Json(name = "genres") val genres: List<String>? = null,
    @Json(name = "score") val score: Double? = null,
    @Json(name = "score_count") val scoreCount: Int? = null,
    @Json(name = "imdb_rating") val imdbRating: Double? = null,
    @Json(name = "imdb_rating_count") val imdbRatingCount: Int? = null,
    @Json(name = "cast") val cast: List<CastMember>? = null,
    @Json(name = "crew") val crew: List<CrewMember>? = null,
    /** Production companies with the IDs needed to open their profiles. */
    @Json(name = "studios_linked") val studiosLinked: List<LinkedStudio>? = null,
    @Json(name = "details") val details: Details? = null,
    /**
     * Disketarr returns a map of related-group name to items, e.g.
     * `{"Zootopia Collection": [...]}` or `{"seasons": [...]}` - not the flat
     * media object this used to be modelled as.
     */
    @Json(name = "related") val related: Map<String, Any?>? = null,
    @Json(name = "item_id") val itemId: String? = null,
    @Json(name = "parent_id") val parentId: String? = null,
    @Json(name = "tracked") val tracked: Boolean? = null,
    @Json(name = "consumptions_number") val consumptionsNumber: Int? = null,
    @Json(name = "consumptions") val consumptions: List<Consumption>? = null,
    @Json(name = "lists") val lists: List<ListMembership>? = null,
)

/**
 * Cast entries as Disketarr actually sends them: `person_id`, `role` and
 * `image` - there is no `id`, `character` or `job` field.
 */
@JsonClass(generateAdapter = true)
data class CastMember(
    @Json(name = "person_id") val personId: String? = null,
    @Json(name = "name") val name: String? = null,
    @Json(name = "role") val character: String? = null,
    @Json(name = "department") val department: String? = null,
    @Json(name = "image") val image: String? = null,
    @Json(name = "order") val order: Int? = null,
    @Json(name = "episode_count") val episodeCount: Int? = null,
)

/** Crew entries: `person_id` and `role`, with no `job` field. */
@JsonClass(generateAdapter = true)
data class CrewMember(
    @Json(name = "person_id") val personId: String? = null,
    @Json(name = "name") val name: String? = null,
    @Json(name = "department") val department: String? = null,
    @Json(name = "role") val job: String? = null,
    @Json(name = "image") val image: String? = null,
    @Json(name = "order") val order: Int? = null,
)

/**
 * A production company linked from a media detail.
 *
 * The web detail contract sends these as `studios_linked`, separate from the
 * plain `details.studios` names, so the app can open a studio profile.
 */
@JsonClass(generateAdapter = true)
data class LinkedStudio(
    @Json(name = "source") val source: String = "",
    @Json(name = "studio_id") val studioId: String = "",
    @Json(name = "name") val name: String = "",
    @Json(name = "logo") val logo: String? = null,
)

/**
 * The `details` blob. It is free-form and type-specific: a movie sends
 * `format`/`release_date`/`budget`/`revenue`, a show sends
 * `first_air_date`/`seasons`/`episodes`, an episode sends
 * `season_number`/`episode_number`/`air_date`.
 */
@JsonClass(generateAdapter = true)
data class Details(
    @Json(name = "air_date") val airDate: String? = null,
    @Json(name = "first_air_date") val firstAirDate: String? = null,
    @Json(name = "release_date") val releaseDate: String? = null,
    @Json(name = "episode_number") val episodeNumber: Int? = null,
    @Json(name = "season_number") val seasonNumber: Int? = null,
    @Json(name = "runtime") val runtime: Any? = null,
    @Json(name = "episode_type") val episodeType: String? = null,
    @Json(name = "crew") val crew: List<CrewMember>? = null,
    @Json(name = "guest_stars") val guestStars: List<CastMember>? = null,
    /** Airing status, e.g. "Returning Series". */
    @Json(name = "status") val status: String? = null,
    /** Studios/broadcasters; the closest thing Disketarr has to a network. */
    @Json(name = "studios") val studios: List<String>? = null,
    /** Number of seasons, as reported for shows. */
    @Json(name = "seasons") val seasons: Int? = null,
    /** Total episodes. Often null; [maxProgress] is not a substitute for it. */
    @Json(name = "episodes") val episodes: Int? = null,
) {
    /** Whichever date this media type actually carries. */
    val displayDate: String?
        get() = airDate ?: firstAirDate ?: releaseDate
}

@JsonClass(generateAdapter = true)
data class Consumption(
    @Json(name = "consumption_id") val consumptionId: Int = 0,
    @Json(name = "created") val created: String? = null,
    @Json(name = "score") val score: Double? = null,
    @Json(name = "scored_at") val scoredAt: String? = null,
    @Json(name = "progress") val progress: Double? = null,
    @Json(name = "progressed_at") val progressedAt: String? = null,
    @Json(name = "status") val status: Int? = null,
    @Json(name = "start_date") val startDate: String? = null,
    @Json(name = "end_date") val endDate: String? = null,
    @Json(name = "notes") val notes: String? = null,
)
