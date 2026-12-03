package io.github.catadoxy.disketarr.data.model

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

/**
 * `GET /api/v1/studios/{source}/{studio_id}/`.
 *
 * The studio contract reuses the same credit shape as a person's filmography,
 * so [titles] is parsed as [PersonCredit].
 */
@JsonClass(generateAdapter = true)
data class StudioProfile(
    @Json(name = "studio") val studio: StudioHero? = null,
    @Json(name = "counts") val counts: List<PersonCount> = emptyList(),
    @Json(name = "showBiography") val showBiography: Boolean = true,
    @Json(name = "source") val source: String? = null,
    @Json(name = "studioId") val studioId: String? = null,
    @Json(name = "titles") val titles: List<PersonCredit> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class StudioHero(
    @Json(name = "name") val name: String? = null,
    @Json(name = "logoUrl") val logoUrl: String? = null,
    @Json(name = "description") val description: String? = null,
    @Json(name = "founded") val founded: String? = null,
    @Json(name = "mediaLabel") val mediaLabel: String? = null,
    @Json(name = "titleCount") val titleCount: Int = 0,
    @Json(name = "developedCount") val developedCount: Int? = null,
    @Json(name = "publishedCount") val publishedCount: Int? = null,
    @Json(name = "sourceLabel") val sourceLabel: String? = null,
    @Json(name = "websiteUrl") val websiteUrl: String? = null,
)
