package io.github.catadoxy.disketarr.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.catadoxy.disketarr.data.SettingsStore
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.catadoxy.disketarr.data.AppCacheRepository
import io.github.catadoxy.disketarr.data.model.StatisticsOverview
import io.github.catadoxy.disketarr.data.model.StatisticsRange
import javax.inject.Inject
import io.github.catadoxy.disketarr.data.network.DisketarrApiService
import io.github.catadoxy.disketarr.data.repository.DisketarrRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import retrofit2.HttpException
import kotlinx.coroutines.withTimeoutOrNull

data class StatisticsUiState(
    val overview: StatisticsOverview = StatisticsOverview(),
    /** Date range requested from Floppy. Default keeps the server preference. */
    val range: StatisticsRange = StatisticsRange.Default,
    /** Media-type tabs hidden by the display filter. */
    val hiddenTypes: Set<String> = emptySet(),
    /**
     * Every type the last unscoped payload offered. Kept separately because a
     * server-scoped payload only carries the selected type, while the filter
     * menu must still list them all.
     */
    val availableTypes: List<StatisticsOverview.TypeStats> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
) {
    /**
     * The tabs to render. Fall back to every type when stale hidden entries
     * would otherwise leave the screen without a tab.
     */
    val visibleTypes: List<StatisticsOverview.TypeStats>
        get() = overview.types
            .filter { it.type !in hiddenTypes }
            .ifEmpty { overview.types }

    /**
     * The single media type to ask Floppy for server-side (v26.12.10+), when
     * exactly one tab is visible. Null — every type, or several — means an
     * unscoped request and the display filter does the rest. Derived from
     * [availableTypes] so it keeps working while the loaded payload is the
     * scoped single-type one.
     */
    val serverMediaType: String?
        get() {
            val pool = availableTypes.ifEmpty { overview.types }
            return pool.filter { it.type !in hiddenTypes }.singleOrNull()?.type
        }
}

@HiltViewModel
class StatisticsViewModel @Inject constructor(
    private val settingsStore: SettingsStore,
    private val repository: DisketarrRepository = DisketarrRepository(settingsStore),
    private val appCache: AppCacheRepository = AppCacheRepository(),
) : ViewModel() {

    private val _uiState = MutableStateFlow(StatisticsUiState())
    val uiState: StateFlow<StatisticsUiState> = _uiState.asStateFlow()

    /**
     * Set when the server answers a scoped request with a 5xx (observed on a
     * v26.12.10 instance whose scoped statistics path errors). For the rest of
     * the session every request goes unscoped and the display filter narrows
     * it, exactly as before server-side scoping existed.
     */
    private var scopedMediaTypeUnsupported = false

    private fun effectiveMediaType(state: StatisticsUiState): String? =
        if (scopedMediaTypeUnsupported) null else state.serverMediaType

    init {
        load()
    }

    fun forceRefresh() = load(force = true)

    fun selectRange(range: StatisticsRange) {
        if (range == _uiState.value.range) return
        // Do not leave the previous range's numbers under the new label while
        // its cached payload or fresh response is being loaded.
        _uiState.value = _uiState.value.copy(
            overview = StatisticsOverview(),
            range = range,
            loading = true,
            error = null,
        )
        load()
    }

    /** Toggles one tab in the media-type filter. */
    fun toggleType(type: String) {
        val state = _uiState.value
        val knownTypes = state.availableTypes.ifEmpty { state.overview.types }
        if (knownTypes.none { it.type == type }) return
        val visibleKnown = knownTypes.filter { it.type !in state.hiddenTypes }
        val newHidden = if (type in state.hiddenTypes) {
            state.hiddenTypes - type
        } else {
            // Keep at least one tab visible.
            if (visibleKnown.count { it.type != type } == 0) return
            state.hiddenTypes + type
        }
        applyHiddenTypes(state, newHidden)
    }

    fun showAllTypes() {
        val state = _uiState.value
        if (state.hiddenTypes.isEmpty()) return
        applyHiddenTypes(state, emptySet())
    }

    private fun applyHiddenTypes(state: StatisticsUiState, newHidden: Set<String>) {
        val updated = state.copy(hiddenTypes = newHidden)
        _uiState.value = updated
        // Crossing into or out of the single-visible-type case changes what
        // must be fetched; inside a case the display filter alone is enough.
        if (updated.serverMediaType != state.serverMediaType) {
            if (updated.serverMediaType != null) {
                // Do not leave all-types numbers under a single-type label
                // while the scoped payload loads (as in selectRange).
                _uiState.value = updated.copy(
                    overview = StatisticsOverview(),
                    loading = true,
                    error = null,
                )
            }
            load()
        }
    }

    private fun statisticsCacheKey(range: StatisticsRange, mediaType: String?): String =
        range.cacheKey + mediaType?.let { "|mt=$it" }.orEmpty()

    fun load(force: Boolean = false) {
        val requestedRange = _uiState.value.range
        val requestedMediaType = effectiveMediaType(_uiState.value)
        val cacheKey = statisticsCacheKey(requestedRange, requestedMediaType)

        if (!force) {
            appCache.statistics(cacheKey)?.let { cached ->
                _uiState.value = _uiState.value.copy(
                    overview = cached.value,
                    availableTypes = if (requestedMediaType == null && cached.value.types.isNotEmpty()) {
                        cached.value.types
                    } else {
                        _uiState.value.availableTypes
                    },
                    loading = false,
                    error = null,
                )
                // An empty parse is never worth keeping: it usually means the
                // cached JSON predates the current model.
                if (appCache.isFresh(cached.at) && !cached.value.isEmpty) return
            }
        }

        _uiState.value = _uiState.value.copy(loading = true, error = null)
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { fetch(requestedRange, requestedMediaType) }
            // A slower request for a previous range/type must not overwrite a
            // newer selection.
            val currentKey = statisticsCacheKey(_uiState.value.range, effectiveMediaType(_uiState.value))
            if (currentKey != cacheKey) return@launch
            result.fold(
                onSuccess = { overview ->
                    appCache.putStatistics(overview, cacheKey)
                    _uiState.value = _uiState.value.copy(
                        overview = overview,
                        availableTypes = if (requestedMediaType == null && overview.types.isNotEmpty()) {
                            overview.types
                        } else {
                            _uiState.value.availableTypes
                        },
                        loading = false,
                        error = null,
                    )
                },
                onFailure = { error ->
                    val httpCode = (error as? HttpException)?.code()
                    if (requestedMediaType != null && httpCode != null && httpCode >= 500) {
                        scopedMediaTypeUnsupported = true
                        loadUnscopedFallback(requestedRange)
                    } else {
                        val message = if (httpCode == 403) {
                            "Missing statistics:read permission for this API token."
                        } else {
                            error.message ?: "Could not load statistics"
                        }
                        // Keep whatever we already had on screen.
                        _uiState.value = _uiState.value.copy(
                            loading = false,
                            error = message,
                        )
                    }
                },
            )
        }
    }

    /**
     * Re-fetches without a media type after a scoped request failed server-side.
     * The display filter narrows the result, so the screen still shows the
     * selected type — just without server-side scoping (notably Top Talent).
     */
    private fun loadUnscopedFallback(range: StatisticsRange) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { fetch(range, null) }
            if (_uiState.value.range != range) return@launch
            result.fold(
                onSuccess = { overview ->
                    appCache.putStatistics(overview, statisticsCacheKey(range, null))
                    _uiState.value = _uiState.value.copy(
                        overview = overview,
                        availableTypes = if (overview.types.isNotEmpty()) {
                            overview.types
                        } else {
                            _uiState.value.availableTypes
                        },
                        loading = false,
                        error = null,
                    )
                },
                onFailure = { error ->
                    _uiState.value = _uiState.value.copy(
                        loading = false,
                        error = error.message ?: "Could not load statistics",
                    )
                },
            )
        }
    }

    private suspend fun fetch(range: StatisticsRange, mediaType: String?): Result<StatisticsOverview> = runCatching {
        val service: DisketarrApiService = repository.service()
        val payload = withTimeoutOrNull(30000) {
            service.getStatisticsOverview(
                rangeName = range.rangeName,
                startDate = range.startDate,
                endDate = range.endDate,
                mediaType = mediaType,
            )
        } ?: error("Statistics request timed out")
        payload.asStatisticsOverview()
    }
}
