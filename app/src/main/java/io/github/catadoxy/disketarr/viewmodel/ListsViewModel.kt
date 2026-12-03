package io.github.catadoxy.disketarr.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.catadoxy.disketarr.data.SettingsStore
import io.github.catadoxy.disketarr.data.model.CreateListRequest
import io.github.catadoxy.disketarr.data.model.CustomList
import io.github.catadoxy.disketarr.data.model.ListSort
import io.github.catadoxy.disketarr.data.repository.DisketarrRepository
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import retrofit2.HttpException

data class ListsUiState(
    val loading: Boolean = false,
    val refreshing: Boolean = false,
    val lists: List<CustomList> = emptyList(),
    val total: Int = 0,
    val loadingMore: Boolean = false,
    val query: String = "",
    val sort: ListSort = ListSort.DEFAULT,
    val error: String? = null,
    val creating: Boolean = false,
    val actionError: String? = null,
)

@HiltViewModel
class ListsViewModel @Inject constructor(
    private val repository: DisketarrRepository,
    private val settingsStore: SettingsStore,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        ListsUiState(sort = settingsStore.listSort),
    )
    val uiState: StateFlow<ListsUiState> = _uiState.asStateFlow()

    private var searchJob: Job? = null
    private var loadJob: Job? = null
    private var loadMoreJob: Job? = null

    init {
        load()
    }

    fun load(refresh: Boolean = false) {
        // A new search or refresh supersedes the request in flight. Without
        // this, typing while the first page loads could leave the results
        // showing the old query.
        loadJob?.cancel()
        loadMoreJob?.cancel()
        _uiState.update {
            it.copy(
                loading = !refresh,
                refreshing = refresh,
                loadingMore = false,
                error = null,
            )
        }
        loadJob = viewModelScope.launch {
            try {
                val page = withContext(Dispatchers.IO) {
                    repository.service().getLists(
                        search = _uiState.value.query.takeIf { it.isNotBlank() },
                        sort = _uiState.value.sort.apiValue,
                        limit = PAGE_SIZE,
                    )
                }
                _uiState.update {
                    it.copy(
                        loading = false,
                        refreshing = false,
                        lists = page.results,
                        total = page.pagination.total,
                        error = null,
                    )
                }
            } catch (error: CancellationException) {
                throw error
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

    fun loadMore() {
        val state = _uiState.value
        if (state.loading || state.refreshing || state.loadingMore) return
        if (state.lists.size >= state.total) return
        val query = state.query
        val sort = state.sort
        val offset = state.lists.size
        _uiState.update { it.copy(loadingMore = true, error = null) }
        loadMoreJob = viewModelScope.launch {
            try {
                val page = withContext(Dispatchers.IO) {
                    repository.service().getLists(
                        search = query.takeIf { it.isNotBlank() },
                        sort = sort.apiValue,
                        limit = PAGE_SIZE,
                        offset = offset,
                    )
                }
                _uiState.update {
                    it.copy(
                        loadingMore = false,
                        lists = (it.lists + page.results).distinctBy { list -> list.id },
                        total = page.pagination.total,
                        error = null,
                    )
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(
                        loadingMore = false,
                        error = listErrorMessage(error, write = false),
                    )
                }
            }
        }
    }

    fun onQueryChange(query: String) {
        _uiState.update { it.copy(query = query) }
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            delay(350)
            load()
        }
    }

    fun selectSort(sort: ListSort) {
        if (sort == _uiState.value.sort) return
        settingsStore.listSort = sort
        _uiState.update { it.copy(sort = sort) }
        load(refresh = _uiState.value.lists.isNotEmpty())
    }

    /** Refresh after returning from a detail, without flickering a first load. */
    fun refreshOnResume() {
        val state = _uiState.value
        if (state.loading || state.refreshing) return
        load(refresh = state.lists.isNotEmpty())
    }

    fun createList(
        name: String,
        description: String,
        visibility: String,
        allowRecommendations: Boolean,
        tags: List<String> = emptyList(),
        onCreated: (CustomList) -> Unit,
    ) {
        if (_uiState.value.creating) return
        _uiState.update { it.copy(creating = true, actionError = null) }
        viewModelScope.launch {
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
                _uiState.update {
                    it.copy(
                        creating = false,
                        actionError = null,
                        query = "",
                        total = it.total + 1,
                        lists = listOf(list) + it.lists.filterNot { existing -> existing.id == list.id },
                    )
                }
                onCreated(list)
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(
                        creating = false,
                        actionError = listErrorMessage(error, write = true),
                    )
                }
            }
        }
    }

    fun clearActionError() {
        _uiState.update { it.copy(actionError = null) }
    }

    private companion object {
        const val PAGE_SIZE = 100
    }
}

/** A message that tells the user which Floppy token scope is missing. */
internal fun listErrorMessage(
    error: Throwable,
    write: Boolean,
    membership: Boolean = false,
): String {
    val code = (error as? HttpException)?.code()
    return when {
        code == 403 && write ->
            "This token cannot change lists. Add the lists:write scope to the App token " +
                "in Floppy Settings -> Integrations -> App tokens. If it is already set, " +
                "only the list's owner can edit or delete it."
        code == 403 ->
            "This token cannot read lists. Add the lists:read scope to the App token " +
                "in Floppy Settings -> Integrations -> App tokens."
        code == 404 && membership -> "That title or list no longer exists on Floppy."
        code == 404 -> "That list no longer exists."
        error is IOException -> "Could not reach the server. Check the connection and try again."
        else -> "List request failed: ${error.message ?: "unknown error"}"
    }
}
