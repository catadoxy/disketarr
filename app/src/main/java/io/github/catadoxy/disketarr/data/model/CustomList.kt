package io.github.catadoxy.disketarr.data.model

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

/**
 * One list in Floppy's list index.
 *
 * The index carries everything needed to render the list card: cover, owner,
 * visibility, smart-list flag, item count and completion. Items are not part of
 * the index (`context={"include_items": False}` server-side); they are read
 * from `GET /api/v1/lists/{id}/items/`.
 */
@JsonClass(generateAdapter = true)
data class CustomList(
    @Json(name = "id") val id: Int = 0,
    @Json(name = "name") val name: String = "",
    @Json(name = "description") val description: String = "",
    @Json(name = "image") val image: String? = null,
    @Json(name = "owner") val owner: ListUser? = null,
    @Json(name = "collaborators") val collaborators: List<ListUser> = emptyList(),
    @Json(name = "viewers") val viewers: List<ListUser> = emptyList(),
    @Json(name = "items_count") val itemsCount: Int = 0,
    @Json(name = "latest_update") val latestUpdate: String? = null,
    @Json(name = "visibility") val visibility: String = "private",
    @Json(name = "is_public") val isPublic: Boolean = false,
    @Json(name = "is_unlisted") val isUnlisted: Boolean = false,
    @Json(name = "public_slug") val publicSlug: String = "",
    @Json(name = "allow_recommendations") val allowRecommendations: Boolean = false,
    @Json(name = "is_smart") val isSmart: Boolean = false,
    @Json(name = "tags") val tags: List<String> = emptyList(),
    @Json(name = "include_notes") val includeNotes: Boolean = false,
    @Json(name = "completed_count") val completedCount: Int = 0,
    @Json(name = "completion_percent") val completionPercent: Int? = null,
    @Json(name = "media_type_breakdown") val mediaTypeBreakdown: List<ListMediaTypeBreakdown> = emptyList(),
) {
    val isPrivate: Boolean get() = visibility == "private"
    val isPubliclyVisible: Boolean get() = visibility == "public"
    val isUnlistedVisible: Boolean get() = visibility == "unlisted"
}

@JsonClass(generateAdapter = true)
data class ListUser(
    @Json(name = "id") val id: Int? = null,
    @Json(name = "username") val username: String? = null,
)

@JsonClass(generateAdapter = true)
data class ListMediaTypeBreakdown(
    @Json(name = "value") val value: String = "",
    @Json(name = "label") val label: String = "",
    @Json(name = "count") val count: Int = 0,
    @Json(name = "percent") val percent: Int = 0,
    @Json(name = "color") val color: String = "",
)

@JsonClass(generateAdapter = true)
data class ListPage(
    @Json(name = "pagination") val pagination: Pagination = Pagination(),
    @Json(name = "results") val results: List<CustomList> = emptyList(),
)

/**
 * A list membership on a media detail.
 *
 * Floppy returns `lists` on `/media/{media_type}/{source}/{media_id}/` as
 * membership objects, not as the full list objects the list index returns.
 * `list_item_id` is nullable in practice.
 */
@JsonClass(generateAdapter = true)
data class ListMembership(
    @Json(name = "list_id") val listId: Int = 0,
    @Json(name = "list_item_id") val listItemId: Int? = null,
)

/** Body of `POST /api/v1/lists/`. */
@JsonClass(generateAdapter = true)
data class CreateListRequest(
    @Json(name = "name") val name: String,
    @Json(name = "description") val description: String,
    @Json(name = "visibility") val visibility: String,
    @Json(name = "allow_recommendations") val allowRecommendations: Boolean,
    @Json(name = "tags") val tags: List<String> = emptyList(),
)

/**
 * Body of `PATCH /api/v1/lists/{id}/`.
 *
 * Null fields are omitted by Moshi, so a partial update only sends what changed.
 */
@JsonClass(generateAdapter = true)
data class UpdateListRequest(
    @Json(name = "name") val name: String? = null,
    @Json(name = "description") val description: String? = null,
    @Json(name = "visibility") val visibility: String? = null,
    @Json(name = "allow_recommendations") val allowRecommendations: Boolean? = null,
    @Json(name = "tags") val tags: List<String>? = null,
)
