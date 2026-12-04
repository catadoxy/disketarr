package io.github.catadoxy.disketarr.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.catadoxy.disketarr.data.AppCacheRepository
import io.github.catadoxy.disketarr.data.SettingsStore
import io.github.catadoxy.disketarr.data.repository.DisketarrRepository
import io.github.catadoxy.disketarr.data.model.DiscoverRail
import io.github.catadoxy.disketarr.data.model.LibraryType
import io.github.catadoxy.disketarr.data.model.MediaStatus
import io.github.catadoxy.disketarr.data.model.SearchResult
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.catadoxy.disketarr.data.network.DisketarrApiService
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.time.LocalDate

/** A tab on the Shows or Movies screen. */
enum class BrowseTab(val label: String) {
    DISCOVER("Discover"),
    IN_PROGRESS("In progress"),
    HISTORY("History"),
    UPCOMING("Upcoming"),
    WATCHED("Watched"),
    PLANNED("Planned"),
}

/** Shows: what you are watching, what is next, and what you have watched. */
val SHOW_TABS = listOf(
    BrowseTab.DISCOVER,
    BrowseTab.IN_PROGRESS,
    BrowseTab.HISTORY,
    BrowseTab.UPCOMING,
    BrowseTab.WATCHED,
)

/** Movies: discovery, watch history, planned and everything already watched. */
val MOVIE_TABS = listOf(
    BrowseTab.DISCOVER,
    BrowseTab.PLANNED,
    BrowseTab.HISTORY,
    BrowseTab.WATCHED,
)

/**
 * Tabs backed by the filtered media list. Discover is curated and History reads
 * the history endpoint, so neither accepts the media-list filter parameters.
 * History and Upcoming have their own endpoint-specific filter menus instead.
 */
internal val FILTERABLE_TABS = setOf(BrowseTab.IN_PROGRESS, BrowseTab.WATCHED, BrowseTab.PLANNED)

/**
 * Movie History is backed by the tracked media list. It used to pin Completed;
 * these are the statuses the tab can now show. Planned is deliberately absent -
 * it is a library state, not a history one.
 */
internal val MOVIE_HISTORY_DEFAULT_STATUS: String = MediaStatus.COMPLETED.toString()

internal val MOVIE_HISTORY_STATUS_OPTIONS: List<Pair<String?, String>> = listOf(
    null to "All statuses",
    MediaStatus.IN_PROGRESS.toString() to "In progress",
    MediaStatus.PAUSED.toString() to "Paused",
    MediaStatus.COMPLETED.toString() to "Completed",
    MediaStatus.DROPPED.toString() to "Dropped",
)

internal fun movieHistoryStatuses(status: String?): List<String> =
    if (status == null) {
        listOf(
            MediaStatus.IN_PROGRESS,
            MediaStatus.PAUSED,
            MediaStatus.COMPLETED,
            MediaStatus.DROPPED,
        ).map { it.toString() }
    } else {
        listOf(status)
    }

/**
 * Whether a calendar entry belongs in the tab of the given media type.
 *
 * The calendar is not media-type specific - it returns every episode that
 * airs - but each entry says which Floppy library it belongs to, and that is
 * what separates an anime episode from a TV one. An entry without a library is
 * kept in both, since nothing says otherwise.
 *
 * With the anime in the TV library there is no Anime tab, and Floppy shows
 * their episodes with the TV ones - so everything goes to the TV tab then.
 */
internal fun belongsInLibrary(
    library: String?,
    tabMediaType: String,
    mode: String? = null,
): Boolean {
    val lib = library ?: return true
    if (mode == AnimeLibraryMode.TV) return tabMediaType != LibraryType.ANIME
    return if (tabMediaType == LibraryType.ANIME) lib == LibraryType.ANIME else lib != LibraryType.ANIME
}

/**
 * A finished show is only "watched" when nothing is left, aired or announced.
 * Disketarr keeps [SearchResult.totalEpisodesLeft] for the announced remainder.
 */
internal fun SearchResult.hasNothingLeft(): Boolean = (totalEpisodesLeft ?: 0) <= 0

/**
 * Server-side filters, mapped to the query parameters the media list accepts.
 * Filtering on the server matters here because a page of media rows is large -
 * filtering a downloaded page would hide anything further down the library.
 *
 * Deliberately absent: the tracking status (each tab pins one). The rating
 * bounds are your own scores, so they back the "My rating" options; `rating`
 * itself only accepts `not_rated`.
 */
data class BrowseFilter(
    val rating: String? = null,
    val ratingMin: Double? = null,
    val ratingMax: Double? = null,
    val genre: String? = null,
    val year: String? = null,
    val progress: String? = null,
    val collection: String? = null,
    val sort: String? = null,
    val direction: String? = null,
    val query: String = "",
) {
    val isActive: Boolean
        get() = rating != null || ratingMin != null || ratingMax != null ||
            genre != null || year != null || progress != null || collection != null ||
            sort != null || query.isNotBlank()

    fun cacheKey(tab: BrowseTab): String =
        "$tab|$rating|$ratingMin|$ratingMax|$genre|$year|$progress|$collection|$sort|$direction|$query"
}

data class BrowseUiState(
    val tab: BrowseTab,
    val items: List<SearchResult> = emptyList(),
    val rails: List<DiscoverRail> = emptyList(),
    val filter: BrowseFilter = BrowseFilter(),
    /** The selected status for movie History; null means all watched statuses. */
    val historyStatus: String? = MOVIE_HISTORY_DEFAULT_STATUS,
    /** Watched-date window for show/anime History; sent to the history endpoint. */
    val historyDateFilter: HistoryDateFilter = HistoryDateFilter.ALL,
    /** Which calendar months the Upcoming tab requests. */
    val upcomingMonthFilter: UpcomingMonthFilter = UpcomingMonthFilter.THIS_AND_NEXT,
    val loading: Boolean = false,
    val error: String? = null,
    val canLoadMore: Boolean = false,
    /**
     * How many rows the server has served so far.
     *
     * The list is filtered by the library after the fact, so the paging
     * follows the server's rows, not the ones that are on screen.
     */
    val rawOffset: Int = 0,
)

/**
 * The cache key of a browse page.
 *
 * Floppy's anime library mode is part of it: with the anime filed in the TV
 * library, the TV list holds them - so a page cached under the old mode is
 * wrong and must not be served.
 */
internal fun browseCacheKey(
    mediaType: String,
    mode: String,
    filter: BrowseFilter,
    tab: BrowseTab,
): String = if (mediaType == LibraryType.MOVIE) {
    "$mediaType|${filter.cacheKey(tab)}"
} else {
    "$mediaType|$mode|${filter.cacheKey(tab)}"
}

/**
 * Backs both the Shows and Movies screens. The only difference is the media type
 * and the tab set, so the fetch logic lives here once.
 */
open class BrowseViewModel(
    private val settingsStore: SettingsStore,
    /** Centralised network access. */
    protected val repository: DisketarrRepository = DisketarrRepository(settingsStore),
    /** Offline cache. */
    protected val appCache: AppCacheRepository = AppCacheRepository(),
    /** "tv" or "movie" - also decides whether TV-only filters are offered. */
    val mediaType: String,
    /** The tabs this screen shows. */
    val tabs: List<BrowseTab>,
) : ViewModel() {

    private val pageSize = 60
    private val historyPageSize = 30

    /**
     * The Floppy library this screen shows.
     *
     * The tab is a library, not an item type: the Shows tab is the TV library
     * and the Anime tab the Anime one. A TMDB anime is a "tv" *item* that lives
     * in the Anime library, so the two are not the same thing.
     */
    private val library: String = LibraryType.forMediaType(mediaType)

    /** Cached set of tracked anime show ids (the `id` field), used to split
     *  history between the Shows and Anime tabs. */
    private var animeShowIds: Set<String>? = null

    /**
     * The anime library mode the loaded page was fetched for.
     *
     * Floppy files the anime in the TV library or in the Anime library, and
     * the two hold different titles - so a page fetched under one mode is
     * wrong under the other.
     */
    private var animeLibraryMode: String = settingsStore.animeLibraryMode

    private suspend fun animeShowIds(): Set<String> {
        animeShowIds?.let { return it }
        val ids = runCatching {
            trackedMedia(library = LibraryType.ANIME, limit = 200)
                .rows
                .mapNotNull { it.trackedId }
                .toSet()
        }.getOrDefault(emptySet())
        animeShowIds = ids
        return ids
    }

    /**
     * The tracked entries of one Floppy library.
     *
     * Floppy's list endpoint is filtered by library, so the library - not the
     * item type - is what says where a title belongs. The anime move between
     * the TV and the Anime library when the user changes Floppy's *anime
     * library mode*.
     */
    private suspend fun trackedMedia(
        library: String,
        statuses: List<String>? = null,
        offset: Int = 0,
        limit: Int = pageSize,
        filter: BrowseFilter = BrowseFilter(),
        sort: String? = null,
        direction: String? = null,
    ): TrackedLibrary = trackedMediaOfLibrary(
        service = repository.service(),
        library = library,
        statuses = statuses,
        limit = limit,
        offset = offset,
        rating = filter.rating,
        ratingMin = filter.ratingMin,
        ratingMax = filter.ratingMax,
        genre = filter.genre,
        year = filter.year,
        progress = filter.progress,
        collection = filter.collection,
        search = filter.query.takeIf { it.isNotBlank() },
        sort = sort,
        direction = direction,
    )

    private val _uiState = MutableStateFlow(BrowseUiState(tab = tabs.first()))
    val uiState: StateFlow<BrowseUiState> = _uiState.asStateFlow()

    /** History rows are episodic for shows, so keep the show's parts together. */
    private val historyTypes: Set<String> =
        if (mediaType == "movie") setOf("movie") else setOf("tv", "season", "episode")

    init {
        _uiState.value = BrowseUiState(tab = tabs.first(), filter = loadSavedFilter())
        load(tabs.first(), force = false)
        // Floppy's anime library mode decides what is in a library, so a
        // change to it makes the loaded page wrong.
        viewModelScope.launch {
            settingsStore.animeLibraryModeFlow.collect { mode ->
                if (mode == animeLibraryMode) return@collect
                animeLibraryMode = mode
                // The libraries hold different titles now, so the cached pages
                // and the known anime shows are stale.
                appCache.invalidateBrowse()
                animeShowIds = null
                load(_uiState.value.tab, force = true)
            }
        }
    }

    fun selectTab(tab: BrowseTab) {
        if (tab != _uiState.value.tab) load(tab, force = false)
    }

    fun selectHistoryStatus(status: String?) {
        if (_uiState.value.historyStatus == status) return
        _uiState.update { it.copy(historyStatus = status) }
        load(_uiState.value.tab, force = true)
    }

    fun selectHistoryDateFilter(filter: HistoryDateFilter) {
        if (_uiState.value.historyDateFilter == filter) return
        _uiState.update { it.copy(historyDateFilter = filter) }
        load(_uiState.value.tab, force = true)
    }

    fun selectUpcomingMonthFilter(filter: UpcomingMonthFilter) {
        if (_uiState.value.upcomingMonthFilter == filter) return
        _uiState.update { it.copy(upcomingMonthFilter = filter) }
        load(_uiState.value.tab, force = true)
    }

    fun applyFilter(filter: BrowseFilter) {
        _uiState.value = _uiState.value.copy(filter = filter)
        settingsStore.saveBrowseFilter(mediaType, filterToJson(filter))
        load(_uiState.value.tab, force = true)
    }

    fun forceRefresh() = load(_uiState.value.tab, force = true)

    private fun loadSavedFilter(): BrowseFilter {
        val raw = settingsStore.loadBrowseFilter(mediaType) ?: return BrowseFilter()
        return runCatching {
            val o = JSONObject(raw)
            BrowseFilter(
                rating = o.optString("rating").ifBlank { null },
                ratingMin = if (o.has("ratingMin")) o.optDouble("ratingMin") else null,
                ratingMax = if (o.has("ratingMax")) o.optDouble("ratingMax") else null,
                genre = o.optString("genre").ifBlank { null },
                year = o.optString("year").ifBlank { null },
                progress = o.optString("progress").ifBlank { null },
                collection = o.optString("collection").ifBlank { null },
                sort = o.optString("sort").ifBlank { null },
                direction = o.optString("direction").ifBlank { null },
                query = o.optString("query", ""),
            )
        }.getOrDefault(BrowseFilter())
    }

    private fun filterToJson(filter: BrowseFilter): String {
        val o = JSONObject()
        filter.rating?.let { o.put("rating", it) }
        filter.ratingMin?.let { o.put("ratingMin", it) }
        filter.ratingMax?.let { o.put("ratingMax", it) }
        filter.genre?.let { o.put("genre", it) }
        filter.year?.let { o.put("year", it) }
        filter.progress?.let { o.put("progress", it) }
        filter.collection?.let { o.put("collection", it) }
        filter.sort?.let { o.put("sort", it) }
        filter.direction?.let { o.put("direction", it) }
        o.put("query", filter.query)
        return o.toString()
    }

    fun loadMore() {
        val state = _uiState.value
        if (state.loading || !state.canLoadMore) return
        load(state.tab, force = true, offset = state.rawOffset)
    }

    private fun load(tab: BrowseTab, force: Boolean, offset: Int = 0, ) {
        _uiState.value = _uiState.value.copy(tab = tab, loading = true, error = null)
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { fetch(tab, force, offset) }
            if (_uiState.value.tab != tab) return@launch
            result.fold(
                onSuccess = { page ->
                    val items = if (offset == 0) page.items else _uiState.value.items + page.items
                    _uiState.value = _uiState.value.copy(
                        tab = tab,
                        items = items,
                        rails = page.rails.orEmpty(),
                        loading = false,
                        error = null,
                        canLoadMore = page.hasMore,
                        rawOffset = offset + page.items.size,
                    )
                },
                onFailure = { error ->
                    _uiState.value = _uiState.value.copy(
                        loading = false,
                        error = error.message ?: "Could not load",
                    )
                },
            )
        }
    }

    private data class Page(
        val items: List<SearchResult> = emptyList(),
        val rails: List<DiscoverRail> = emptyList(),
        val hasMore: Boolean = false,
    )

    private suspend fun fetch(tab: BrowseTab, force: Boolean, offset: Int): Result<Page> = runCatching {
        val service = repository.service()
        val filter = _uiState.value.filter
        val today = LocalDate.now()
        val historyRange = _uiState.value.historyDateFilter.range(today)
        val upcomingMonths = _uiState.value.upcomingMonthFilter.months(today)
        val cacheKey = buildString {
            append(browseCacheKey(mediaType, animeLibraryMode, filter, tab))
            // Each movie-history status and watched-date window is a different
            // result set; so is the set of calendar months Upcoming asks for.
            if (tab == BrowseTab.HISTORY) {
                append("|history=")
                if (mediaType == "movie") {
                    append(_uiState.value.historyStatus ?: "all")
                } else {
                    append(historyRange.start ?: "any")
                    append("..")
                    append(historyRange.end ?: "any")
                }
            }
            if (tab == BrowseTab.UPCOMING) {
                append("|months=")
                append(upcomingMonths.joinToString(","))
            }
        }

        if (!force && offset == 0) {
            appCache.browse(cacheKey)?.let { cached ->
                if (appCache.isFresh(cached.at)) {
                    return@runCatching Page(cached.items.orEmpty(), cached.rails.orEmpty(), false)
                }
            }
        }

        val page = when (tab) {
            BrowseTab.DISCOVER -> {
                val rails = withTimeoutOrNull(20000) {
                    service.discover(mediaType = mediaType).asDiscoverRails()
                }.orEmpty()
                Page(rails = rails)
            }

            BrowseTab.UPCOMING -> {
                // The calendar returns one whole month, including days that have
                // already aired, so keep today onwards. By default next month is
                // pulled in as well - otherwise the tab empties out at the end of
                // every month. The month filter narrows those requests.
                val items = upcomingMonths.flatMap { month ->
                    withTimeoutOrNull(20000) {
                        service.upcomingCalendar(
                            month = month.monthValue,
                            year = month.year,
                            limit = pageSize,
                        ).asUpcomingItems()
                    }.orEmpty()
                }
                // The calendar is not media-type specific, but every episode
                // says which Floppy library it belongs to - that is what tells
                // an anime episode from a TV one.
                Page(
                    items = items
                        .filter { it.mediaType == "episode" || it.mediaType == "tv" }
                        .filter { belongsInLibrary(it.libraryMediaType, mediaType, animeLibraryMode) }
                        .filter { airsOnOrAfter(it.nextEpisode?.airDate, today) }
                        .distinctBy { "${it.source}|${it.mediaId}|${it.nextEpisode?.seasonNumber}|${it.nextEpisode?.episodeNumber}" }
                        .sortedBy { it.nextEpisode?.airDate.orEmpty() },
                )
            }

            BrowseTab.HISTORY -> {
                if (mediaType == "movie") {
                    // Movie history is sparse in the mixed history feed, so use the
                    // tracked-media list instead. The status filter chooses which
                    // states of that library the tab shows. That endpoint has no
                    // watched-date bounds, so a date filter here would only hide
                    // the loaded page; the movie History menu stays status-only.
                    val payload = withTimeoutOrNull(25000) {
                        service.listTrackedMediaRaw(
                            mediaType = mediaType,
                            statuses = movieHistoryStatuses(_uiState.value.historyStatus),
                            sort = "date_added",
                            direction = "desc",
                            limit = historyPageSize,
                            offset = offset,
                        )
                    }
                    val fetched = payload.extractRowsSafely().toSearchResults()
                    val total = payload.asPaginationTotalOrNull() ?: fetched.size
                    Page(items = fetched, hasMore = fetched.isNotEmpty() && offset + fetched.size < total)
                } else {
                    val raw = withTimeoutOrNull(25000) {
                        service.listHistoryRaw(
                            limit = historyPageSize,
                            offset = offset,
                            flat = "1",
                            startDate = historyRange.start?.toString(),
                            endDate = historyRange.end?.toString(),
                        )
                    }
                    val animeIds = animeShowIds()
                    val items = raw.asHistoryItems(historyTypes).filter { item ->
                        // Split episodic history between Shows and Anime tabs.
                        val showId = item.showId
                        if (showId == null || animeIds.isEmpty()) return@filter true
                        if (mediaType == "anime") showId in animeIds else showId !in animeIds
                    }
                    val rawCount = raw.extractRowsSafely().size
                    Page(items = items, hasMore = rawCount >= historyPageSize)
                }
            }

            BrowseTab.IN_PROGRESS, BrowseTab.WATCHED, BrowseTab.PLANNED -> {
                val statuses = when (tab) {
                    BrowseTab.WATCHED -> listOf("3")
                    BrowseTab.PLANNED -> listOf("0")
                    else -> listOf("1")
                }
                val page = trackedMedia(
                    library = library,
                    statuses = statuses,
                    offset = offset,
                    filter = filter,
                    sort = filter.sort ?: defaultSort(tab, mediaType),
                    direction = filter.direction
                        ?: if (filter.sort == null && defaultSort(tab, mediaType) != null) "desc" else null,
                )
                // Completed shows that still have announced episodes belong with
                // what is coming up, not in the watched list.
                val items =
                    if (tab == BrowseTab.WATCHED) page.rows.filter { it.hasNothingLeft() } else page.rows
                Page(
                    items = items,
                    hasMore = page.rows.isNotEmpty() && offset + page.rows.size < page.total,
                )
            }
        }

        if (offset == 0 && (page.items.isNotEmpty() || page.rails.isNotEmpty())) {
            // Only a page with something in it is worth keeping. The history
            // takes seconds to aggregate, and caching an empty answer would
            // leave the tab empty until the cache expires.
            appCache.putBrowse(cacheKey, page.items.orEmpty(), page.rails.orEmpty())
        }
        page
    }

}

@HiltViewModel
class ShowsViewModel @Inject constructor(
    settingsStore: SettingsStore,
    repository: DisketarrRepository = DisketarrRepository(settingsStore),
    appCache: AppCacheRepository = AppCacheRepository(),
) : BrowseViewModel(settingsStore, repository, appCache, mediaType = "tv", tabs = SHOW_TABS)

/** Default sort order for tabs that benefit from a sensible first view. */
private fun defaultSort(tab: BrowseTab, mediaType: String): String? =
    if (tab == BrowseTab.WATCHED && mediaType == "movie") "date_added" else null

@HiltViewModel
class MoviesViewModel @Inject constructor(
    settingsStore: SettingsStore,
    repository: DisketarrRepository = DisketarrRepository(settingsStore),
    appCache: AppCacheRepository = AppCacheRepository(),
) : BrowseViewModel(settingsStore, repository, appCache, mediaType = "movie", tabs = MOVIE_TABS)

@HiltViewModel
class AnimeViewModel @Inject constructor(
    settingsStore: SettingsStore,
    repository: DisketarrRepository = DisketarrRepository(settingsStore),
    appCache: AppCacheRepository = AppCacheRepository(),
) : BrowseViewModel(settingsStore, repository, appCache, mediaType = "anime", tabs = SHOW_TABS)

