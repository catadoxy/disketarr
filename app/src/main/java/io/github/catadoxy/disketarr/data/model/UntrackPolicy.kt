package io.github.catadoxy.disketarr.data.model

/**
 * Whether removing this title from the library is safe from the app's point of
 * view.
 *
 * Floppy's `DELETE /api/v1/media/...` removes the tracked entry **and all of
 * its consumptions**, which is the entire watch history. Only a planning entry
 * with no logged plays can be untracked without losing history.
 */
fun MediaDetail.isSafeToUntrack(): Boolean {
    val entries = consumptions.orEmpty()
    val current = entries.firstOrNull() ?: return false
    if (current.status != MediaStatus.PLANNING) return false
    if ((current.progress ?: 0.0) > 0.0) return false
    if (current.score != null) return false
    if (!current.startDate.isNullOrBlank() || !current.endDate.isNullOrBlank()) return false
    val entryCount = maxOf(consumptionsNumber ?: 0, entries.size)
    return entryCount <= 1
}
