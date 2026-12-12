package io.github.catadoxy.disketarr.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.catadoxy.disketarr.data.SettingsStore
import io.github.catadoxy.disketarr.data.model.CreateListRequest
import io.github.catadoxy.disketarr.data.model.Consumption
import io.github.catadoxy.disketarr.data.model.CustomList
import io.github.catadoxy.disketarr.data.model.EpisodeWatchRequest
import io.github.catadoxy.disketarr.data.model.LibraryType
import io.github.catadoxy.disketarr.data.model.MediaDetail
import io.github.catadoxy.disketarr.data.model.MediaStatus
import io.github.catadoxy.disketarr.data.model.MediaUpdateRequest
import io.github.catadoxy.disketarr.data.model.RewatchActionRequest
import io.github.catadoxy.disketarr.data.model.RewatchState
import io.github.catadoxy.disketarr.data.model.SeasonEpisode
import io.github.catadoxy.disketarr.data.model.SeasonSummary
import io.github.catadoxy.disketarr.data.model.TrackMediaRequest
import io.github.catadoxy.disketarr.data.model.TrackedMediaResponse
import io.github.catadoxy.disketarr.data.model.isSafeToUntrack
import io.github.catadoxy.disketarr.data.model.sortedForAppearsOn
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.catadoxy.disketarr.data.AppCacheRepository
import io.github.catadoxy.disketarr.data.network.DisketarrApiService
import io.github.catadoxy.disketarr.data.repository.DisketarrRepository
import java.io.IOException
import javax.inject.Inject
import kotlin.math.round
import org.json.JSONArray
import org.json.JSONObject
import retrofit2.HttpException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

sealed interface DetailsUiState {
    data object Loading : DetailsUiState
    data class Success(
        val detail: MediaDetail,
        val seasons: List<SeasonSummary> = emptyList(),
        val selectedSeason: Int? = null,
        val episodes: List<SeasonEpisode> = emptyList(),
        val loadingEpisodes: Boolean = false,
        /** Current rewatch run for the whole show; null until fetched (or on servers without the API). */
        val showRewatch: RewatchState? = null,
        /** Current rewatch run for [selectedSeason]; null until fetched. */
        val seasonRewatch: RewatchState? = null,
        val rewatchBusy: Boolean = false,
    ) : DetailsUiState

    data class Error(val message: String) : DetailsUiState
}

/**
 * A mark-watched write paused for the rating prompt (issue #34).
 *
 * Only produced when the "Rating after watched" preference is on, and only
 * for the *marking* direction — unmarking never pauses. Confirming applies
 * the entered rating/notes; skipping marks watched plain, exactly as if the
 * preference were off.
 */
sealed interface RatingPrompt {
    /** Marking a whole title (movie/show) watched from the title actions. */
    data class Title(val detail: MediaDetail) : RatingPrompt

    /** Checking one episode (Episodes tab or the next-episode offer). */
    data class EpisodeMark(
        val mediaType: String,
        val source: String,
        val mediaId: String,
        val episode: SeasonEpisode,
        val season: Int,
    ) : RatingPrompt
}

/**
 * The list picker on the details screen.
 *
 * `memberIds` is kept locally because the media detail's `lists` field is the
 * membership payload; adding or removing a list should not require reloading
 * the whole detail just to tick a checkbox.
 */
data class ListPickerState(
    val loading: Boolean = false,
    val lists: List<CustomList> = emptyList(),
    val memberIds: Set<Int> = emptySet(),
    val updating: Set<Int> = emptySet(),
    val creating: Boolean = false,
    val error: String? = null,
    val actionMessage: String? = null,
    val actionIsError: Boolean = false,
    val loaded: Boolean = false,
)

/** The fields the history-entry editor can change. */
data class HistoryEntryUpdate(
    val status: Int?,
    val score: Double?,
    val progress: Double?,
    val startDate: String?,
    val endDate: String?,
    val notes: String,
)

/** The read-only "Appears on" lists for a title. */
data class AppearsOnState(
    val loading: Boolean = false,
    val lists: List<CustomList> = emptyList(),
    val error: String? = null,
)

/** The next episode to watch: the first unwatched one in the loaded season. */
val DetailsUiState.Success?.nextEpisode: SeasonEpisode?
    get() {
        val state = this ?: return null
        // While a pass is open on the loaded season, "next" is the first
        // episode not yet done *in the pass* - every episode is already
        // watched once, so the plain check would find nothing to offer.
        return if (state.seasonRewatch?.actionable == true) {
            state.episodes.firstOrNull { !it.rewatched }
        } else {
            state.episodes.firstOrNull { !it.watched }
        }
    }

/**
 * Whether tapping [episode] should unmark it. Normally that is the
 * watched-once state; during an open rewatch pass it is the in-pass state
 * instead, so tapping an episode that was only watched in an earlier pass
 * logs the rewatch play rather than deleting the original one.
 */
internal fun episodeToggleWatched(episode: SeasonEpisode, seasonRewatch: RewatchState?): Boolean =
    if (seasonRewatch?.actionable == true) episode.rewatched else episode.watched

/** One-off adapter for reading a fresh rewatch state out of a 409 error body. */
private val rewatchStateAdapter by lazy {
    Moshi.Builder().add(KotlinJsonAdapterFactory()).build().adapter(RewatchState::class.java)
}

/** User-facing wording for a 400 from a rewatch action, keyed by Floppy's error codes. */
internal fun rewatchBadRequestMessage(errorBody: String?, httpCode: Int): String {
    // Error bodies here are one flat JSON object; pulling the code out with a
    // pattern keeps this helper free of org.json, which unit tests stub out.
    val code = rewatchErrorCodePattern.find(errorBody.orEmpty())?.groupValues?.get(1).orEmpty()
    return when (code) {
        "rewatch_already_complete" -> "Every episode is already watched from that date."
        "invalid_rewatch_start" -> "Enter a rewatch start date in the past."
        "rewatch_run_key_required" -> "This rewatch run has changed. Refresh the page and try again."
        else -> "Rewatch action failed: HTTP $httpCode"
    }
}

private val rewatchErrorCodePattern = Regex(""""code"\s*:\s*"([^"]+)"""")

/** Only these carry seasons/episodes worth listing. */
internal fun isShowMediaType(mediaType: String): Boolean =
    mediaType.lowercase() in setOf("tv", "anime")

/** Cached history entries (show id -> set of "season|episode") for determining
 *  watched state of shows whose episodes aren't tracked individually. */
private val historyWatchedCache = mutableMapOf<String, MutableSet<String>>()
private var historyFetched = false
private val historyMutex = kotlinx.coroutines.sync.Mutex()

private suspend fun fetchHistoryWatched(service: DisketarrApiService) {
    historyMutex.withLock {
        if (historyFetched) return
        historyFetched = true
        var offset = 0
        while (true) {
            val raw = runCatching {
                service.listHistoryRaw(limit = 200, offset = offset, flat = "1")
            }.getOrNull() ?: break
            val rows = raw.extractRowsSafely()
            if (rows.isEmpty()) break
            for (rowAny in rows) {
                val row = rowAny.toStringKeyMapOrNull() ?: continue
                val item = row["item"].toStringKeyMapOrNull() ?: continue
                val mediaId = item["media_id"]?.toString() ?: continue
                val season = (row["season_number"] ?: item["season_number"])?.toString()?.toIntOrNull()
                val episode = (row["episode_number"] ?: item["episode_number"])?.toString()?.toIntOrNull()
                if (season != null && episode != null) {
                    historyWatchedCache.getOrPut(mediaId) { mutableSetOf() }.add("$season|$episode")
                }
            }
            val rawCount = rows.size
            if (rawCount < 200) break
            offset += rawCount
        }
    }
}

private suspend fun watchedEpisodesFromHistory(
    service: DisketarrApiService,
    mediaId: String,
): Set<String> {
    fetchHistoryWatched(service)
    return historyWatchedCache[mediaId] ?: emptySet()
}

/**
 * Key of a locally recorded watched episode.
 *
 * The library is part of it: the same episode can be watched in the TV and in
 * the Anime library, and the two are different entries.
 */
private fun episodeKey(
    mediaType: String,
    source: String,
    mediaId: String,
    season: Int,
    episode: Int,
    library: String = "",
): String =
    "${apiMediaType(mediaType, source)}|$source|$mediaId|$season|$episode|$library"

/**
 * The media type in Floppy's path.
 *
 * The path segment is the *item* type, and the library is a separate
 * parameter. A TMDB anime is a "tv" item, but the search reports it as
 * "anime" - so the source decides: only MyAnimeList has "anime" items. The
 * seasons/episodes/watch routes only accept "tv" (even for anime).
 */
internal fun apiMediaType(mediaType: String, source: String? = null): String =
    when {
        mediaType.lowercase() in setOf("season", "episode") -> "tv"
        mediaType.lowercase() == "anime" && source?.lowercase() != "mal" -> "tv"
        else -> mediaType
    }

/**
 * The library a detail screen should ask for.
 *
 * The movie route already implies the Movies library, but callers often omit
 * the `library` hint. Defaulting a movie to TV made list writes target the
 * TV library and fail.
 */
internal fun preferredLibraryFor(mediaType: String, requested: String): String = when {
    mediaType.equals("movie", ignoreCase = true) -> LibraryType.MOVIE
    else -> requested.lowercase().takeIf { LibraryType.isSupported(it) } ?: LibraryType.TV
}

fun buildTrackRequest(
    mediaType: String,
    source: String,
    mediaId: String,
    title: String? = null,
    image: String? = null,
    score: Double? = null,
    status: Any? = null,
    progress: Double? = null,
    startDate: String? = null,
    endDate: String? = null,
    notes: String? = null,
    seasonNumber: Int? = null,
    /**
     * The Floppy library to file the entry in.
     *
     * This is what decides the library, not [mediaType]: a TMDB anime is a
     * "tv" item, so passing the item's media type would file it in the TV
     * library and it would show up in the Shows tab instead of the Anime one.
     */
    libraryMediaType: String = mediaType,
): TrackMediaRequest = TrackMediaRequest(
    source = source,
    mediaId = mediaId,
    title = title,
    image = image,
    // Floppy's form validates image_url as a URL. Provider images are absolute
    // URLs, but library/proxy images can be relative paths; sending one makes
    // the whole track/rate request fail with a 400.
    imageUrl = image?.takeIf {
        it.startsWith("http://", ignoreCase = true) ||
            it.startsWith("https://", ignoreCase = true)
    },
    seasonNumber = seasonNumber,
    libraryMediaType = libraryMediaType,
    score = score,
    status = status,
    progress = progress,
    startDate = startDate,
    endDate = endDate,
    notes = notes,
)

fun buildMediaUpdateRequest(
    score: Double? = null,
    status: Any? = null,
    progress: Double? = null,
    startDate: String? = null,
    endDate: String? = null,
    notes: String? = null,
): MediaUpdateRequest = MediaUpdateRequest(
    score = score,
    status = status,
    progress = progress,
    startDate = startDate,
    endDate = endDate,
    notes = notes,
)

/**
 * Turn a failed media write into the server's own explanation when it sends
 * one. Floppy returns `detail` plus optional field `errors`; showing just
 * "HTTP 400" hides which field the server rejected.
 */
/** Floppy stores one decimal; slider floats often carry noise. */
internal fun normalizedRatingScore(score: Double): Double = round(score * 10.0) / 10.0

internal fun mediaWriteErrorMessage(action: String, error: Throwable): String {
    val http = error as? HttpException
        ?: return "$action failed: ${error.message ?: "unknown error"}"
    val body = runCatching { http.response()?.errorBody()?.string() }.getOrNull().orEmpty()
    val json = runCatching { JSONObject(body) }.getOrNull()
    val detail = json?.optString("detail").orEmpty().takeIf { it.isNotBlank() }
    val errors = json?.opt("errors").asErrorMessage()
    val message = listOfNotNull(detail, errors).joinToString(" — ")
    return if (message.isNotBlank()) {
        "$action failed: $message"
    } else {
        "$action failed: HTTP ${http.code()}"
    }
}

private fun Any?.asErrorMessage(): String? = when (this) {
    null -> null
    is JSONObject -> keys().asSequence().mapNotNull { key ->
        when (val value = opt(key)) {
            is JSONArray -> (0 until value.length())
                .joinToString("; ") { value.optString(it) }
                .takeIf { it.isNotBlank() }
                ?.let { "$key: $it" }

            null -> null
            else -> "$key: $value"
        }
    }.joinToString("; ").takeIf { it.isNotBlank() }

    is JSONArray -> (0 until length())
        .joinToString("; ") { optString(it) }
        .takeIf { it.isNotBlank() }

    else -> toString().takeIf { it.isNotBlank() }
}

/**
 * A track request for a **new** consumption.
 *
 * Deliberately carries no score. `MediaDetail.score` is Floppy's community
 * score, not the user's rating; copying it into a new consumption rated every
 * title as soon as it was added or marked watched. A rating is only sent when
 * the user actually picks one.
 */
/**
 * A rating for a title that is not tracked yet.
 *
 * An explicit empty status creates Floppy's statusless rating-only entry.
 * Omitting status would make the new entry Planning; using In Progress made
 * rating look like starting the title. Progress stays at zero either way.
 */
internal fun buildRatingRequest(
    detail: MediaDetail,
    score: Double,
    library: String,
): TrackMediaRequest = buildTrackRequest(
    mediaType = detail.mediaType,
    source = detail.source.orEmpty(),
    mediaId = detail.mediaId ?: detail.id?.toString().orEmpty(),
    title = detail.title,
    image = detail.image,
    score = score,
    status = "",
    progress = 0.0,
    libraryMediaType = library,
)

internal fun buildNewConsumptionRequest(
    detail: MediaDetail,
    status: Any,
    progress: Double,
    library: String,
    score: Double? = null,
    notes: String? = null,
): TrackMediaRequest = buildTrackRequest(
    mediaType = detail.mediaType,
    source = detail.source.orEmpty(),
    mediaId = detail.mediaId ?: detail.id?.toString().orEmpty(),
    title = detail.title,
    image = detail.image,
    status = status,
    progress = progress,
    score = score,
    notes = notes,
    libraryMediaType = library,
)

@HiltViewModel
class DetailsViewModel @Inject constructor(
    private val settingsStore: SettingsStore,
    private val repository: DisketarrRepository = DisketarrRepository(settingsStore),
    private val appCache: AppCacheRepository = AppCacheRepository(),
) : ViewModel() {
    /** Local record of watched episodes for shows whose episodes aren't tracked
     *  individually (e.g. anime), so the checkbox survives navigation/reload. */
    private val watchedEpisodeKeys: MutableSet<String> =
        settingsStore.watchedEpisodeKeys().toMutableSet()

    /**
     * The Floppy library this screen is showing.
     *
     * A title can be tracked in more than one library at once - the TV library
     * and the Anime library keep separate status and progress for it - so every
     * read and write has to say which copy it means. Without it Floppy answers
     * with the TV library's copy and a write lands in the wrong place.
     */
    private var library: String = LibraryType.TV

    /**
     * The library the screen was opened for, before Floppy told us where the
     * title actually lives. Season list writes must name the season library
     * the row came from, not the parent show's library.
     */
    private var requestedLibrary: String = LibraryType.TV

    /**
     * The library to name on list writes.
     *
     * Lists hold titles, not a show's individual seasons. When a season row is
     * opened, the details screen still shows the parent show, so writing a list
     * membership has to use the show's own library rather than `season` or
     * `episode`.
     */
    private val listLibrary: String
        get() = when (library) {
            LibraryType.SEASON, LibraryType.EPISODE -> LibraryType.TV
            else -> library
        }

    /**
     * The library selector for a title-level consumption.
     *
     * Floppy's TV library is the default; anime must be named explicitly. A
     * show's consumption is not an episode entry, so sending `episode` here
     * makes the PATCH/DELETE miss (404).
     */
    private val consumptionLibraryParam: String?
        get() = when (library) {
            LibraryType.ANIME, LibraryType.SEASON, LibraryType.EPISODE -> library
            else -> null
        }

    /** The season a list change targets, or null for a show/movie entry. */
    private fun seasonFor(detail: MediaDetail, seasonNumber: Int?): Int? =
        seasonNumber?.takeIf { it > 0 }?.takeIf {
            detail.mediaType.equals("tv", ignoreCase = true) ||
                detail.mediaType.equals("season", ignoreCase = true)
        }

    private val _uiState = MutableStateFlow<DetailsUiState>(DetailsUiState.Loading)
    val uiState: StateFlow<DetailsUiState> = _uiState.asStateFlow()

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    private val _historyBusy = MutableStateFlow(false)
    /** True while a rewatch or a history edit is in flight. */
    val historyBusy: StateFlow<Boolean> = _historyBusy.asStateFlow()

    private val _ratingPrompt = MutableStateFlow<RatingPrompt?>(null)
    /** A paused mark-watched waiting for its rating; null when nothing is paused. */
    val ratingPrompt: StateFlow<RatingPrompt?> = _ratingPrompt.asStateFlow()

    /** Saves the paused mark with the entered rating/notes (either may be absent). */
    fun confirmRatingPrompt(score: Double?, notes: String?) {
        val prompt = _ratingPrompt.value ?: return
        _ratingPrompt.value = null
        val cleanScore = score?.let { normalizedRatingScore(it) }
        val cleanNotes = notes?.takeIf { it.isNotBlank() }
        when (prompt) {
            is RatingPrompt.Title -> performMarkWatched(prompt.detail, cleanScore, cleanNotes)
            is RatingPrompt.EpisodeMark -> {
                val current = _uiState.value as? DetailsUiState.Success
                val seasonRewatch = current
                    ?.takeIf { it.selectedSeason == prompt.season }
                    ?.seasonRewatch
                performEpisodeToggle(
                    mediaType = prompt.mediaType,
                    source = prompt.source,
                    mediaId = prompt.mediaId,
                    episode = prompt.episode,
                    season = prompt.season,
                    wasWatched = false,
                    rewatchMode = seasonRewatch?.actionable == true,
                    score = cleanScore,
                )
            }
        }
    }

    /** Skips the prompt and marks watched plain, as if the preference were off. */
    fun skipRatingPrompt() = confirmRatingPrompt(score = null, notes = null)

    /** Dismisses the prompt without marking anything (back button / scrim tap). */
    fun cancelRatingPrompt() {
        _ratingPrompt.value = null
    }

    private val _listPicker = MutableStateFlow(ListPickerState())
    val listPicker: StateFlow<ListPickerState> = _listPicker.asStateFlow()

    private val _appearsOn = MutableStateFlow(AppearsOnState())
    val appearsOn: StateFlow<AppearsOnState> = _appearsOn.asStateFlow()

    private var listPickerDetailKey: String? = null
    private var listPickerDetail: MediaDetail? = null
    private var listPickerSeason: Int? = null
    private var listPickerLoadJob: Job? = null

    private var appearsOnDetail: MediaDetail? = null
    private var appearsOnSeason: Int? = null
    private var appearsOnKey: String? = null
    private var appearsOnLoadJob: Job? = null

    /** Reload from the server, ignoring the cache. Used by pull-to-refresh. */
    fun reload(source: String, mediaType: String, mediaId: String, library: String = this.library) {
        val requested = requestedLibrary
        appCache.invalidateAfterWrite(appCache.detailKey(mediaType, source, mediaId, library))
        load(source, mediaType, mediaId, library)
        // Keep the library the season row came from; load() replaces it with
        // the resolved show library, which is not where TV seasons live.
        requestedLibrary = requested
    }

    fun load(source: String, mediaType: String, mediaId: String, library: String = LibraryType.TV) {
        this.library = preferredLibraryFor(mediaType, library)
        this.requestedLibrary = this.library
        val cacheKey = appCache.detailKey(mediaType, source, mediaId, this.library)

        // Opening a title you have already viewed costs nothing.
        appCache.details(cacheKey)?.let { cached ->
            if (appCache.isFresh(cached.at)) {
                // Floppy reports the watched state of every episode, so the local
                // record only fills in what it does not track at all - a season
                // that is not in the library yet.
                val episodes = cached.episodes.map { ep ->
                    val season = ep.seasonNumber ?: cached.selectedSeason ?: 1
                    val key = episodeKey(mediaType, source, mediaId, season, ep.episodeNumber, this.library)
                    val tracked = cached.seasons.any { it.seasonNumber == season && !it.libraryMediaType.isNullOrBlank() }
                    val isWatched = ep.watched || (!tracked && watchedEpisodeKeys.contains(key))
                    if (isWatched == ep.watched) ep else ep.copy(watched = isWatched)
                }
                _uiState.value = DetailsUiState.Success(
                    detail = cached.detail,
                    seasons = cached.seasons,
                    selectedSeason = cached.selectedSeason,
                    episodes = episodes,
                )

                // Fetch history in the background to mark already-watched episodes
                // for seasons Floppy does not track in this library. That is
                // rare, and the history is thousands of entries - so it is only
                // fetched when the season on screen needs it.
                val selected = cached.selectedSeason
                val needsHistory = selected != null && cached.seasons.any {
                    it.seasonNumber == selected && it.libraryMediaType.isNullOrBlank()
                }
                if (needsHistory && (mediaType.lowercase() == "anime" || mediaType.lowercase() == "tv")) {
                    viewModelScope.launch {
                        try {
                            val historyWatched = watchedEpisodesFromHistory(repository.service(), mediaId)
                            if (historyWatched.isEmpty()) return@launch
                            val current = _uiState.value as? DetailsUiState.Success ?: return@launch
                            if (current.detail.mediaId != mediaId) return@launch
                            val updated = current.episodes.map { ep ->
                                val season = ep.seasonNumber ?: current.selectedSeason ?: 1
                                val tracked = current.seasons.any { it.seasonNumber == season && !it.libraryMediaType.isNullOrBlank() }
                                val isWatched = ep.watched ||
                                    (!tracked && historyWatched.contains("${ep.seasonNumber ?: season}|${ep.episodeNumber}"))
                                if (isWatched == ep.watched) ep else ep.copy(watched = isWatched)
                            }
                            _uiState.value = current.copy(episodes = updated)
                        } catch (e: Exception) { /* ignore */ }
                    }
                }

                // Rewatch state is never cached: one fresh read per visit tells
                // the screen whether a pass is open (and hides the block
                // entirely on servers without the route).
                refreshRewatchStates(mediaType, source, mediaId)

                return
            }
        }

        _uiState.value = DetailsUiState.Loading
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val service = repository.service()
                    val (detail, resolvedLibrary) = resolveDetail(
                        service = service,
                        mediaType = mediaType,
                        source = source,
                        mediaId = mediaId,
                    )
                    // The title may live in the other library than the one the
                    // screen was opened for, so everything from here on works
                    // with the library Floppy actually has it in.
                    this@DetailsViewModel.library = resolvedLibrary

                    // Production companies with their IDs live in the larger
                    // detail-page contract. Failure is non-fatal: the rest of
                    // the screen still works without the Production section.
                    val linkedStudios = if (
                        mediaType.lowercase() in setOf("movie", "tv", "anime", "season", "episode")
                    ) {
                        runCatching {
                            service.getMediaDetailPage(
                                mediaType = apiMediaType(mediaType, source),
                                source = source,
                                mediaId = mediaId,
                            ).secondary?.studiosLinked.orEmpty()
                        }.getOrDefault(emptyList())
                    } else {
                        emptyList()
                    }
                    val detailed = if (linkedStudios.isEmpty()) {
                        detail
                    } else {
                        detail.copy(studiosLinked = linkedStudios)
                    }

                    // A show's detail payload only carries an aggregate season
                    // count, so the real seasons and episodes come from their own
                    // endpoints. Without them the screen could only guess a
                    // single "Season 1" from max_progress.
                    val (seasons, selected, episodes) =
                        if (isShowMediaType(mediaType)) {
                            loadSeasons(service, mediaType, source, mediaId)
                        } else {
                            Triple(emptyList<SeasonSummary>(), null, emptyList<SeasonEpisode>())
                        }

                    _uiState.value = DetailsUiState.Success(
                        detail = detailed,
                        seasons = seasons,
                        selectedSeason = selected,
                        episodes = episodes,
                    )

                    // Watched state for anime episodes is derived from max_progress
                    // (see loadSeasons) plus locally tracked marks; no background
                    // history fetch needed.

                    appCache.putDetails(
                        cacheKey,
                        AppCacheRepository.Details(
                            detail = detailed,
                            seasons = seasons,
                            selectedSeason = selected,
                            episodes = episodes,
                            at = System.currentTimeMillis(),
                        ),
                    )
                }
                // Fresh rewatch read for the show (and its open season), as on
                // the cached path above; failures leave the block hidden.
                refreshRewatchStates(mediaType, source, mediaId)
            } catch (e: Exception) {
                _uiState.value = DetailsUiState.Error(e.message ?: "Failed to load")
            }
        }
    }

    private suspend fun loadSeasons(
        service: DisketarrApiService,
        mediaType: String,
        source: String,
        mediaId: String,
    ): Triple<List<SeasonSummary>, Int?, List<SeasonEpisode>> {
        val apiType = apiMediaType(mediaType, source)

        val summaries = runCatching {
            service.listSeasonsRaw(
                mediaType = apiMediaType(mediaType, source),
                source = source,
                mediaId = mediaId,
                // The seasons of a show live in their own library, not in the
                // one of the show: a TV show's seasons are in the TV Seasons
                // library, an anime's in the Anime library.
                libraryMediaType = LibraryType.seasonLibrary(library),
            ).asSeasonSummaries()
        }.getOrElse { emptyList() }.let { seasons ->
            if (settingsStore.hideSpecialEpisodes) seasons.filter { it.seasonNumber != 0 } else seasons
        }

        val selected = pickDefaultSeason(summaries)
            ?: return Triple(summaries, null, emptyList())

        val rawEpisodes = runCatching {
            val all = mutableListOf<SeasonEpisode>()
            var offset = 0
            while (true) {
                val page = service.listSeasonEpisodesRaw(
                    mediaType = apiType,
                    source = source,
                    mediaId = mediaId,
                    seasonNumber = selected,
                    libraryMediaType = LibraryType.episodeLibrary(library),
                    limit = 200,
                    offset = offset,
                ).asSeasonEpisodes(fallbackSeason = selected)
                all += page
                if (page.size < 200) break
                offset += page.size
            }
            all
        }.getOrElse { emptyList() }

        // Floppy reports the real state now that the library is known: the
        // season summaries carry what is watched, and the episode rows carry
        // their own status. The local record only fills in what Floppy does
        // not track at all - a season that is not in the library yet.
        val seasonTracked = summaries.any { it.seasonNumber == selected && !it.libraryMediaType.isNullOrBlank() }
        val episodes = rawEpisodes.map { ep ->
            val key = episodeKey(mediaType, source, mediaId, ep.seasonNumber ?: selected, ep.episodeNumber, library)
            val isWatched = ep.watched ||
                (!seasonTracked && watchedEpisodeKeys.contains(key))
            if (isWatched == ep.watched) ep else ep.copy(watched = isWatched)
        }

        return Triple(summaries, selected, episodes)
    }

    /** Tap a season header to expand it; tap again to collapse it. */
    fun toggleSeason(mediaType: String, source: String, mediaId: String, season: Int) {
        val current = _uiState.value as? DetailsUiState.Success ?: return
        if (current.selectedSeason == season) {
            _uiState.value = current.copy(selectedSeason = null, episodes = emptyList(), loadingEpisodes = false)
            return
        }
        selectSeason(mediaType, source, mediaId, season)
    }

    /** Switching seasons re-fetches that season's episodes. */
    fun selectSeason(mediaType: String, source: String, mediaId: String, season: Int) {
        val current = _uiState.value as? DetailsUiState.Success ?: return
        if (current.selectedSeason == season) return

        _uiState.value = current.copy(selectedSeason = season, episodes = emptyList(), loadingEpisodes = true)
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                val apiType = apiMediaType(mediaType, source)
                val episodes = runCatching {
                    val service = repository.service()
                    val all = mutableListOf<SeasonEpisode>()
                    var offset = 0
                    while (true) {
                        val page = service.listSeasonEpisodesRaw(
                            mediaType = apiType,
                            source = source,
                            mediaId = mediaId,
                            seasonNumber = season,
                            libraryMediaType = LibraryType.episodeLibrary(library),
                            limit = 200,
                            offset = offset,
                        ).asSeasonEpisodes(fallbackSeason = season)
                        all += page
                        if (page.size < 200) break
                        offset += page.size
                    }
                    // Floppy reports the watched state of every episode. The
                    // local record only fills in what Floppy does not track at
                    // all - a season that is not in the library yet.
                    val knownSeasons = (uiState.value as? DetailsUiState.Success)?.seasons.orEmpty()
                    val seasonTracked = knownSeasons.any {
                        it.seasonNumber == season && !it.libraryMediaType.isNullOrBlank()
                    }
                    all.map { ep ->
                        val key = episodeKey(mediaType, source, mediaId, ep.seasonNumber ?: season, ep.episodeNumber, library)
                        val isWatched = ep.watched ||
                            (!seasonTracked && watchedEpisodeKeys.contains(key))
                        if (isWatched == ep.watched) ep else ep.copy(watched = isWatched)
                    }
                }.getOrElse { emptyList() }

                val latest = _uiState.value as? DetailsUiState.Success ?: return@withContext
                _uiState.value = latest.copy(episodes = episodes, loadingEpisodes = false)
                appCache.putEpisodes(
                    appCache.detailKey(mediaType, source, mediaId, library),
                    episodes,
                    season,
                )
                // The newly opened season may be mid-rewatch; its state (and
                // per-episode flags) follow the episodes it just loaded.
                refreshRewatchStates(mediaType, source, mediaId, season = season, includeShow = false)
            }
        }
    }

    /**
     * Tracks the season in the library the user is browsing, when it is not
     * tracked there yet.
     *
     * Floppy files an episode watch in the library that already tracks the
     * season. When no library tracks it, Floppy creates the season in the TV
     * Seasons library - and a copy of the show with it, which then shows up in
     * the Shows tab as a duplicate of the anime the user is watching.
     */
    private suspend fun ensureSeasonTracked(
        service: DisketarrApiService,
        source: String,
        mediaId: String,
        season: Int,
    ) {
        // Only the Anime library needs this. For TV, Floppy's TV Seasons
        // library is where a season-level watch belongs anyway.
        if (library != LibraryType.ANIME) return

        val state = _uiState.value as? DetailsUiState.Success ?: return
        val trackedInAnime = state.seasons
            .firstOrNull { it.seasonNumber == season }
            ?.libraryMediaType
            ?.equals(LibraryType.ANIME, ignoreCase = true) == true
        if (trackedInAnime) return

        val status = state.detail.consumptions?.firstOrNull()?.status ?: MediaStatus.IN_PROGRESS
        runCatching {
            service.trackMedia(
                mediaType = "season",
                request = buildTrackRequest(
                    mediaType = "season",
                    source = source,
                    mediaId = mediaId,
                    seasonNumber = season,
                    status = status,
                    progress = 0.0,
                    libraryMediaType = LibraryType.ANIME,
                ),
            )
        }
    }

    /**
     * The libraries a title can be tracked in, in the order they are checked.
     *
     * Floppy files a tracked entry in exactly one library, and the same title
     * can be in the TV library in one account and in the Anime library in
     * another - the Anime library exists for exactly that. The screen is opened
     * with a guess (the tab it was opened from, or the type that was searched
     * for), so the other libraries are checked when the title is not tracked in
     * the guessed one.
     */
    private fun libraryCandidates(mediaType: String, preferred: String): List<String> {
        val others = when (mediaType.lowercase()) {
            // A movie only ever lives in the Movies library.
            "movie" -> emptyList()
            else -> listOf(LibraryType.TV, LibraryType.ANIME)
        }
        return (listOf(preferred) + others).distinct()
    }

    /**
     * Reads the title and the library it is tracked in.
     *
     * The detail payload says whether the title is tracked in the library that
     * was asked for, so the other libraries only cost a request when the guess
     * was wrong.
     */
    private suspend fun resolveDetail(
        service: DisketarrApiService,
        mediaType: String,
        source: String,
        mediaId: String,
    ): Pair<MediaDetail, String> {
        val preferred = preferredLibraryFor(mediaType, library)
        val candidates = libraryCandidates(mediaType, preferred)
        var first: MediaDetail? = null
        for (candidate in candidates) {
            val detail = runCatching {
                service.getMediaDetail(
                    mediaType = mediaType,
                    source = source,
                    mediaId = mediaId,
                    libraryMediaType = LibraryType.apiParam(candidate),
                )
            }.getOrNull() ?: continue
            if (first == null) first = detail
            if (detail.tracked != false) return detail to candidate
        }
        // Not tracked in any of them: show the first answer, so the screen can
        // offer to track the title.
        val detail = first ?: service.getMediaDetail(
            mediaType = mediaType,
            source = source,
            mediaId = mediaId,
            libraryMediaType = LibraryType.apiParam(preferred),
        )
        return detail to preferred
    }

    /** Marks the next unwatched episode watched, straight from the Overview tab. */
    fun markNextEpisodeWatched(mediaType: String, source: String, mediaId: String) {
        val next = (_uiState.value as? DetailsUiState.Success)?.nextEpisode ?: return
        toggleEpisodeWatched(mediaType, source, mediaId, next)
    }

    /** Tapping an episode flips its watched state, then reloads the season. */
    fun toggleEpisodeWatched(
        mediaType: String,
        source: String,
        mediaId: String,
        episode: SeasonEpisode,
    ) {
        val season = episode.seasonNumber ?: (uiState.value as? DetailsUiState.Success)?.selectedSeason
        if (season == null) {
            _actionMessage.value = "Could not tell which season this episode belongs to."
            return
        }

        // During an open rewatch pass the tap means "done again in this pass",
        // not "watched at least once" - see episodeToggleWatched.
        val currentState = uiState.value as? DetailsUiState.Success
        val seasonRewatch = currentState?.takeIf { it.selectedSeason == season }?.seasonRewatch
        val wasWatched = episodeToggleWatched(episode, seasonRewatch)

        // Marking (never unmarking) with the preference on pauses for a rating
        // first; the write happens on confirm/skip. See confirmRatingPrompt.
        if (!wasWatched && settingsStore.ratingAfterWatched) {
            _ratingPrompt.value = RatingPrompt.EpisodeMark(mediaType, source, mediaId, episode, season)
            return
        }

        performEpisodeToggle(
            mediaType = mediaType,
            source = source,
            mediaId = mediaId,
            episode = episode,
            season = season,
            wasWatched = wasWatched,
            rewatchMode = seasonRewatch?.actionable == true,
            score = null,
        )
    }

    private fun performEpisodeToggle(
        mediaType: String,
        source: String,
        mediaId: String,
        episode: SeasonEpisode,
        season: Int,
        wasWatched: Boolean,
        rewatchMode: Boolean,
        score: Double?,
    ) {
        viewModelScope.launch {
            var passFinished = false
            try {
                withContext(Dispatchers.IO) {
                    val service = repository.service()
                    val apiType = apiMediaType(mediaType, source)
                    // Floppy files a watch in the library that already tracks the
                    // season, so an untracked season has to be created in the
                    // library the user is browsing first.
                    ensureSeasonTracked(service, source, mediaId, season)
                    val response = if (wasWatched) {
                        service.unmarkEpisodeWatched(
                            mediaType = apiType,
                            source = source,
                            mediaId = mediaId,
                            seasonNumber = season,
                            episodeNumber = episode.episodeNumber,
                            libraryMediaType = LibraryType.episodeLibrary(library),
                        )
                    } else {
                        service.markEpisodeWatched(
                            mediaType = apiType,
                            source = source,
                            mediaId = mediaId,
                            seasonNumber = season,
                            episodeNumber = episode.episodeNumber,
                            libraryMediaType = LibraryType.episodeLibrary(library),
                            // Always a body object (Retrofit rejects null):
                            // a null score serialises to {} = no score given.
                            request = EpisodeWatchRequest(score),
                        )
                    }

                    if (!response.isSuccessful) {
                        _actionMessage.value = if (response.code() == 403) {
                            "This token cannot change watched state (needs watchlist:write)."
                        } else {
                            "Episode update failed: HTTP ${response.code()}"
                        }
                        return@withContext
                    }

                    _actionMessage.value = if (wasWatched) {
                        "Unwatched ${episode.code}"
                    } else {
                        "Watched ${episode.code}"
                    }

                    val key = episodeKey(mediaType, source, mediaId, season, episode.episodeNumber, library)
                    if (wasWatched) watchedEpisodeKeys.remove(key) else watchedEpisodeKeys.add(key)
                    settingsStore.setWatchedEpisodeKeys(watchedEpisodeKeys)

                    val newWatched = !wasWatched
                    val episodes = runCatching {
                        val all = mutableListOf<SeasonEpisode>()
                        var offset = 0
                        while (true) {
                            val page = service.listSeasonEpisodesRaw(
                                mediaType = apiType,
                                source = source,
                                mediaId = mediaId,
                                seasonNumber = season,
                                libraryMediaType = LibraryType.episodeLibrary(library),
                                limit = 200,
                                offset = offset,
                            ).asSeasonEpisodes(fallbackSeason = season)
                            all += page
                            if (page.size < 200) break
                            offset += page.size
                        }
                        all
                    }.getOrElse { emptyList() }
                    val latest = _uiState.value as? DetailsUiState.Success ?: return@withContext
                    // Floppy reports the state it just accepted. Keep the state
                    // of the episode that was tapped, in case the reload lags
                    // behind the write.
                    val merged = episodes.map { ep ->
                        val tapped = ep.seasonNumber == season && ep.episodeNumber == episode.episodeNumber
                        ep.copy(
                            watched = ep.watched || (tapped && newWatched),
                            rewatched = if (tapped && rewatchMode) newWatched else ep.rewatched,
                        )
                    }
                    _uiState.value = latest.copy(episodes = merged, selectedSeason = season)
                    // A write changes the item and the lists that contain it.
                    appCache.invalidateAfterWrite(appCache.detailKey(mediaType, source, mediaId, library))
                    appCache.putEpisodes(appCache.detailKey(mediaType, source, mediaId, library), episodes, season)
                    if (rewatchMode) {
                        // The play moved the pass counts; re-read the season
                        // (and show) run so the headers stay truthful. If the
                        // pass just closed, the detail reload below restores
                        // the Completed statuses the pass had replaced.
                        val freshSeason = refreshSeasonRewatchState(
                            service = service,
                            apiType = apiType,
                            source = source,
                            mediaId = mediaId,
                            season = season,
                            extraRewatched = if (newWatched) setOf(season to episode.episodeNumber) else emptySet(),
                        )
                        fetchShowRewatchState(service, apiType, source, mediaId)
                        if (freshSeason?.actionable != true) passFinished = true
                    }
                }
                if (passFinished) reload(source, mediaType, mediaId)
            } catch (e: Exception) {
                _actionMessage.value = "Episode update failed: ${e.message ?: "unknown error"}"
            }
        }
    }

    // ---- rewatch passes (Floppy v26.12.10+) -------------------------------

    /**
     * Fetches the show run (and the open season's run) into [DetailsUiState].
     * Servers without the route answer 404 and older detail state simply never
     * gains a run, which the UI reads as "no rewatch block". Every failure is
     * silent for the same reason: the page must work exactly as before on
     * servers that cannot do rewatches.
     */
    private fun refreshRewatchStates(
        mediaType: String,
        source: String,
        mediaId: String,
        season: Int? = null,
        includeShow: Boolean = true,
    ) {
        val state = _uiState.value as? DetailsUiState.Success ?: return
        if (!isShowMediaType(mediaType)) return
        val targetSeason = season ?: state.selectedSeason
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val service = repository.service()
                    val apiType = apiMediaType(mediaType, source)
                    if (includeShow && !state.detail.consumptions.isNullOrEmpty()) {
                        fetchShowRewatchState(service, apiType, source, mediaId)
                    }
                    if (targetSeason != null && targetSeason > 0) {
                        refreshSeasonRewatchState(service, apiType, source, mediaId, targetSeason)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) { /* stays hidden; see above */ }
        }
    }

    private suspend fun fetchShowRewatchState(
        service: DisketarrApiService,
        apiType: String,
        source: String,
        mediaId: String,
    ): RewatchState? {
        val response = runCatching {
            service.getShowRewatch(apiType, source, mediaId, LibraryType.apiParam(library))
        }.getOrNull() ?: return null
        if (!response.isSuccessful) return null
        val body = response.body() ?: return null
        val latest = _uiState.value as? DetailsUiState.Success ?: return body
        if (latest.detail.mediaId == mediaId) {
            _uiState.value = latest.copy(showRewatch = body)
        }
        return body
    }

    /**
     * Re-reads one season's run and, while a pass is actionable, folds the
     * progress-card's per-episode `rewatched` flags into the loaded episodes.
     * [extraRewatched] carries the just-tapped episode so a lagging progress
     * card cannot undo the mark the user just made.
     */
    private suspend fun refreshSeasonRewatchState(
        service: DisketarrApiService,
        apiType: String,
        source: String,
        mediaId: String,
        season: Int,
        extraRewatched: Set<Pair<Int, Int>> = emptySet(),
    ): RewatchState? {
        val tracked = (_uiState.value as? DetailsUiState.Success)?.seasons
            ?.any { it.seasonNumber == season && !it.libraryMediaType.isNullOrBlank() } == true
        if (!tracked) return null
        val response = runCatching {
            service.getSeasonRewatch(apiType, source, mediaId, season, LibraryType.seasonLibrary(library))
        }.getOrNull() ?: return null
        if (!response.isSuccessful) return null
        val body = response.body() ?: return null
        val latest = _uiState.value as? DetailsUiState.Success ?: return body
        if (latest.detail.mediaId != mediaId) return body

        var updated = latest.copy(seasonRewatch = body)
        if (latest.selectedSeason == season) {
            updated = if (body.actionable) {
                val card = runCatching {
                    service.getSeasonProgressCard(apiType, source, mediaId, season)
                }.getOrNull()
                if (card != null) {
                    val rewatched = card.asRewatchedEpisodes() + extraRewatched
                    updated.copy(
                        episodes = updated.episodes.map { ep ->
                            ep.copy(rewatched = (season to ep.episodeNumber) in rewatched)
                        }
                    )
                } else {
                    updated
                }
            } else {
                // No open pass: rows fall back to plain watched-once rendering.
                updated.copy(episodes = updated.episodes.map { it.copy(rewatched = false) })
            }
        }
        _uiState.value = updated
        return body
    }

    /** Opens a rewatch pass. [sinceDate] backfills plays logged from that day. */
    fun startRewatch(
        mediaType: String,
        source: String,
        mediaId: String,
        seasonNumber: Int? = null,
        sinceDate: String? = null,
    ) {
        rewatchAction(
            mediaType, source, mediaId, seasonNumber,
            RewatchActionRequest(
                action = "start",
                rewatchStartedAt = sinceDate?.takeIf { it.isNotBlank() },
            ),
        )
    }

    /** Ends an explicitly started pass. Plays stay; the entry returns to Completed. */
    fun stopRewatch(mediaType: String, source: String, mediaId: String, seasonNumber: Int? = null) {
        rewatchAction(mediaType, source, mediaId, seasonNumber, RewatchActionRequest(action = "stop"))
    }

    /** Suppresses the displayed run (explicit or inferred) without deleting plays. */
    fun cancelRewatch(mediaType: String, source: String, mediaId: String, seasonNumber: Int? = null) {
        val current = _uiState.value as? DetailsUiState.Success ?: return
        val runKey = (if (seasonNumber != null) current.seasonRewatch else current.showRewatch)?.runKey
        if (runKey.isNullOrBlank()) {
            // The run moved under us; re-reading beats guessing at a stale key.
            refreshRewatchStates(mediaType, source, mediaId, season = seasonNumber)
            return
        }
        rewatchAction(
            mediaType, source, mediaId, seasonNumber,
            RewatchActionRequest(action = "cancel", runKey = runKey),
        )
    }

    private fun rewatchAction(
        mediaType: String,
        source: String,
        mediaId: String,
        seasonNumber: Int?,
        request: RewatchActionRequest,
    ) {
        val current = _uiState.value as? DetailsUiState.Success ?: return
        if (current.rewatchBusy) return
        _uiState.value = current.copy(rewatchBusy = true)
        viewModelScope.launch {
            var reloadNeeded = false
            try {
                withContext(Dispatchers.IO) {
                    val service = repository.service()
                    val apiType = apiMediaType(mediaType, source)
                    val libraryParam = if (seasonNumber != null) {
                        LibraryType.seasonLibrary(library)
                    } else {
                        LibraryType.apiParam(library)
                    }
                    val response = if (seasonNumber != null) {
                        service.postSeasonRewatch(apiType, source, mediaId, seasonNumber, libraryParam, request)
                    } else {
                        service.postShowRewatch(apiType, source, mediaId, libraryParam, request)
                    }
                    val body = response.body()
                    if (response.isSuccessful && body != null) {
                        adoptRewatchState(body, seasonNumber)
                        reloadNeeded = true
                        if (body.skippedSeasonNumbers.isNotEmpty()) {
                            val word = if (body.skippedSeasonNumbers.size == 1) "Season" else "Seasons"
                            val numbers = body.skippedSeasonNumbers.sorted().joinToString(", ")
                            _actionMessage.value =
                                "$word $numbers already fully watched from that date. Left as is."
                        }
                    } else {
                        val http = response.code()
                        val errorText = runCatching { response.errorBody()?.string() }.getOrNull()
                        when (http) {
                            409 -> {
                                // Stale run key: the body carries the fresh state.
                                val fresh = errorText?.let {
                                    runCatching { rewatchStateAdapter.fromJson(it) }.getOrNull()
                                }
                                if (fresh != null) adoptRewatchState(fresh, seasonNumber)
                                _actionMessage.value =
                                    "Rewatch progress changed — showing the current run."
                            }
                            403 -> _actionMessage.value =
                                "This token cannot change rewatch state (needs watchlist:write)."
                            400 -> _actionMessage.value = rewatchBadRequestMessage(errorText, http)
                            404 -> _actionMessage.value =
                                "Rewatch is only available for tracked shows and seasons."
                            else -> _actionMessage.value = "Rewatch action failed: HTTP $http"
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _actionMessage.value = "Rewatch action failed: ${e.message ?: "unknown error"}"
            }
            (_uiState.value as? DetailsUiState.Success)?.let {
                _uiState.value = it.copy(rewatchBusy = false)
            }
            // Statuses flip with the pass (Completed <-> In Progress), along
            // with every badge and the next-episode offer, so the page reloads.
            if (reloadNeeded) reload(source, mediaType, mediaId)
        }
    }

    private fun adoptRewatchState(state: RewatchState, seasonNumber: Int?) {
        val latest = _uiState.value as? DetailsUiState.Success ?: return
        _uiState.value = if (seasonNumber != null) {
            latest.copy(seasonRewatch = state)
        } else {
            latest.copy(showRewatch = state)
        }
    }

    /** Append a new completed consumption instead of changing the existing one. */
    fun logAnotherWatch(detail: MediaDetail) {
        if (_historyBusy.value) return
        if (isShowMediaType(detail.mediaType)) {
            _actionMessage.value = "Floppy keeps one show-level history entry. " +
                "Log repeat TV watches per season or episode in Floppy."
            return
        }
        val source = detail.source?.takeIf { it.isNotBlank() } ?: run {
            _actionMessage.value = "Could not identify this media."
            return
        }
        val mediaId = detail.mediaId ?: detail.id?.toString() ?: run {
            _actionMessage.value = "Could not identify this media."
            return
        }
        _historyBusy.value = true
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val progress = (detail.maxProgress?.toDouble() ?: 100.0).coerceIn(0.0, 100.0)
                    val response = repository.service().trackMedia(
                        mediaType = detail.mediaType,
                        request = buildNewConsumptionRequest(
                            detail = detail,
                            status = MediaStatus.COMPLETED,
                            progress = progress,
                            library = library,
                        ),
                    )
                    _actionMessage.value = "Logged another watch" +
                        (response.consumptionId?.let { " (#$it)" } ?: "")
                    appCache.invalidateAfterWrite(
                        appCache.detailKey(detail.mediaType, source, mediaId, library),
                    )
                }
                try {
                    refreshHistoryDetail(detail)
                } catch (_: Exception) {
                    // The write succeeded; a stale list will refresh on reload.
                }
            } catch (e: Exception) {
                _actionMessage.value = "Log watch failed: ${e.message ?: "unknown error"}"
            } finally {
                _historyBusy.value = false
            }
        }
    }

    /** Update one exact history entry (status, score, progress, dates, notes). */
    fun updateHistoryEntry(
        detail: MediaDetail,
        entry: Consumption,
        update: HistoryEntryUpdate,
    ) {
        if (_historyBusy.value) return
        val source = detail.source?.takeIf { it.isNotBlank() } ?: run {
            _actionMessage.value = "Could not identify this media."
            return
        }
        val mediaId = detail.mediaId ?: detail.id?.toString() ?: run {
            _actionMessage.value = "Could not identify this media."
            return
        }
        _historyBusy.value = true
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    repository.service().updateMediaConsumption(
                        mediaType = detail.mediaType,
                        source = source,
                        mediaId = mediaId,
                        consumptionId = entry.consumptionId.toString(),
                        // The consumption belongs to the show/movie, not to an
                        // episode. TV is Floppy's default; anime is the only
                        // library that has to be named.
                        libraryMediaType = consumptionLibraryParam,
                        request = buildMediaUpdateRequest(
                            score = update.score,
                            status = update.status,
                            progress = update.progress,
                            startDate = update.startDate,
                            endDate = update.endDate,
                            notes = update.notes,
                        ),
                    )
                    _actionMessage.value = "Watch entry updated."
                    appCache.invalidateAfterWrite(
                        appCache.detailKey(detail.mediaType, source, mediaId, library),
                    )
                }
                try {
                    refreshHistoryDetail(detail)
                } catch (_: Exception) {
                    // The update succeeded; a stale list will refresh on reload.
                }
            } catch (e: Exception) {
                _actionMessage.value = "Update watch entry failed: ${e.message ?: "unknown error"}"
            } finally {
                _historyBusy.value = false
            }
        }
    }

    /**
     * Refresh the detail without switching the whole screen back to Loading,
     * so the History tab stays selected while a rewatch/edit is applied.
     */
    private suspend fun refreshHistoryDetail(detail: MediaDetail) {
        val source = detail.source?.takeIf { it.isNotBlank() } ?: return
        val mediaId = detail.mediaId ?: detail.id?.toString() ?: return
        val refreshed = withContext(Dispatchers.IO) {
            repository.service().getMediaDetail(
                mediaType = apiMediaType(detail.mediaType, source),
                source = source,
                mediaId = mediaId,
                libraryMediaType = LibraryType.apiParam(library),
            )
        }
        val current = _uiState.value as? DetailsUiState.Success ?: return
        _uiState.value = current.copy(detail = refreshed)
    }

    /**
     * Delete one exact consumption/history entry. Deleting the last entry also
     * removes the title from the tracked library, which is why the UI asks for
     * confirmation first.
     */
    fun deleteHistoryEntry(detail: MediaDetail, entry: Consumption) {
        if (_historyBusy.value) return
        val source = detail.source?.takeIf { it.isNotBlank() } ?: run {
            _actionMessage.value = "Could not identify this media."
            return
        }
        val mediaId = detail.mediaId?.takeIf { it.isNotBlank() }
            ?: detail.id?.toString()
            ?: run {
                _actionMessage.value = "Could not identify this media."
                return
            }
        val consumptionId = entry.consumptionId.takeIf { it > 0 } ?: run {
            _actionMessage.value = "Could not identify this watch entry."
            return
        }
        _historyBusy.value = true
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val response = repository.service().deleteMediaConsumption(
                        mediaType = detail.mediaType,
                        source = source,
                        mediaId = mediaId,
                        consumptionId = consumptionId.toString(),
                        libraryMediaType = consumptionLibraryParam,
                    )
                    if (!response.isSuccessful && response.code() != 204) {
                        throw IOException("HTTP ${response.code()}")
                    }
                    _actionMessage.value = null
                    appCache.invalidateAfterWrite(
                        appCache.detailKey(detail.mediaType, source, mediaId, library),
                    )
                }
                try {
                    refreshHistoryDetail(detail)
                } catch (_: Exception) {
                    // The delete succeeded; a stale list will refresh on reload.
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _actionMessage.value = "Delete watch failed: ${e.message ?: "unknown error"}"
            } finally {
                _historyBusy.value = false
            }
        }
    }

    fun markWatched(detail: MediaDetail) {
        // With the preference on, the write pauses for the rating prompt; the
        // Track dialog has already closed by the time this runs.
        if (settingsStore.ratingAfterWatched) {
            _ratingPrompt.value = RatingPrompt.Title(detail)
            return
        }
        performMarkWatched(detail, score = null, notes = null)
    }

    private fun performMarkWatched(detail: MediaDetail, score: Double?, notes: String?) {
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                val service = repository.service()
                val source = detail.source ?: run {
                    _actionMessage.value = "Could not identify this media."
                    return@withContext
                }
                val mediaId = detail.mediaId ?: detail.id?.toString() ?: run {
                    _actionMessage.value = "Could not identify this media."
                    return@withContext
                }
                val mediaType = detail.mediaType
                val progress = (detail.maxProgress?.toDouble() ?: 100.0).coerceIn(0.0, 100.0)
                val existing = detail.consumptions?.firstOrNull()

                val response = if (existing != null) {
                    service.updateMediaConsumption(
                        mediaType = mediaType,
                        source = source,
                        mediaId = mediaId,
                        consumptionId = existing.consumptionId.toString(),
                        libraryMediaType = consumptionLibraryParam,
                        request = buildMediaUpdateRequest(
                            // Prompt values win; absent ones keep what is stored.
                            score = score ?: existing.score,
                            status = MediaStatus.COMPLETED,
                            progress = progress,
                            notes = notes ?: existing.notes,
                        ),
                    )
                } else {
                    service.trackMedia(
                        mediaType = mediaType,
                        request = buildNewConsumptionRequest(
                            detail = detail,
                            status = MediaStatus.COMPLETED,
                            progress = progress,
                            library = library,
                            score = score,
                            notes = notes,
                        ),
                    )
                }
                applyTrackedResponse(detail, response)
                _actionMessage.value = null
                // A write changes the item and every list that contains it.
                appCache.invalidateAfterWrite(appCache.detailKey(mediaType, source, mediaId, library))
                }
            } catch (e: Exception) {
                _actionMessage.value = "Mark watched failed: ${e.message ?: "unknown error"}"
            }
        }
    }

    fun rate(detail: MediaDetail, score: Double) {
        // The slider is backed by a Float, so 8.5 can arrive as
        // 8.500000953674316. Floppy stores one decimal; round before writing
        // and showing it.
        val cleanScore = normalizedRatingScore(score)
        // The rating value in the card is the confirmation. A separate
        // "Rated 5/10" banner just repeats it.
        _actionMessage.value = null
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                val service = repository.service()
                val source = detail.source ?: run {
                    _actionMessage.value = "Could not identify this media."
                    return@withContext
                }
                val mediaId = detail.mediaId ?: detail.id?.toString() ?: run {
                    _actionMessage.value = "Could not identify this media."
                    return@withContext
                }
                val mediaType = detail.mediaType
                val existing = detail.consumptions?.firstOrNull()

                val response = if (existing != null) {
                    service.updateMediaConsumption(
                        mediaType = mediaType,
                        source = source,
                        mediaId = mediaId,
                        consumptionId = existing.consumptionId.toString(),
                        libraryMediaType = consumptionLibraryParam,
                        // A rating edit is a partial update: leave status and
                        // progress alone. Echoing them back made an invalid or
                        // stale value reject the whole score with a 400.
                        request = buildMediaUpdateRequest(score = cleanScore),
                    )
                } else {
                    service.trackMedia(
                        mediaType = mediaType,
                        request = buildRatingRequest(detail, cleanScore, library),
                    )
                }
                applyTrackedResponse(detail, response, cleanScore)
                appCache.invalidateAfterWrite(appCache.detailKey(mediaType, source, mediaId, library))
                }
            } catch (e: Exception) {
                _actionMessage.value = mediaWriteErrorMessage("Rate", e)
            }
        }
    }

    /**
     * Fold a successful track/history write into the screen's detail state.
     *
     * Without this the rating or watched state changed on the server but the
     * page still showed "Track" and no History tab until a manual refresh.
     */
    private fun applyTrackedResponse(
        detail: MediaDetail,
        response: TrackedMediaResponse,
        fallbackScore: Double? = null,
    ) {
        val state = _uiState.value as? DetailsUiState.Success ?: return
        if (state.detail.mediaId != detail.mediaId || state.detail.source != detail.source) return
        val existing = state.detail.consumptions.orEmpty()
        val consumptionId = response.consumptionId ?: existing.firstOrNull()?.consumptionId ?: 0
        val updated = if (existing.isEmpty()) {
            listOf(
                Consumption(
                    consumptionId = consumptionId,
                    score = response.score ?: fallbackScore,
                    scoredAt = response.scoredAt,
                    progress = response.progress,
                    progressedAt = response.progressedAt,
                    status = response.status,
                    startDate = response.startDate,
                    endDate = response.endDate,
                    notes = response.notes,
                ),
            )
        } else {
            existing.map { entry ->
                if (entry.consumptionId == consumptionId ||
                    (consumptionId == 0 && entry === existing.first())
                ) {
                    entry.copy(
                        score = response.score ?: fallbackScore ?: entry.score,
                        scoredAt = response.scoredAt ?: entry.scoredAt,
                        progress = response.progress ?: entry.progress,
                        progressedAt = response.progressedAt ?: entry.progressedAt,
                        status = response.status ?: entry.status,
                        startDate = response.startDate ?: entry.startDate,
                        endDate = response.endDate ?: entry.endDate,
                        notes = response.notes ?: entry.notes,
                    )
                } else {
                    entry
                }
            }
        }
        _uiState.value = state.copy(
            detail = state.detail.copy(
                consumptions = updated,
                tracked = true,
            ),
        )
    }

    fun addToTracker(detail: MediaDetail) {
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val service = repository.service()
                    val source = detail.source ?: run {
                        _actionMessage.value = "Could not identify this media."
                        return@withContext
                    }
                    val mediaId = detail.mediaId ?: detail.id?.toString() ?: run {
                        _actionMessage.value = "Could not identify this media."
                        return@withContext
                    }
                    val mediaType = detail.mediaType
                    val existing = detail.consumptions?.firstOrNull()
                    if (existing != null) {
                        _actionMessage.value = "Already tracked"
                        return@withContext
                    }
                    val response = service.trackMedia(
                        mediaType = mediaType,
                        request = buildNewConsumptionRequest(
                            detail = detail,
                            status = MediaStatus.PLANNING,
                            progress = 0.0,
                            library = library,
                        ),
                    )
                    applyTrackedResponse(detail, response)
                    _actionMessage.value = null
                    appCache.invalidateAfterWrite(appCache.detailKey(mediaType, source, mediaId, library))
                }
            } catch (e: Exception) {
                _actionMessage.value = "Add to tracker failed: ${e.message ?: "unknown error"}"
            }
        }
    }

    fun unmarkWatched(detail: MediaDetail) {
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val service = repository.service()
                    val source = detail.source ?: run {
                        _actionMessage.value = "Could not identify this media."
                        return@withContext
                    }
                    val mediaId = detail.mediaId ?: detail.id?.toString() ?: run {
                        _actionMessage.value = "Could not identify this media."
                        return@withContext
                    }
                    val mediaType = detail.mediaType
                    val existing = detail.consumptions?.firstOrNull() ?: run {
                        _actionMessage.value = "Not tracked yet"
                        return@withContext
                    }
                    val response = service.updateMediaConsumption(
                        mediaType = mediaType,
                        source = source,
                        mediaId = mediaId,
                        consumptionId = existing.consumptionId.toString(),
                        libraryMediaType = consumptionLibraryParam,
                        request = buildMediaUpdateRequest(
                            score = existing.score,
                            status = MediaStatus.PLANNING,
                            progress = 0.0,
                        ),
                    )
                    applyTrackedResponse(detail, response)
                    _actionMessage.value = null
                    appCache.invalidateAfterWrite(appCache.detailKey(mediaType, source, mediaId, library))
                }
            } catch (e: Exception) {
                _actionMessage.value = "Unmark failed: ${e.message ?: "unknown error"}"
            }
        }
    }

    fun untrack(detail: MediaDetail) {
        if (!detail.isSafeToUntrack()) {
            _actionMessage.value = "Untrack is only available for planned titles. " +
                "Delete individual plays from the History tab instead."
            return
        }
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val service = repository.service()
                    val source = detail.source ?: run {
                        _actionMessage.value = "Could not identify this media."
                        return@withContext
                    }
                    val mediaId = detail.mediaId ?: detail.id?.toString() ?: run {
                        _actionMessage.value = "Could not identify this media."
                        return@withContext
                    }
                    val mediaType = detail.mediaType
                    val response = service.untrackMedia(
                        mediaType = mediaType,
                        source = source,
                        mediaId = mediaId,
                        libraryMediaType = consumptionLibraryParam,
                    )
                    if (!response.isSuccessful && response.code() != 204) {
                        _actionMessage.value = "Untrack failed: HTTP ${response.code()}"
                        return@withContext
                    }
                    _actionMessage.value = null
                    appCache.invalidateAfterWrite(appCache.detailKey(mediaType, source, mediaId, library))
                    // Refresh so tracked/consumption state reflects the change.
                    load(source, mediaType, mediaId, library)
                }
            } catch (e: Exception) {
                _actionMessage.value = "Untrack failed: ${e.message ?: "unknown error"}"
            }
        }
    }

    fun seriesReminderKey(detail: MediaDetail): String? {
        val source = detail.source ?: return null
        val mediaId = detail.mediaId ?: detail.id?.toString() ?: return null
        return "$source|${detail.mediaType}|$mediaId"
    }

    fun isSeriesReminderEnabled(detail: MediaDetail): Boolean {
        val key = seriesReminderKey(detail) ?: return false
        return settingsStore.isSeriesReminderEnabled(key)
    }

    fun toggleSeriesReminder(detail: MediaDetail) {
        val key = seriesReminderKey(detail) ?: return
        val enabled = !settingsStore.isSeriesReminderEnabled(key)
        settingsStore.toggleSeriesReminder(key, enabled)
        // The button label is the confirmation; a scrolled-away banner is
        // redundant.
        _actionMessage.value = null
    }

    /**
     * Load the read-only "Appears on" rows for this title.
     *
     * Floppy's media detail and its item-lists endpoint return only list ids,
     * so the names/counts have to be joined from the list index. Season rows use
     * the season's own memberships rather than the parent show's.
     */
    fun loadAppearsOn(detail: MediaDetail, seasonNumber: Int? = null, force: Boolean = false) {
        val season = seasonFor(detail, seasonNumber)
        val key = "${detail.source}|${detail.mediaType}|${detail.mediaId}|${season ?: -1}|$library"
        appearsOnDetail = detail
        appearsOnSeason = season
        if (!force && key == appearsOnKey) return

        val changed = key != appearsOnKey
        appearsOnKey = key
        appearsOnLoadJob?.cancel()
        if (changed) {
            _appearsOn.value = AppearsOnState(loading = true)
        } else {
            _appearsOn.update { it.copy(loading = it.lists.isEmpty(), error = null) }
        }
        appearsOnLoadJob = viewModelScope.launch {
            try {
                val lists = withContext(Dispatchers.IO) {
                    val service = repository.service()
                    val source = detail.source
                    val mediaId = detail.mediaId ?: detail.id?.toString()
                    if (source.isNullOrBlank() || mediaId.isNullOrBlank()) {
                        return@withContext emptyList<CustomList>()
                    }
                    val memberIds = if (season != null) {
                        service.getSeasonDetail(
                            mediaType = "tv",
                            source = source,
                            mediaId = mediaId,
                            seasonNumber = season,
                            libraryMediaType = requestedLibrary,
                        ).lists.orEmpty().map { it.listId }
                    } else {
                        // Read the title again: the detail held by the screen
                        // predates any add/remove done in the Manage lists sheet.
                        service.getMediaDetail(
                            mediaType = apiMediaType(detail.mediaType, source),
                            source = source,
                            mediaId = mediaId,
                            libraryMediaType = LibraryType.apiParam(library),
                        ).lists.orEmpty().map { it.listId }
                    }
                    fetchListsByIds(service, memberIds).sortedForAppearsOn()
                }
                _appearsOn.update {
                    it.copy(loading = false, lists = lists, error = null)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _appearsOn.update {
                    it.copy(
                        loading = false,
                        error = listErrorMessage(e, write = false),
                    )
                }
            }
        }
    }

    /** Re-read memberships after a Manage lists sheet closes or a list screen returns. */
    fun refreshAppearsOn() {
        val detail = appearsOnDetail ?: return
        if (_appearsOn.value.loading) return
        loadAppearsOn(detail, appearsOnSeason, force = true)
    }

    private suspend fun fetchListsByIds(
        service: DisketarrApiService,
        ids: List<Int>,
    ): List<CustomList> {
        if (ids.isEmpty()) return emptyList()
        val wanted = ids.toSet()
        val found = linkedMapOf<Int, CustomList>()
        var offset = 0
        var total = 1
        while (found.size < wanted.size && offset < total) {
            val page = service.getLists(limit = 100, offset = offset)
            total = page.pagination.total
            page.results.forEach { list ->
                if (list.id in wanted) found[list.id] = list
            }
            if (page.results.isEmpty()) break
            offset += page.results.size
        }
        return ids.distinct().mapNotNull { found[it] }
    }

    fun openLists(detail: MediaDetail, seasonNumber: Int? = null) {
        val season = seasonFor(detail, seasonNumber)
        val key = "${detail.source}|${detail.mediaType}|${detail.mediaId}|$library|${season ?: -1}"
        if (listPickerDetailKey != key) {
            listPickerDetailKey = key
            listPickerLoadJob?.cancel()
            listPickerDetail = detail
            listPickerSeason = season
            _listPicker.value = ListPickerState(
                // A season's memberships are not part of the show's detail
                // payload, so they are fetched with the list page below.
                memberIds = if (season == null) {
                    detail.lists.orEmpty().map { it.listId }.toSet()
                } else {
                    emptySet()
                },
            )
        } else {
            _listPicker.update { it.copy(actionMessage = null, actionIsError = false) }
        }
        if (!_listPicker.value.loading) {
            loadLists()
        }
    }

    fun loadLists() {
        if (_listPicker.value.loading) return
        listPickerLoadJob?.cancel()
        _listPicker.update { it.copy(loading = true, error = null) }
        listPickerLoadJob = viewModelScope.launch {
            try {
                val (page, memberIds) = withContext(Dispatchers.IO) {
                    val service = repository.service()
                    val detail = listPickerDetail
                    val season = listPickerSeason
                    coroutineScope {
                        val listsRequest = async { service.getLists(limit = 100) }
                        val memberIdsRequest = if (detail != null) {
                            async {
                                val source = detail.source.orEmpty()
                                val mediaId = detail.mediaId ?: detail.id?.toString().orEmpty()
                                if (source.isBlank() || mediaId.isBlank()) {
                                    return@async emptySet<Int>()
                                }
                                val membership = if (season != null) {
                                    service.getSeasonDetail(
                                        mediaType = "tv",
                                        source = source,
                                        mediaId = mediaId,
                                        seasonNumber = season,
                                        libraryMediaType = requestedLibrary,
                                    )
                                } else {
                                    // The screen's detail can predate a change
                                    // made from this sheet, so re-read it.
                                    service.getMediaDetail(
                                        mediaType = apiMediaType(detail.mediaType, source),
                                        source = source,
                                        mediaId = mediaId,
                                        libraryMediaType = LibraryType.apiParam(library),
                                    )
                                }
                                membership.lists.orEmpty().map { it.listId }.toSet()
                            }
                        } else {
                            null
                        }
                        listsRequest.await() to memberIdsRequest?.await()
                    }
                }
                _listPicker.update {
                    it.copy(
                        loading = false,
                        loaded = true,
                        lists = page.results,
                        memberIds = memberIds ?: it.memberIds,
                        error = null,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _listPicker.update {
                    it.copy(
                        loading = false,
                        error = listErrorMessage(
                            e,
                            write = false,
                            membership = listPickerSeason != null,
                        ),
                    )
                }
            }
        }
    }

    fun toggleListMembership(
        detail: MediaDetail,
        list: CustomList,
        member: Boolean,
        seasonNumber: Int? = null,
    ) {
        if (list.isSmart) return
        val source = detail.source ?: run {
            _listPicker.update {
                it.copy(actionMessage = "Could not identify this media.", actionIsError = true)
            }
            return
        }
        val mediaId = detail.mediaId ?: detail.id?.toString() ?: run {
            _listPicker.update {
                it.copy(actionMessage = "Could not identify this media.", actionIsError = true)
            }
            return
        }
        val previous = _listPicker.value
        if (list.id in previous.updating) return

        val memberIds = if (member) {
            previous.memberIds + list.id
        } else {
            previous.memberIds - list.id
        }
        _listPicker.value = previous.copy(
            memberIds = memberIds,
            updating = previous.updating + list.id,
            lists = previous.lists.map { existing ->
                if (existing.id != list.id) {
                    existing
                } else {
                    existing.copy(
                        itemsCount = (existing.itemsCount + if (member) 1 else -1).coerceAtLeast(0),
                        // The watched percentage is server-computed and is now
                        // stale until the next list refresh.
                        completionPercent = null,
                    )
                }
            },
            actionMessage = null,
            actionIsError = false,
        )
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val service = repository.service()
                    val season = seasonFor(detail, seasonNumber)
                    if (season != null) {
                        if (member) {
                            service.addSeasonToList(
                                mediaType = "tv",
                                source = source,
                                mediaId = mediaId,
                                seasonNumber = season,
                                listId = list.id.toString(),
                                libraryMediaType = requestedLibrary,
                            )
                        } else {
                            service.removeSeasonFromList(
                                mediaType = "tv",
                                source = source,
                                mediaId = mediaId,
                                seasonNumber = season,
                                listId = list.id.toString(),
                                libraryMediaType = requestedLibrary,
                            )
                        }
                    } else if (member) {
                        service.addMediaToList(
                            mediaType = detail.mediaType,
                            source = source,
                            mediaId = mediaId,
                            listId = list.id.toString(),
                            libraryMediaType = listLibrary,
                        )
                    } else {
                        service.removeMediaFromList(
                            mediaType = detail.mediaType,
                            source = source,
                            mediaId = mediaId,
                            listId = list.id.toString(),
                            libraryMediaType = listLibrary,
                        )
                    }
                }
                _listPicker.update {
                    it.copy(
                        updating = it.updating - list.id,
                        actionMessage = if (member) {
                            "Added to ${list.name}."
                        } else {
                            "Removed from ${list.name}."
                        },
                        actionIsError = false,
                    )
                }
            } catch (e: Exception) {
                // Revert only this list: another toggle on a different list may
                // have completed while this request was in flight.
                _listPicker.update { current ->
                    current.copy(
                        memberIds = if (member) {
                            current.memberIds - list.id
                        } else {
                            current.memberIds + list.id
                        },
                        updating = current.updating - list.id,
                        lists = current.lists.map { existing ->
                            if (existing.id != list.id) {
                                existing
                            } else {
                                existing.copy(
                                    itemsCount = (
                                        existing.itemsCount + if (member) -1 else 1
                                        ).coerceAtLeast(0),
                                    completionPercent = null,
                                )
                            }
                        },
                        actionMessage = listErrorMessage(e, write = true, membership = true),
                        actionIsError = true,
                    )
                }
            }
        }
    }

    fun createListAndAdd(
        detail: MediaDetail,
        name: String,
        description: String,
        visibility: String,
        allowRecommendations: Boolean,
        tags: List<String> = emptyList(),
        seasonNumber: Int? = null,
    ) {
        if (_listPicker.value.creating) return
        val source = detail.source ?: run {
            _listPicker.update {
                it.copy(actionMessage = "Could not identify this media.", actionIsError = true)
            }
            return
        }
        val mediaId = detail.mediaId ?: detail.id?.toString() ?: run {
            _listPicker.update {
                it.copy(actionMessage = "Could not identify this media.", actionIsError = true)
            }
            return
        }
        _listPicker.update {
            it.copy(creating = true, actionMessage = null, actionIsError = false)
        }
        viewModelScope.launch {
            var created: CustomList? = null
            try {
                val list = withContext(Dispatchers.IO) {
                    repository.service().createList(
                        CreateListRequest(
                            name = name.trim(),
                            description = description.trim(),
                            visibility = visibility,
                            allowRecommendations = allowRecommendations && visibility == "public",
                            tags = tags,
                        ),
                    )
                }
                created = list
                val season = seasonFor(detail, seasonNumber)
                withContext(Dispatchers.IO) {
                    val service = repository.service()
                    if (season != null) {
                        service.addSeasonToList(
                            mediaType = "tv",
                            source = source,
                            mediaId = mediaId,
                            seasonNumber = season,
                            listId = list.id.toString(),
                            libraryMediaType = requestedLibrary,
                        )
                    } else {
                        service.addMediaToList(
                            mediaType = detail.mediaType,
                            source = source,
                            mediaId = mediaId,
                            listId = list.id.toString(),
                            libraryMediaType = listLibrary,
                        )
                    }
                }
                _listPicker.update {
                    val withItem = list.copy(itemsCount = list.itemsCount + 1, completionPercent = null)
                    it.copy(
                        creating = false,
                        lists = listOf(withItem) + it.lists.filterNot { existing -> existing.id == list.id },
                        memberIds = it.memberIds + list.id,
                        actionMessage = "Created ${list.name} and added this title.",
                        actionIsError = false,
                    )
                }
            } catch (e: Exception) {
                val list = created
                _listPicker.update {
                    if (list == null) {
                        it.copy(
                            creating = false,
                            actionMessage = listErrorMessage(e, write = true),
                            actionIsError = true,
                        )
                    } else {
                        // The list exists even though the title could not be
                        // added. Show it so a retry does not create a duplicate.
                        it.copy(
                            creating = false,
                            lists = listOf(list) + it.lists.filterNot { existing -> existing.id == list.id },
                            memberIds = it.memberIds - list.id,
                            actionMessage = "Created ${list.name}, but adding this title failed: " +
                                listErrorMessage(e, write = true, membership = true),
                            actionIsError = true,
                        )
                    }
                }
            }
        }
    }

    fun clearListPickerMessage() {
        _listPicker.update { it.copy(actionMessage = null, actionIsError = false) }
    }
}


