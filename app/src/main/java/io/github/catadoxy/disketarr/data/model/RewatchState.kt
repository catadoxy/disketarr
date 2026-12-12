package io.github.catadoxy.disketarr.data.model

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

/**
 * One progress triple from the rewatch state payload.
 *
 * [percent] is null when the catalogue cannot supply a total, so every field
 * stays nullable and a missing number must never be read as zero.
 */
@JsonClass(generateAdapter = true)
data class RewatchProgress(
    @Json(name = "watched") val watched: Int? = null,
    @Json(name = "total") val total: Int? = null,
    @Json(name = "percent") val percent: Int? = null,
)

/**
 * The current rewatch run for a show or one of its seasons.
 *
 * `GET .../rewatch/` answers with this shape (plus a `media`/`scope` address
 * block the app does not need) and every POST action returns the fresh state,
 * so the screen can adopt it without a re-read. Two kinds of run exist and are
 * never conflated:
 *
 * - `explicit` — a pass the user started ("Rewatch"); it can be ended.
 * - `inferred` — repeat plays the server recognised as a replay; it can only
 *   be cancelled by its [runKey], which never deletes the plays behind it.
 *
 * Every property carries a default, as everywhere in the models: Floppy
 * releases differ, and one renamed field must not break the details screen.
 */
@JsonClass(generateAdapter = true)
data class RewatchState(
    @Json(name = "active") val active: Boolean = false,
    @Json(name = "kind") val kind: String? = null,
    @Json(name = "started_at") val startedAt: String? = null,
    @Json(name = "run_key") val runKey: String? = null,
    @Json(name = "season_numbers") val seasonNumbers: List<Int> = emptyList(),
    @Json(name = "rewatch") val rewatch: RewatchProgress? = null,
    @Json(name = "lifetime") val lifetime: RewatchProgress? = null,
    @Json(name = "catalogue_unavailable") val catalogueUnavailable: Boolean = false,
    /** Present on start answers: the pass was already open, nothing changed. */
    @Json(name = "already_active") val alreadyActive: Boolean? = null,
    /** Present on start answers: seasons left alone because already covered. */
    @Json(name = "skipped_season_numbers") val skippedSeasonNumbers: List<Int> = emptyList(),
) {
    val isExplicit: Boolean get() = kind == "explicit"
    val isInferred: Boolean get() = kind == "inferred"

    /**
     * The pass is fully replayed. This can still read as an active inferred run
     * for one finished season while a show-level run continues on later
     * seasons, so a 100% pass must not offer End/Cancel any more.
     */
    val isFinished: Boolean
        get() = active &&
            rewatch?.total?.let { it > 0 } == true &&
            rewatch?.watched == rewatch?.total

    /** A run the user can still act on (end an explicit pass, cancel an inferred one). */
    val actionable: Boolean get() = active && !isFinished
}

/** Body of a rewatch action POST. Null optionals are omitted by the converter. */
@JsonClass(generateAdapter = true)
data class RewatchActionRequest(
    @Json(name = "action") val action: String,
    /** `YYYY-MM-DD` or ISO timestamp; absent starts the pass now. */
    @Json(name = "rewatch_started_at") val rewatchStartedAt: String? = null,
    /** Required to cancel an inferred run; identifies the displayed run. */
    @Json(name = "run_key") val runKey: String? = null,
)
