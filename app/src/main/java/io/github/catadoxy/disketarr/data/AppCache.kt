package io.github.catadoxy.disketarr.data

import android.content.Context
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import io.github.catadoxy.disketarr.data.model.DiscoverRail
import io.github.catadoxy.disketarr.data.model.MediaDetail
import io.github.catadoxy.disketarr.data.model.SearchResult
import io.github.catadoxy.disketarr.data.model.SeasonEpisode
import io.github.catadoxy.disketarr.data.model.SeasonSummary
import io.github.catadoxy.disketarr.data.model.StatisticsOverview
import io.github.catadoxy.disketarr.data.model.StatisticsRange

/**
 * In-memory cache so moving around the app does not re-hit the API.
 *
 * Why a count probe rather than Disketarr's change feed: `GET /api/v1/sync/changes/`
 * is a client-to-client sync log. It only records changes for clients that have
 * registered a connection, and making a watched-state change through the API
 * leaves it empty (`newest_sequence: null`), so it cannot answer "did something
 * change in the Disketarr web UI".
 *
 * Instead, staleness is answered by the cheapest request available - a one-row
 * media list, whose `pagination.total` moves when items are added or removed.
 * That is ~60x smaller than a full library fetch. It cannot see an edit that
 * keeps the count (a rating change, say); the Refresh action covers that.
 */
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AppCacheRepository @Inject constructor(
    private val diskCache: DiskCache?,
) {

    constructor() : this(null)

    private val moshi = Moshi.Builder()
        .add(io.github.catadoxy.disketarr.data.model.FlexStringAdapterFactory)
        .add(KotlinJsonAdapterFactory())
        .build()
    private val pageAdapter = moshi.adapter(Page::class.java)
    private val detailsAdapter = moshi.adapter(Details::class.java)
    private val browseAdapter = moshi.adapter(Browse::class.java)
    private val statsAdapter = moshi.adapter(Stats::class.java)

    /** A cached page is trusted with no check at all for this long. */
    val FRESH_MS = 5 * 60 * 1000L

    data class Page(
        val items: List<SearchResult>,
        val total: Int,
        val at: Long,
    )

    data class Details(
        val detail: MediaDetail,
        val seasons: List<SeasonSummary>,
        val selectedSeason: Int?,
        val episodes: List<SeasonEpisode>,
        val at: Long,
    )

    private var baseUrl: String? = null
    private var libraryPage: Page? = null
    private val homePages = mutableMapOf<String, Page>()
    private val detailPages = mutableMapOf<String, Details>()
    private val statisticsPages = mutableMapOf<String, Stats>()
    private var statisticsBaseUrl: String? = null

    data class Stats(val value: StatisticsOverview, val at: Long)

    @Synchronized
    fun isFresh(at: Long, now: Long = System.currentTimeMillis()): Boolean = now - at < FRESH_MS

    // ---- library ----------------------------------------------------------

    @Synchronized
    fun library(baseUrlNow: String): Page? {
        val mem = libraryPage?.takeIf { baseUrl == baseUrlNow && it.items.isNotEmpty() }
        if (mem != null) return mem
        val payload = diskCache?.get("library|$baseUrlNow") ?: return null
        val parsed = runCatching { pageAdapter.fromJson(payload) }.getOrNull() ?: return null
        if (parsed.items.isEmpty()) return null
        if (baseUrl != baseUrlNow) {
            homePages.clear()
            detailPages.clear()
            baseUrl = baseUrlNow
        }
        libraryPage = parsed
        return parsed
    }

    @Synchronized
    fun putLibrary(
        baseUrlNow: String,
        items: List<SearchResult>,
        total: Int,
        now: Long = System.currentTimeMillis(),
    ) {
        if (baseUrl != baseUrlNow) {
            // A different server: nothing cached here is usable.
            homePages.clear()
            detailPages.clear()
            baseUrl = baseUrlNow
            diskCache?.clear()
        }
        val page = Page(items, total, now)
        libraryPage = page
        diskCache?.put("library|$baseUrlNow", baseUrlNow, pageAdapter.toJson(page))
    }

    /** Marks the cached library as just-checked, without refetching it. */
    @Synchronized
    fun touchLibrary(now: Long = System.currentTimeMillis()) {
        libraryPage = libraryPage?.copy(at = now)
    }

    // ---- home (per filter) ------------------------------------------------

    @Synchronized
    fun home(key: String): Page? {
        val mem = homePages[key]?.takeIf { it.items.isNotEmpty() }
        if (mem != null) return mem
        val scoped = "home|${baseUrl ?: "default"}|$key"
        val payload = diskCache?.get(scoped) ?: return null
        val parsed = runCatching { pageAdapter.fromJson(payload) }.getOrNull() ?: return null
        if (parsed.items.isEmpty()) return null
        homePages[key] = parsed
        return parsed
    }

    @Synchronized
    fun putHome(key: String, items: List<SearchResult>, total: Int, now: Long = System.currentTimeMillis()) {
        val page = Page(items, total, now)
        homePages[key] = page
        diskCache?.put("home|${baseUrl ?: "default"}|$key", baseUrl, pageAdapter.toJson(page))
    }

    @Synchronized
    fun touchHome(key: String, now: Long = System.currentTimeMillis()) {
        homePages[key]?.let { homePages[key] = it.copy(at = now) }
    }

    // ---- media details ----------------------------------------------------

    /**
     * Cache key for a show's details.
     *
     * The library is part of the key: the same title can be tracked in the TV
     * and in the Anime library with different status and progress, and the
     * cached page must not bleed from one into the other.
     */
    @Synchronized
    fun detailKey(mediaType: String, source: String, mediaId: String, library: String? = null): String =
        if (library.isNullOrBlank()) "$mediaType|$source|$mediaId" else "$mediaType|$source|$mediaId|$library"

    @Synchronized
    fun details(key: String): Details? {
        val mem = detailPages[key]
        if (mem != null) return mem
        val scoped = "details|${baseUrl ?: "default"}|$key"
        val payload = diskCache?.get(scoped) ?: return null
        val parsed = runCatching { detailsAdapter.fromJson(payload) }.getOrNull() ?: return null
        detailPages[key] = parsed
        return parsed
    }

    @Synchronized
    fun putDetails(key: String, details: Details) {
        detailPages[key] = details
        diskCache?.put("details|${baseUrl ?: "default"}|$key", baseUrl, detailsAdapter.toJson(details))
    }

    @Synchronized
    fun putEpisodes(key: String, episodes: List<SeasonEpisode>, selectedSeason: Int?) {
        detailPages[key]?.let {
            detailPages[key] = it.copy(episodes = episodes, selectedSeason = selectedSeason)
        }
    }

    /** After a write, that item's page and the lists that show it are stale. */
    @Synchronized
    fun invalidateAfterWrite(detailKey: String? = null) {
        detailKey?.let { detailPages.remove(it) }
        libraryPage = null
        homePages.clear()
        browsePages.clear()
        statisticsPages.clear()
        diskCache?.clear()
    }

    /**
     * Drops the cached library pages.
     *
     * The lists depend on Floppy's settings - the anime move between the TV and
     * the Anime library when the user changes the anime library mode - so a
     * cached page can be wrong. The details and the statistics stay: they are
     * about a single title, not about the library it sits in.
     */
    @Synchronized
    fun invalidateBrowse() {
        homePages.clear()
        browsePages.clear()
        diskCache?.removeByPrefix("browse|")
        diskCache?.removeByPrefix("home|")
    }

    // ---- statistics -------------------------------------------------------

    /**
     * Statistics for one selected range. The range is part of the key so
     * switching from, say, Today to Last 7 Days never shows the other range's
     * payload, not even for a frame.
     */
    @Synchronized
    fun statistics(rangeKey: String = StatisticsRange.Default.cacheKey): Stats? {
        val scopedBase = baseUrl ?: "default"
        if (statisticsBaseUrl != scopedBase) {
            // A different server: statistics cached here are not usable.
            statisticsPages.clear()
            statisticsBaseUrl = scopedBase
        }
        val mem = statisticsPages[rangeKey]
        if (mem != null) return mem
        val payload = diskCache?.get(statsDiskKey(rangeKey)) ?: return null
        val parsed = runCatching { statsAdapter.fromJson(payload) }.getOrNull() ?: return null
        statisticsPages[rangeKey] = parsed
        return parsed
    }

    @Synchronized
    fun putStatistics(
        value: StatisticsOverview,
        rangeKey: String = StatisticsRange.Default.cacheKey,
        now: Long = System.currentTimeMillis(),
    ) {
        val scopedBase = baseUrl ?: "default"
        if (statisticsBaseUrl != scopedBase) {
            statisticsPages.clear()
            statisticsBaseUrl = scopedBase
        }
        val stats = Stats(value, now)
        statisticsPages[rangeKey] = stats
        diskCache?.put(statsDiskKey(rangeKey), baseUrl, statsAdapter.toJson(stats))
    }

    private fun statsDiskKey(rangeKey: String): String =
        "stats3|${baseUrl ?: "default"}|$rangeKey"

    // ---- browse pages (Shows / Movies tabs) -------------------------------

    data class Browse(
        val items: List<SearchResult>,
        val rails: List<DiscoverRail>,
        val at: Long,
    )

    private val browsePages = mutableMapOf<String, Browse>()

    @Synchronized
    fun browse(key: String): Browse? {
        val mem = browsePages[key]?.takeIf { (it.items?.isNotEmpty() == true) || (it.rails?.isNotEmpty() == true) }
        if (mem != null) return mem
        val scoped = "browse|${baseUrl ?: "default"}|$key"
        val payload = diskCache?.get(scoped) ?: return null
        val parsed = runCatching { browseAdapter.fromJson(payload) }.getOrNull() ?: return null
        if (parsed.items.orEmpty().isEmpty() && parsed.rails.orEmpty().isEmpty()) return null
        browsePages[key] = parsed
        return parsed
    }

    @Synchronized
    fun putBrowse(
        key: String,
        items: List<SearchResult>,
        rails: List<DiscoverRail>,
        now: Long = System.currentTimeMillis(),
    ) {
        val browse = Browse(items, rails, now)
        browsePages[key] = browse
        diskCache?.put("browse|${baseUrl ?: "default"}|$key", baseUrl, browseAdapter.toJson(browse))
    }

    @Synchronized
    fun clear() {
        baseUrl = null
        libraryPage = null
        homePages.clear()
        browsePages.clear()
        detailPages.clear()
        statisticsPages.clear()
        diskCache?.clear()
    }
}
