package io.github.catadoxy.disketarr.widget

import android.content.Context
import io.github.catadoxy.disketarr.data.model.LibraryType
import io.github.catadoxy.disketarr.data.model.SearchResult
import org.json.JSONObject

/**
 * Watches the widget has been asked to mark, but Floppy has not confirmed yet.
 *
 * The widget updates optimistically: a tap hides the row immediately and the
 * API call is queued in WorkManager. The factory filters these keys out of the
 * cached list while the call is in flight, so a normal refresh cannot bring the
 * row back before the server knows about it.
 *
 * Entries expire so a job that never runs (or is lost with the process) cannot
 * hide a row forever.
 */
internal object WidgetPendingWatches {

    private const val PREFS = "widget_prefs"
    private const val KEY = "pending_watched"
    private const val TTL_MS = 15 * 60 * 1000L
    private const val MAX_PENDING = 32

    private val lock = Any()

    fun add(context: Context, key: String) = synchronized(lock) {
        val now = System.currentTimeMillis()
        val entries = read(context, now).toMutableMap()
        entries[key] = now
        while (entries.size > MAX_PENDING) {
            val oldest = entries.minByOrNull { it.value }?.key ?: break
            entries.remove(oldest)
        }
        write(context, entries)
    }

    fun remove(context: Context, key: String) = synchronized(lock) {
        val now = System.currentTimeMillis()
        val entries = read(context, now).toMutableMap()
        entries.remove(key)
        write(context, entries)
    }

    /** The keys still waiting for the API, with expired entries dropped. */
    fun snapshot(context: Context): Set<String> = synchronized(lock) {
        val now = System.currentTimeMillis()
        val entries = read(context, now)
        // Persist the cleanup so expired keys do not accumulate.
        write(context, entries)
        entries.keys
    }

    private fun read(context: Context, now: Long): Map<String, Long> {
        val raw = prefs(context).getString(KEY, null) ?: return emptyMap()
        return runCatching {
            val json = JSONObject(raw)
            buildMap {
                json.keys().forEach { key ->
                    val added = json.optLong(key, 0L)
                    if (added > 0 && now - added <= TTL_MS) put(key, added)
                }
            }
        }.getOrDefault(emptyMap())
    }

    private fun write(context: Context, entries: Map<String, Long>) {
        val json = JSONObject()
        entries.forEach { (key, added) -> json.put(key, added) }
        prefs(context).edit().putString(KEY, json.toString()).apply()
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}

/** The library the worker will use for this row, normalized the same way. */
internal fun widgetLibrary(library: String?): String =
    LibraryType.apiParam(library) ?: LibraryType.TV

/**
 * Identity of one episode watch. A title can be in more than one library, so
 * the library is part of the key; the {source, media_id} pair alone is not
 * enough.
 */
internal fun widgetWatchKey(
    source: String,
    mediaId: String,
    library: String?,
    season: Int,
    episode: Int,
): String = listOf(
    source,
    mediaId,
    widgetLibrary(library),
    season.toString(),
    episode.toString(),
).joinToString("|")

/** True when [this] row is the episode a pending tap is waiting on. */
internal fun SearchResult.matchesPendingWatch(pending: Set<String>): Boolean {
    if (pending.isEmpty()) return false
    val episode = nextEpisode ?: return false
    val season = episode.seasonNumber ?: return false
    val number = episode.episodeNumber ?: return false
    return widgetWatchKey(source, mediaId, libraryMediaType, season, number) in pending
}
