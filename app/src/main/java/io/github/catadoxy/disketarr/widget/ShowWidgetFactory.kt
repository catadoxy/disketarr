package io.github.catadoxy.disketarr.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.view.View
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import io.github.catadoxy.disketarr.R
import io.github.catadoxy.disketarr.data.SettingsStore
import io.github.catadoxy.disketarr.data.model.MediaStatus
import io.github.catadoxy.disketarr.data.model.SearchResult
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking

class ShowWidgetFactory(
    private val context: Context,
    intent: Intent,
) : RemoteViewsService.RemoteViewsFactory {

    private class Row(val item: SearchResult, val poster: Bitmap?)

    private val appWidgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)

    /**
     * The rows on screen.
     *
     * Replaced in one go rather than edited in place: the launcher reads them
     * from another thread while a refresh is running, and a half-cleared list
     * would come back as "no shows".
     */
    @Volatile
    private var rows: List<Row> = emptyList()

    /**
     * State of the last load. A widget action asks for several refreshes in a
     * row (the launcher sometimes ignores the first), and every refresh used to
     * re-fetch the list and rebuild every poster - which made the list blank
     * and the posters flash. Reuse the loaded rows while nothing relevant has
     * changed.
     */
    private var lastLoadAt = 0L
    private var lastLoadKey: String? = null
    private var lastPending: Set<String> = emptySet()
    private var hasLoaded = false

    override fun onCreate() = Unit

    /**
     * Fetches the rows and downloads their posters. `RemoteViewsFactory` has no
     * way to signal "data ready" later, so this blocks (as it did before); poster
     * downloads are memory-cached and time-limited to keep it short.
     *
     * A refresh that cannot reach Floppy keeps the last list that did load, so
     * the widget never blanks out because of one failed update.
     */
    override fun onDataSetChanged() {
        val prefs = context.getSharedPreferences(ShowWidgetData.PREFS, Context.MODE_PRIVATE)
        val config = ShowWidgetData.config(context, appWidgetId)

        val pending = WidgetPendingWatches.snapshot(context)
        val cached = ShowWidgetData.readCache(context, appWidgetId, config.type)
        val loadKey = listOf(
            config.type,
            config.sort,
            config.filter,
            config.source,
            config.direction,
            config.posterSize,
        ).joinToString("|")
        val now = android.os.SystemClock.elapsedRealtime()
        val useCacheOnce = prefs.getBoolean(ShowWidgetData.useCacheOnceKey(appWidgetId), false)
        if (useCacheOnce) {
            prefs.edit().remove(ShowWidgetData.useCacheOnceKey(appWidgetId)).apply()
        }

        if (!useCacheOnce &&
            hasLoaded &&
            pending == lastPending &&
            loadKey == lastLoadKey &&
            now - lastLoadAt < RELOAD_DEBOUNCE_MS
        ) {
            return
        }

        val hasCache = ShowWidgetData.hasCache(context, appWidgetId, config.type)
        val useCache = (pending.isNotEmpty() || useCacheOnce) && hasCache

        // A tap queued a watch and the server has not confirmed it yet. Reuse
        // the cached list instead of asking Floppy: a fresh fetch would return
        // the same episode and put the optimistically hidden row right back.
        // `useCacheOnce` is the worker's prefetched post-write list: it is
        // already fresh, so rendering it now avoids another network round-trip.
        val items = if (useCache) {
            ShowWidgetData.sortItems(cached, config.sort, config.direction)
        } else {
            runCatching {
                val settings = SettingsStore(context)
                if (!settings.isConfigured) {
                    rows = emptyList()
                    return
                }
                runBlocking { ShowWidgetData.load(settings, config) }
            }.getOrNull()
        }

        if (items != null) {
            // Save the unfiltered list if it came from the network. The worker
            // has already saved its prefetched list; do not overwrite it with a
            // cache read.
            if (!useCache && items.isNotEmpty()) {
                ShowWidgetData.saveCache(context, appWidgetId, config.type, items)
            }
            rows = toRows(items.withPendingWatch(pending))
        } else {
            // The server was unreachable (or the settings could not be opened):
            // show the last list that loaded instead of nothing.
            android.util.Log.w("ShowWidget", "Floppy unreachable; showing ${cached.size} cached rows")
            rows = toRows(
                ShowWidgetData.sortItems(cached, config.sort, config.direction)
                    .withPendingWatch(pending),
            )
        }

        lastPending = pending
        lastLoadKey = loadKey
        lastLoadAt = now
        hasLoaded = true
    }

    private fun toRows(items: List<SearchResult>): List<Row> = runBlocking {
        // One request per poster, in parallel: done one after another a slow
        // connection can outlast the launcher's patience and blank the widget.
        items.map { item ->
            async(Dispatchers.IO) { Row(item, WidgetImages.load(item.image)) }
        }.awaitAll()
    }

    /**
     * Keeps the tapped row in the list while its write is queued. Removing it
     * made the show disappear until the next episode came back; SeriesGuide
     * instead keeps the row and changes what it shows.
     */
    private fun List<SearchResult>.withPendingWatch(pending: Set<String>): List<SearchResult> =
        map { item ->
            if (item.matchesPendingWatch(pending)) item.copy(pendingWatch = true) else item
        }

    override fun getCount(): Int = rows.size

    override fun getViewAt(position: Int): RemoteViews {
        // The row can be gone if a refresh replaced the list between getCount
        // and this call; show an empty row rather than crash.
        val row = rows.getOrNull(position) ?: return RemoteViews(context.packageName, R.layout.widget_list_item_small)
        val item = row.item
        val prefs = context.getSharedPreferences(WIDGET_PREFS, Context.MODE_PRIVATE)
        val type = prefs.getString("type_$appWidgetId", "upcoming") ?: "upcoming"
        val largeFont = prefs.getBoolean("largefont_$appWidgetId", false)
        val posterSize = prefs.getString("postersize_$appWidgetId", "medium") ?: "medium"
        val isDark = isWidgetDark(context, appWidgetId)
        val bgOpacity = prefs.getInt("bg_$appWidgetId", 100)

        val layoutId = when (posterSize) {
            "small" -> R.layout.widget_list_item_small
            "medium" -> R.layout.widget_list_item_medium
            else -> R.layout.widget_list_item
        }
        val views = RemoteViews(context.packageName, layoutId)
        val rowBg = if (bgOpacity == 0) 0x00000000 else if (isDark) DARK_ROW else LIGHT_ROW
        views.setInt(R.id.item_root, "setBackgroundColor", rowBg)

        val (targetW, targetH) = when (posterSize) {
            "small" -> 32 to 45
            "large" -> 58 to 80
            else -> 46 to 64
        }
        if (row.poster != null) {
            val scaled = android.graphics.Bitmap.createScaledBitmap(row.poster, targetW, targetH, true)
            views.setImageViewBitmap(R.id.item_poster, scaled)
        } else {
            views.setImageViewResource(R.id.item_poster, android.R.drawable.ic_menu_gallery)
        }

        val primary = if (isDark) DARK_PRIMARY else LIGHT_PRIMARY
        val secondary = if (isDark) DARK_SECONDARY else LIGHT_SECONDARY

        // History rows carry the episode name in `title`; lead with the show.
        views.setTextViewText(R.id.item_title, item.seriesTitle ?: item.title ?: "Untitled")
        views.setFloat(R.id.item_title, "setTextSize", if (largeFont) 16f else 14f)
        views.setTextColor(R.id.item_title, primary)

        val pending = item.pendingWatch
        val moment = parseMoment(item.nextEpisode?.airDate ?: item.lastWatchedAt)
        // Library episodes report a midnight placeholder rather than a real air
        // time, so shows only show the channel; upcoming keeps its air time.
        val meta = listOfNotNull(
            item.studio?.takeIf { it.isNotBlank() },
            moment?.takeIf { type != "shows" }?.let { TIME_FORMAT.format(it) },
        ).joinToString(" · ")
        views.setTextViewText(R.id.item_meta, meta)
        views.setFloat(R.id.item_meta, "setTextSize", if (largeFont) 13f else 12f)
        views.setTextColor(R.id.item_meta, secondary)

        views.setTextViewText(R.id.item_episode, episodeLabel(item).orEmpty())
        views.setFloat(R.id.item_episode, "setTextSize", if (largeFont) 14f else 13f)
        views.setTextColor(R.id.item_episode, if (pending) secondary else primary)

        views.setTextViewText(
            R.id.item_date,
            if (pending) "" else moment?.let { formatDate(it) }.orEmpty(),
        )
        views.setFloat(R.id.item_date, "setTextSize", if (largeFont) 13f else 12f)
        views.setTextColor(R.id.item_date, secondary)

        views.setInt(R.id.item_check, "setColorFilter", primary)
        val markable = !pending &&
            item.nextEpisode?.seasonNumber != null &&
            item.nextEpisode?.episodeNumber != null
        views.setViewVisibility(R.id.item_check, if (markable) View.VISIBLE else View.INVISIBLE)

        // Both the row content and the checkmark carry their own fill-in intent;
        // the host combines whichever view was tapped with the collection's
        // template. They must be siblings - a child inside the tappable content
        // never receives its own action.
        views.setOnClickFillInIntent(R.id.item_content, fillInIntent(item, WidgetActionReceiver.ACTION_OPEN))
        if (markable) {
            views.setOnClickFillInIntent(
                R.id.item_check,
                fillInIntent(item, WidgetActionReceiver.ACTION_MARK_WATCHED),
            )
        }
        return views
    }

    private fun fillInIntent(item: SearchResult, action: String): Intent = Intent().apply {
        putExtra(WidgetActionReceiver.EXTRA_ACTION, action)
        putExtra(WidgetActionReceiver.EXTRA_APPWIDGET_ID, appWidgetId)
        putExtra(WidgetActionReceiver.EXTRA_SOURCE, item.source)
        putExtra(WidgetActionReceiver.EXTRA_MEDIA_TYPE, item.mediaType)
        putExtra(WidgetActionReceiver.EXTRA_MEDIA_ID, item.mediaId)
        // The Floppy library the title lives in. A show can be tracked in the
        // TV and in the Anime library at once, and the watch has to land in
        // the same one the row came from.
        putExtra(WidgetActionReceiver.EXTRA_LIBRARY, item.libraryMediaType.orEmpty())
        putExtra(WidgetActionReceiver.EXTRA_SEASON, item.nextEpisode?.seasonNumber ?: -1)
        putExtra(WidgetActionReceiver.EXTRA_EPISODE, item.nextEpisode?.episodeNumber ?: -1)
    }

    override fun getLoadingView(): RemoteViews? = null

    override fun getViewTypeCount(): Int = 1

    override fun getItemId(position: Int): Long = position.toLong()

    override fun hasStableIds(): Boolean = false

    override fun onDestroy() {
        rows = emptyList()
    }

    private companion object {
        const val WIDGET_PREFS = "widget_prefs"

        /** Ignore refresh passes that arrive right after a completed load. */
        const val RELOAD_DEBOUNCE_MS = 4_000L

        const val LIGHT_ROW = 0xFFF3F4F6.toInt()
        const val DARK_ROW = 0xFF374151.toInt()
        const val LIGHT_PRIMARY = 0xFF111827.toInt()
        const val DARK_PRIMARY = 0xFFF9FAFB.toInt()
        const val LIGHT_SECONDARY = 0xFF6B7280.toInt()
        const val DARK_SECONDARY = 0xFF9CA3AF.toInt()
    }
}

private val TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
private val DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE d MMM", Locale.getDefault())
private val DATE_WITH_YEAR_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE d MMM yyyy", Locale.getDefault())

/** "2x03 Purpose" - the episode code plus title when either is available. */
private fun episodeLabel(item: SearchResult): String? {
    if (item.pendingWatch) return "Marking watched..."
    val episode = item.nextEpisode ?: return null
    val season = episode.seasonNumber
    val number = episode.episodeNumber
    val code = when {
        season != null && number != null -> "${season}x${number.toString().padStart(2, '0')}"
        !episode.episodeCode.isNullOrBlank() -> episode.episodeCode
        else -> null
    }
    val title = episode.title?.takeIf { it.isNotBlank() }
    return listOfNotNull(code, title).joinToString(" ").takeIf { it.isNotBlank() }
}

private fun parseMoment(raw: String?): ZonedDateTime? {
    val text = raw?.takeIf { it.isNotBlank() && !it.startsWith("0001-01-01") } ?: return null
    runCatching { OffsetDateTime.parse(text) }.getOrNull()?.let {
        return it.atZoneSameInstant(ZoneId.systemDefault())
    }
    runCatching { LocalDateTime.parse(text) }.getOrNull()?.let {
        return it.atZone(ZoneId.systemDefault())
    }
    return null
}

private fun formatDate(moment: ZonedDateTime): String =
    if (moment.year == LocalDate.now().year) {
        DATE_FORMAT.format(moment)
    } else {
        DATE_WITH_YEAR_FORMAT.format(moment)
    }

/**
 * True when no aired episode is left to watch.
 *
 * `episodes_left` counts the released-but-unwatched episodes, so zero means
 * there is nothing to watch right now — whether more is announced or not.
 * The announced total is deliberately not consulted: both the list payload
 * and (for unaired seasons) the season rows can report it as 0 while a
 * further season exists (Fallout). The widget lists what can be watched, so
 * such a show is left out until the next episode is out. Planning entries
 * are untouched: a planned show's aired episodes are all unwatched by
 * definition, and the "Planned" filter asks for exactly those rows.
 */
internal fun SearchResult.isCaughtUpWithUpcoming(): Boolean =
    status == MediaStatus.IN_PROGRESS &&
        episodesLeft != null && episodesLeft <= 0
