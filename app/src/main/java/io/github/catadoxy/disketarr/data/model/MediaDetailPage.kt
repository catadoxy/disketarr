package io.github.catadoxy.disketarr.data.model

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

/**
 * The native detail-page contract.
 *
 * The app mostly uses the smaller `/media/.../` payload, but linked production
 * companies only exist in this page's `secondary` block.
 */
@JsonClass(generateAdapter = true)
data class MediaDetailPage(
    @Json(name = "secondary") val secondary: MediaDetailSecondary? = null,
)

@JsonClass(generateAdapter = true)
data class MediaDetailSecondary(
    @Json(name = "studios_linked") val studiosLinked: List<LinkedStudio> = emptyList(),
)
