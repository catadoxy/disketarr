package io.github.catadoxy.disketarr.data.model

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

/**
 * `GET /api/v1/people/{source}/{person_id}/`.
 *
 * Floppy runs its web person profile and returns the same contract as JSON:
 * the hero, a short filmography page, and the [`filmographyNextPage`] cursor.
 * Every property has a default so a provider that omits a field still decodes.
 */
@JsonClass(generateAdapter = true)
data class PersonProfile(
    @Json(name = "person") val person: PersonHero? = null,
    @Json(name = "counts") val counts: List<PersonCount> = emptyList(),
    @Json(name = "showBiography") val showBiography: Boolean = true,
    @Json(name = "source") val source: String? = null,
    @Json(name = "personId") val personId: String? = null,
    @Json(name = "watchedTotal") val watchedTotal: Int = 0,
    @Json(name = "filmographyTotal") val filmographyTotal: Int = 0,
    @Json(name = "watchedNextPage") val watchedNextPage: Int? = null,
    @Json(name = "filmographyNextPage") val filmographyNextPage: Int? = null,
    @Json(name = "watched") val watched: List<PersonCredit> = emptyList(),
    @Json(name = "filmography") val filmography: List<PersonCredit> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class PersonHero(
    @Json(name = "name") val name: String? = null,
    @Json(name = "imageUrl") val imageUrl: String? = null,
    @Json(name = "biography") val biography: String? = null,
    @Json(name = "knownForDepartment") val knownForDepartment: String? = null,
    @Json(name = "birthDate") val birthDate: String? = null,
    @Json(name = "deathDate") val deathDate: String? = null,
    @Json(name = "placeOfBirth") val placeOfBirth: String? = null,
    @Json(name = "sourceLabel") val sourceLabel: String? = null,
    @Json(name = "sourceUrl") val sourceUrl: String? = null,
    @Json(name = "isAuthor") val isAuthor: Boolean = false,
)

@JsonClass(generateAdapter = true)
data class PersonCount(
    @Json(name = "label") val label: String = "",
)

/**
 * One credit row. [year] is kept as [Any] because providers mix numbers and
 * strings; [yearLabel] normalises both for display.
 */
@JsonClass(generateAdapter = true)
data class PersonCredit(
    @Json(name = "id") val id: String = "",
    @Json(name = "title") val title: String = "",
    @Json(name = "mediaType") val mediaType: String = "",
    @Json(name = "mediaTypeLabel") val mediaTypeLabel: String = "",
    @Json(name = "source") val source: String = "",
    @Json(name = "mediaId") val mediaId: String = "",
    @Json(name = "year") val year: Any? = null,
    @Json(name = "role") val role: String = "",
    @Json(name = "imageUrl") val imageUrl: String? = null,
    @Json(name = "watched") val watched: Boolean = false,
    @Json(name = "watchedRuntimeLabel") val watchedRuntimeLabel: String? = null,
    @Json(name = "voteAverage") val voteAverage: Double? = null,
) {
    val yearLabel: String?
        get() = when (val value = year) {
            is Number -> value.toInt().takeIf { it > 0 }?.toString()
            is String -> value.take(4).takeIf { it.isNotBlank() }
            else -> null
        }

    /** A stable key for the lazy list when Floppy leaves [id] empty. */
    val key: String
        get() = id.ifBlank { "$source|$mediaType|$mediaId|$role" }
}
