package io.github.catadoxy.disketarr.viewmodel

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.catadoxy.disketarr.data.model.CustomList
import io.github.catadoxy.disketarr.data.model.SearchResult
import io.github.catadoxy.disketarr.data.model.UpdateListRequest
import io.github.catadoxy.disketarr.data.repository.DisketarrRepository
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import retrofit2.HttpException

data class ListDetailUiState(
    val loading: Boolean = false,
    val refreshing: Boolean = false,
    val list: CustomList? = null,
    val items: List<SearchResult> = emptyList(),
    val total: Int = 0,
    val loadingMore: Boolean = false,
    val error: String? = null,
    val actionMessage: String? = null,
    val updating: Boolean = false,
    val deleting: Boolean = false,
)

@HiltViewModel
class ListDetailViewModel @Inject constructor(
    private val repository: DisketarrRepository,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val listId: String = savedStateHandle.get<String>("listId").orEmpty()

    private val _uiState = MutableStateFlow(ListDetailUiState())
    val uiState: StateFlow<ListDetailUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun load(refresh: Boolean = false) {
        if (listId.isBlank()) {
            _uiState.value = ListDetailUiState(loading = false, error = "List not found.")
            return
        }
        val current = _uiState.value
        if (current.loading || current.refreshing) return
        _uiState.update { it.copy(loading = !refresh, refreshing = refresh, error = null) }
        viewModelScope.launch {
            try {
                val (list, page) = withContext(Dispatchers.IO) {
                    val service = repository.service()
                    coroutineScope {
                        val listRequest = async { service.getList(listId) }
                        val itemsRequest = async {
                            service.getListItems(listId, limit = PAGE_SIZE, offset = 0)
                        }
                        listRequest.await() to itemsRequest.await()
                    }
                }
                val items = page.extractRowsSafely().toSearchResults()
                _uiState.update {
                    it.copy(
                        loading = false,
                        refreshing = false,
                        list = list,
                        items = items,
                        total = page.asPaginationTotalOrNull() ?: items.size,
                        error = null,
                    )
                }
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(
                        loading = false,
                        refreshing = false,
                        error = listErrorMessage(error, write = false),
                    )
                }
            }
        }
    }

    /** Refresh after returning from a media detail, so list changes show. */
    fun refreshOnResume() {
        val state = _uiState.value
        if (state.loading || state.refreshing) return
        if (state.list != null) load(refresh = true)
    }

    fun loadMore() {
        val state = _uiState.value
        if (state.loading || state.refreshing || state.loadingMore) return
        if (state.items.size >= state.total) return
        _uiState.update { it.copy(loadingMore = true) }
        viewModelScope.launch {
            try {
                val page = withContext(Dispatchers.IO) {
                    repository.service().getListItems(
                        listId,
                        limit = PAGE_SIZE,
                        offset = _uiState.value.items.size,
                    )
                }
                val more = page.extractRowsSafely().toSearchResults()
                _uiState.update {
                    val merged = (it.items + more).distinctBy { item ->
                        "${item.source}|${item.mediaType}|${item.mediaId}|${item.libraryMediaType.orEmpty()}|${item.seasonNumber ?: -1}"
                    }
                    it.copy(
                        loadingMore = false,
                        items = merged,
                        total = page.asPaginationTotalOrNull() ?: it.total,
                    )
                }
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(
                        loadingMore = false,
                        actionMessage = listErrorMessage(error, write = false),
                    )
                }
            }
        }
    }

    fun removeItem(item: SearchResult) {
        val state = _uiState.value
        val list = state.list ?: return
        if (list.isSmart) {
            _uiState.update { it.copy(actionMessage = "Smart lists are filled by their rules and cannot be edited.") }
            return
        }
        viewModelScope.launch {
            val previous = _uiState.value
            _uiState.update {
                val remaining = it.items.filterNot { candidate -> candidate.sameListEntry(item) }
                it.copy(
                    items = remaining,
                    total = (it.total - 1).coerceAtLeast(0),
                    list = it.list?.copy(itemsCount = (it.list.itemsCount - 1).coerceAtLeast(0)),
                    actionMessage = null,
                )
            }
            try {
                withContext(Dispatchers.IO) {
                    val service = repository.service()
                    val isSeasonEntry = item.seasonNumber != null &&
                        (
                            item.mediaType.equals("season", ignoreCase = true) ||
                                item.libraryMediaType.equals("season", ignoreCase = true)
                            )
                    if (isSeasonEntry) {
                        service.removeSeasonFromList(
                            mediaType = "tv",
                            source = item.source,
                            mediaId = item.mediaId,
                            seasonNumber = item.seasonNumber,
                            listId = listId,
                            libraryMediaType = item.libraryMediaType,
                        )
                    } else {
                        service.removeMediaFromList(
                            mediaType = item.mediaType,
                            source = item.source,
                            mediaId = item.mediaId,
                            listId = listId,
                            libraryMediaType = item.libraryMediaType,
                        )
                    }
                }
                _uiState.update { it.copy(actionMessage = "Removed from ${list.name}.") }
                // The list's count, breakdown and completion are server-computed;
                // refresh them so the header does not claim the removed title.
                load(refresh = true)
            } catch (error: Exception) {
                _uiState.value = previous.copy(
                    actionMessage = listErrorMessage(error, write = true, membership = true),
                )
            }
        }
    }

    fun updateList(
        name: String,
        description: String,
        visibility: String,
        allowRecommendations: Boolean,
        tags: List<String> = emptyList(),
    ) {
        if (_uiState.value.updating) return
        _uiState.update { it.copy(updating = true, actionMessage = null) }
        viewModelScope.launch {
            try {
                val updated = withContext(Dispatchers.IO) {
                    repository.service().updateList(
                        listId,
                        UpdateListRequest(
                            name = name.trim(),
                            description = description.trim(),
                            visibility = visibility,
                            allowRecommendations = allowRecommendations && visibility == "public",
                            tags = tags,
                        ),
                    )
                }
                _uiState.update {
                    it.copy(
                        updating = false,
                        list = updated,
                        actionMessage = "List updated.",
                    )
                }
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(
                        updating = false,
                        actionMessage = listErrorMessage(error, write = true),
                    )
                }
            }
        }
    }

    fun deleteList(onDeleted: () -> Unit) {
        if (_uiState.value.deleting) return
        _uiState.update { it.copy(deleting = true, actionMessage = null) }
        viewModelScope.launch {
            try {
                val response = withContext(Dispatchers.IO) {
                    repository.service().deleteList(listId)
                }
                if (!response.isSuccessful) throw HttpException(response)
                _uiState.update { it.copy(deleting = false) }
                onDeleted()
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(
                        deleting = false,
                        actionMessage = listErrorMessage(error, write = true),
                    )
                }
            }
        }
    }

    fun clearActionMessage() {
        _uiState.update { it.copy(actionMessage = null) }
    }

    private fun SearchResult.sameListEntry(other: SearchResult): Boolean =
        source == other.source &&
            mediaType == other.mediaType &&
            mediaId == other.mediaId &&
            libraryMediaType.orEmpty() == other.libraryMediaType.orEmpty() &&
            seasonNumber == other.seasonNumber

    private companion object {
        const val PAGE_SIZE = 100
    }
}
