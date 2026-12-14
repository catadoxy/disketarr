package io.github.catadoxy.disketarr.widget

import android.content.Context
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import io.github.catadoxy.disketarr.data.SettingsStore
import io.github.catadoxy.disketarr.data.model.FlexStringAdapterFactory
import io.github.catadoxy.disketarr.data.model.LibraryType
import io.github.catadoxy.disketarr.data.model.SearchResult
import io.github.catadoxy.disketarr.data.model.SeasonSummary
import io.github.catadoxy.disketarr.data.network.ApiClient
import io.github.catadoxy.disketarr.data.network.DisketarrApiService
import io.github.catadoxy.disketarr.viewmodel.AnimeLibraryMode
import io.github.catadoxy.disketarr.viewmodel.asHistoryItems
import io.github.catadoxy.disketarr.viewmodel.asSeasonEpisodes
import io.github.catadoxy.disketarr.viewmodel.asSeasonSummaries
import io.github.catadoxy.disketarr.viewmodel.asUpcomingItems
import io.github.catadoxy.disketarr.viewmodel.extractRowsSafely
import io.github.catadoxy.disketarr.viewmodel.toSearchResults
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/**
 * Loading and caching of the rows behind the widget.
 *
 * Shared by the [ShowWidgetFactory] and [MarkWatchedWorker]: the worker fetches
 * the post-write list before it lets the widget repaint, so the next episode is
 * already in the cache when the optimistic row is replaced.
 */
internal object ShowWidgetData {

    const val PREFS = "widget_prefs"
    const val MAX_ROWS = 20

    /** Everything the widget's configuration screen can change. */
    data class Config(
        val type: String,
        val sort: String,
        val filter: String,
        val source: String,
        val direction: String,
        val posterSize: String,
    )

    fun config(context: Context, appWidgetId: Int): Config {
        val prefs = prefs(context)
        return Config(
            type = prefs.getString("type_$appWidgetId", "upcoming") ?: "upcoming",
            sort = prefs.getString("sort_$appWidgetId", "latest") ?: "latest",
            filter = prefs.getString("filter_$appWidgetId", "active") ?: "active",
            source = prefs.getString("source_$appWidgetId", "both") ?: "both",
            direction = prefs.getString("direction_$appWidgetId", "desc") ?: "desc",
            posterSize = prefs.getString("postersize_$appWidgetId", "medium") ?: "medium",
        )
    }

    suspend fun load(settings: SettingsStore, config: Config): List<SearchResult> {
        val today = LocalDate.now()
        val service = ApiClient.getService(settings)
        val fetched = when (config.type) {
            // The flat list costs the server ~10s to aggregate (history is
            // thousands of entries); the widget's update window aborts that
            // request. Day buckets answer in well under a second.
            "recent" -> service.listHistory(limit = 30)
                .asHistoryItems(setOf("tv", "season", "episode"))
            "shows" -> {
                val statuses = when (config.filter) {
                    "inprogress" -> listOf("1")
                    "planned" -> listOf("0")
                    "all" -> null
                    else -> listOf("0", "1")
                }
                // Floppy decides whether the anime have a library of their
                // own. When they are filed in the TV library there is no Anime
                // list to read, so only the TV one is used - the same rule the
                // app's tabs follow.
                val mode = AnimeLibraryMode.read(service) ?: settings.animeLibraryMode
                val libraries = when {
                    !AnimeLibraryMode.hasAnimeLibrary(mode) -> listOf(LibraryType.TV)
                    config.source == "tv" -> listOf(LibraryType.TV)
                    config.source == "anime" -> listOf(LibraryType.ANIME)
                    else -> listOf(LibraryType.TV, LibraryType.ANIME)
                }
                libraries
                    .flatMap { library ->
                        service.listTrackedMediaRaw(
                            mediaType = library,
                            statuses = statuses,
                            limit = 60,
                        ).extractRowsSafely().toSearchResults()
                    }
                    // The same title can be filed in more than one library at once.
                    .distinctBy { "${it.source}|${it.mediaId}" }
                    // Caught-up filtering happens after enrichment below: the
                    // list payload's left counts are 0/0 for a show like
                    // Fallout whose remaining season only exists in the
                    // seasons payload (unaired), so only the enriched counts
                    // can tell "nothing to watch" from "ended".
            }
            else -> {
                // The calendar answers one month at a time, in air-date order,
                // and `limit` counts rows from the start of the month - so both
                // the current and the next month are read, with a limit that
                // covers a whole month, or the week at the end of the month
                // would be cut off.
                val months = listOf(today, today.plusMonths(1))
                months.flatMap { month ->
                    service.upcomingCalendar(
                        month = month.monthValue,
                        year = month.year,
                        limit = 200,
                    ).asUpcomingItems()
                }.filter { item ->
                    val air = item.nextEpisode?.airDate?.take(10) ?: return@filter false
                    val date = runCatching { LocalDate.parse(air) }.getOrNull() ?: return@filter false
                    !date.isBefore(today) && !date.isAfter(today.plusDays(7))
                }
            }
        }

        // Shows need the season data before sorting: the list endpoint returns
        // no next_episode (and therefore no air date) for library shows.
        val prepared = if (config.type == "shows") enrichShows(service, fetched) else fetched

        // Caught up, with only unreleased episodes left: there is nothing to
        // watch yet. Checked on the enriched counts (see enrichShow).
        val visible = if (config.type == "shows") {
            prepared.filterNot { it.isCaughtUpWithUpcoming() }
        } else {
            prepared
        }

        return sortItems(visible, config.sort, config.direction).take(MAX_ROWS)
    }

    fun sortItems(
        items: List<SearchResult>,
        sort: String,
        direction: String,
    ): List<SearchResult> {
        val order = when (sort) {
            "title" -> compareBy<SearchResult> { it.title.orEmpty().lowercase() }
            // Shows with a next episode come first; fully watched shows have no
            // episode date and would otherwise outrank in-progress shows with
            // their (older) last-watched timestamps.
            "oldest" -> compareBy<SearchResult> { it.nextEpisode == null }
                .thenBy { it.episodeOrWatchDate() }
            "lastwatched" -> compareByDescending<SearchResult> { it.lastWatchedAt.orEmpty() }
            "remaining" -> compareByDescending<SearchResult> { it.episodesLeft ?: 0 }
            else -> compareByDescending<SearchResult> { it.nextEpisode != null }
                .thenByDescending { it.episodeOrWatchDate() }
        }
        // "Descending" keeps each sort's usual order (newest first, most
        // episodes left first, A-Z for titles); "Ascending" reverses it.
        return items.sortedWith(if (direction == "asc") order.reversed() else order)
    }

    /**
     * The tracked-media list omits `next_episode` for library shows; only the
     * season rows carry it, and they leave `air_date` empty for already-aired
     * episodes. This fills both in (one seasons call plus one episodes call per
     * show, run concurrently) so date sorts and the row's episode date are real.
     */
    private suspend fun enrichShows(
        service: DisketarrApiService,
        items: List<SearchResult>,
    ): List<SearchResult> = runCatching {
        coroutineScope {
            items.map { item ->
                async(Dispatchers.IO) { enrichShow(service, item) }
            }.awaitAll()
        }
    }.getOrDefault(items)

    private suspend fun enrichShow(service: DisketarrApiService, item: SearchResult): SearchResult {
        val known = item.nextEpisode
        // A show's seasons live in their own library - the TV Seasons library
        // for a TV show, the Anime library for an anime - and asking for the
        // wrong one hides the watched state.
        val seasonLibrary = LibraryType.seasonLibrary(item.libraryMediaType)
        val episodeLibrary = LibraryType.episodeLibrary(item.libraryMediaType)

        // The list payload's left counts can be 0/0 for a caught-up show whose
        // remaining season is unaired (the list does not count it), which
        // makes the caught-up filter blind. Season rows are authoritative, so
        // fetch them whenever the counts are missing or read as "nothing
        // left" while the entry claims to be in progress.
        val needsSummaries = known?.seasonNumber == null ||
            known?.episodeNumber == null ||
            item.episodesLeft == null ||
            item.totalEpisodesLeft == null ||
            (item.episodesLeft == 0 && (item.totalEpisodesLeft ?: 0) == 0)
        val summaries = if (needsSummaries) {
            runCatching {
                service.listSeasonsRaw(item.mediaType, item.source, item.mediaId, seasonLibrary)
                    .asSeasonSummaries()
            }.getOrNull().orEmpty()
        } else {
            emptyList()
        }
        val counted = item.withSeasonLeftCounts(summaries)

        val next = known?.takeIf { it.seasonNumber != null && it.episodeNumber != null }
            ?: summaries.mapNotNull { it.nextEpisode }.firstOrNull()
            ?: return counted

        val season = next.seasonNumber ?: return counted.copy(nextEpisode = next)
        val number = next.episodeNumber ?: return counted.copy(nextEpisode = next)
        if (next.airDate != null) return counted.copy(nextEpisode = next)

        val airDate = runCatching {
            service.listSeasonEpisodesRaw(item.mediaType, item.source, item.mediaId, season, episodeLibrary)
                .asSeasonEpisodes(season)
                .firstOrNull { it.episodeNumber == number }
                ?.airDate
        }.getOrNull()

        return counted.copy(nextEpisode = if (airDate == null) next else next.copy(airDate = airDate))
    }

    fun readCache(context: Context, appWidgetId: Int, type: String): List<SearchResult> {
        val raw = prefs(context).getString(cacheKey(type, appWidgetId), null) ?: return emptyList()
        return runCatching { itemsAdapter.fromJson(raw) }.getOrNull().orEmpty()
    }

    fun hasCache(context: Context, appWidgetId: Int, type: String): Boolean =
        prefs(context).contains(cacheKey(type, appWidgetId))

    /**
     * Writes the list even when it is empty: the worker uses this to mark a
     * prefetched refresh as ready, and the factory must be able to show an
     * empty list without falling back to the network.
     */
    fun saveCache(context: Context, appWidgetId: Int, type: String, items: List<SearchResult>) {
        runCatching {
            prefs(context).edit()
                .putString(cacheKey(type, appWidgetId), itemsAdapter.toJson(items))
                .apply()
        }
    }

    fun useCacheOnceKey(appWidgetId: Int): String = "use_cache_once_$appWidgetId"

    private fun cacheKey(type: String, appWidgetId: Int): String = "cache_${type}_$appWidgetId"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private val moshi: Moshi = Moshi.Builder()
        .add(FlexStringAdapterFactory)
        .add(KotlinJsonAdapterFactory())
        .build()

    private val itemsAdapter = moshi.adapter<List<SearchResult>>(
        Types.newParameterizedType(List::class.java, SearchResult::class.java),
    )
}

/**
 * Replaces the left counts with the season rows' totals. The seasons payload
 * is the only place an unaired announced season shows up as left episodes;
 * the list payload reports 0/0 for such shows.
 */
internal fun SearchResult.withSeasonLeftCounts(
    summaries: List<SeasonSummary>,
): SearchResult {
    if (summaries.isEmpty()) return this
    return copy(
        episodesLeft = summaries.sumOf { it.episodesLeft ?: 0 },
        totalEpisodesLeft = summaries.sumOf { it.totalEpisodesLeft ?: 0 },
    )
}

/**
 * Disketarr reports a placeholder `0001-01-01` air date for episodes with no
 * known release date, and tracked shows often omit `next_episode` entirely.
 * Treat both as "no date" so date-based sorts fall back to the last-watched
 * timestamp instead of collapsing into the API's original order.
 */
private fun String?.validDateOrNull(): String? {
    val text = this?.take(10)?.trim().orEmpty()
    return text.takeIf { it.isNotBlank() && it != "0001-01-01" }
}

/** Episode air date when known, otherwise the last-watched date, otherwise empty. */
private fun SearchResult.episodeOrWatchDate(): String =
    nextEpisode?.airDate.validDateOrNull()
        ?: lastWatchedAt.validDateOrNull()
        ?: ""
