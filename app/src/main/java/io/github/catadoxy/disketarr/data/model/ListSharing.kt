package io.github.catadoxy.disketarr.data.model

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

/** `GET /api/v1/lists/{id}/collaborators/`. */
@JsonClass(generateAdapter = true)
data class ListCollaboratorsResponse(
    @Json(name = "owner") val owner: String = "",
    @Json(name = "collaborators") val collaborators: List<String> = emptyList(),
)

/** `GET /api/v1/lists/{id}/viewers/`. */
@JsonClass(generateAdapter = true)
data class ListViewersResponse(
    @Json(name = "viewers") val viewers: List<String> = emptyList(),
)

/** Body of the PUT sharing endpoints. */
@JsonClass(generateAdapter = true)
data class ListUsernamesRequest(
    @Json(name = "usernames") val usernames: List<String>,
)
