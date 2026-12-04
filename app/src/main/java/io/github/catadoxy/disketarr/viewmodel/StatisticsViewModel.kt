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
    /** Media-type tabs hidden by the display-only filter. */
    val hiddenTypes: Set<String> = emptySet(),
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
}

@HiltViewModel
class StatisticsViewModel @Inject constructor(
    private val settingsStore: SettingsStore,
    private val repository: DisketarrRepository = DisketarrRepository(settingsStore),
    private val appCache: AppCacheRepository = AppCacheRepository(),
) : ViewModel() {

    private val _uiState = MutableStateFlow(StatisticsUiState())
    val uiState: StateFlow<StatisticsUiState> = _uiState.asStateFlow()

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

    /** Toggles one tab in the display-only media-type filter. */
    fun toggleType(type: String) {
        val state = _uiState.value
        if (state.overview.types.none { it.type == type }) return
        if (type in state.hiddenTypes) {
            _uiState.value = state.copy(hiddenTypes = state.hiddenTypes - type)
            return
        }
        // Keep at least one tab visible.
        val remaining = state.visibleTypes.count { it.type != type }
        if (remaining == 0) return
        _uiState.value = state.copy(hiddenTypes = state.hiddenTypes + type)
    }

    fun showAllTypes() {
        _uiState.value = _uiState.value.copy(hiddenTypes = emptySet())
    }

    fun load(force: Boolean = false) {
        val requestedRange = _uiState.value.range
        val rangeKey = requestedRange.cacheKey

        if (!force) {
            appCache.statistics(rangeKey)?.let { cached ->
                _uiState.value = _uiState.value.copy(
                    overview = cached.value,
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
            val result = withContext(Dispatchers.IO) { fetch(requestedRange) }
            // A slower request for a previous range must not overwrite a newer
            // selection.
            if (_uiState.value.range.cacheKey != rangeKey) return@launch
            result.fold(
                onSuccess = { overview ->
                    appCache.putStatistics(overview, rangeKey)
                    _uiState.value = _uiState.value.copy(
                        overview = overview,
                        loading = false,
                        error = null,
                    )
                },
                onFailure = { error ->
                    val message = if (error is HttpException && error.code() == 403) {
                        "Missing statistics:read permission for this API token."
                    } else {
                        error.message ?: "Could not load statistics"
                    }
                    // Keep whatever we already had on screen.
                    _uiState.value = _uiState.value.copy(
                        loading = false,
                        error = message,
                    )
                },
            )
        }
    }

    private suspend fun fetch(range: StatisticsRange): Result<StatisticsOverview> = runCatching {
        val service: DisketarrApiService = repository.service()
        val payload = withTimeoutOrNull(30000) {
            service.getStatisticsOverview(
                rangeName = range.rangeName,
                startDate = range.startDate,
                endDate = range.endDate,
            )
        } ?: error("Statistics request timed out")
        payload.asStatisticsOverview()
    }
}
