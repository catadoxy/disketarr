package io.github.catadoxy.disketarr.viewmodel

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.catadoxy.disketarr.data.SettingsStore
import io.github.catadoxy.disketarr.data.model.SearchResult
import io.github.catadoxy.disketarr.data.model.TitleGridColumns
import io.github.catadoxy.disketarr.data.model.TitleLayout
import io.github.catadoxy.disketarr.data.repository.DisketarrRepository
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The media types a genre screen can show. The tracked-media endpoint also
 * carries books, games and other types; those are not part of the movie/TV
 * genre browse.
 */
internal val GENRE_BROWSE_TYPES = setOf("movie", "tv", "anime")

internal fun List<SearchResult>.forGenreBrowse(): List<SearchResult> =
    filter { it.mediaType.lowercase() in GENRE_BROWSE_TYPES }

data class GenreUiState(
    val genre: String = "",
    val items: List<SearchResult> = emptyList(),
    val loading: Boolean = false,
    val loadingMore: Boolean = false,
    val error: String? = null,
    val canLoadMore: Boolean = false,
)

/** A cross-library browse of tracked titles carrying one genre. */
@HiltViewModel
class GenreViewModel @Inject constructor(
    private val repository: DisketarrRepository,
    private val settingsStore: SettingsStore,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val genre: String = savedStateHandle.get<String>("genre").orEmpty()
    private val pageSize = 100
    private var rawOffset = 0
    private var total = 0

    private val _layout = MutableStateFlow(settingsStore.genreTitleLayout)
    val layout: StateFlow<TitleLayout> = _layout.asStateFlow()

    private val _columns = MutableStateFlow(settingsStore.genreTitleColumns)
    val columns: StateFlow<TitleGridColumns> = _columns.asStateFlow()

    fun setLayout(layout: TitleLayout) {
        _layout.value = layout
        settingsStore.genreTitleLayout = layout
    }

    fun setColumns(columns: TitleGridColumns) {
        _columns.value = columns
        settingsStore.genreTitleColumns = columns
    }

    private val _uiState = MutableStateFlow(
        GenreUiState(genre = genre),
    )
    val uiState: StateFlow<GenreUiState> = _uiState.asStateFlow()

    init {
        if (genre.isBlank()) {
            _uiState.value = GenreUiState(
                genre = genre,
                error = "Genre not found.",
            )
        } else {
            load()
        }
    }

    fun load() {
        if (_uiState.value.loading) return
        rawOffset = 0
        total = 0
        _uiState.update { it.copy(loading = true, loadingMore = false, error = null) }
        fetch(reset = true, offset = 0)
    }

    fun loadMore() {
        val state = _uiState.value
        if (state.loading || state.loadingMore || !state.canLoadMore) return
        _uiState.update { it.copy(loadingMore = true, error = null) }
        fetch(reset = false, offset = rawOffset)
    }

    private fun fetch(reset: Boolean, offset: Int) {
        viewModelScope.launch {
            try {
                val page = withContext(Dispatchers.IO) {
                    val service = repository.service()
                    val payload = service.listTrackedMediaRaw(
                        mediaType = null,
                        genre = genre,
                        sort = "title",
                        direction = "asc",
                        limit = pageSize,
                        offset = offset,
                    )
                    val rawRows = payload.extractRowsSafely().toSearchResults()
                    GenrePage(
                        items = rawRows.forGenreBrowse(),
                        rawCount = rawRows.size,
                        total = payload.asPaginationTotalOrNull() ?: (offset + rawRows.size),
                    )
                }
                rawOffset = offset + page.rawCount
                total = page.total
                _uiState.update { state ->
                    state.copy(
                        items = if (reset) page.items else state.items + page.items,
                        loading = false,
                        loadingMore = false,
                        error = null,
                        canLoadMore = page.rawCount > 0 && rawOffset < total,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { state ->
                    state.copy(
                        loading = false,
                        loadingMore = false,
                        error = listErrorMessage(e, write = false),
                    )
                }
            }
        }
    }

    private data class GenrePage(
        val items: List<SearchResult>,
        val rawCount: Int,
        val total: Int,
    )
}
