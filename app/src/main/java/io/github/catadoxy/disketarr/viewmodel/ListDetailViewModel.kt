package io.github.catadoxy.disketarr.viewmodel

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.catadoxy.disketarr.data.SettingsStore
import io.github.catadoxy.disketarr.data.model.CustomList
import io.github.catadoxy.disketarr.data.model.ListItemSort
import io.github.catadoxy.disketarr.data.model.ListUsernamesRequest
import io.github.catadoxy.disketarr.data.model.SearchResult
import io.github.catadoxy.disketarr.data.model.TitleGridColumns
import io.github.catadoxy.disketarr.data.model.TitleLayout
import io.github.catadoxy.disketarr.data.model.UpdateListRequest
import io.github.catadoxy.disketarr.data.repository.DisketarrRepository
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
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
    /** Server-side title search inside this list. */
    val query: String = "",
    /** Server-side order of the list's titles; Custom is Floppy's saved order. */
    val sort: ListItemSort = ListItemSort.DEFAULT,
    val error: String? = null,
    val actionMessage: String? = null,
    val updating: Boolean = false,
    val deleting: Boolean = false,
)

/**
 * The sharing sheet's state.
 *
 * Floppy's list payload already carries everyone's username, so the sheet can
 * open with real data immediately. The two GET routes then decide whether the
 * current user may edit the shares: a 403 means this is a viewer and the sheet
 * stays read-only.
 */
data class ListSharingState(
    val loading: Boolean = false,
    val loaded: Boolean = false,
    val readOnly: Boolean = false,
    val owner: String = "",
    val collaborators: List<String> = emptyList(),
    val viewers: List<String> = emptyList(),
    val updating: Boolean = false,
    val error: String? = null,
    val actionMessage: String? = null,
)

@HiltViewModel
class ListDetailViewModel @Inject constructor(
    private val repository: DisketarrRepository,
    private val settingsStore: SettingsStore,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val listId: String = savedStateHandle.get<String>("listId").orEmpty()

    private var loadJob: Job? = null
    private var loadMoreJob: Job? = null
    private var searchJob: Job? = null

    private val _uiState = MutableStateFlow(ListDetailUiState())
    val uiState: StateFlow<ListDetailUiState> = _uiState.asStateFlow()

    private val _layout = MutableStateFlow(settingsStore.listTitleLayout)
    val layout: StateFlow<TitleLayout> = _layout.asStateFlow()

    private val _columns = MutableStateFlow(settingsStore.listTitleColumns)
    val columns: StateFlow<TitleGridColumns> = _columns.asStateFlow()

    fun setLayout(layout: TitleLayout) {
        _layout.value = layout
        settingsStore.listTitleLayout = layout
    }

    fun setColumns(columns: TitleGridColumns) {
        _columns.value = columns
        settingsStore.listTitleColumns = columns
    }

    private val _sharing = MutableStateFlow(ListSharingState())
    val sharing: StateFlow<ListSharingState> = _sharing.asStateFlow()

    init {
        load()
    }

    /**
     * Load the first page.
     *
     * [reloadList] is false for a search or sort change: the items come from
     * the same list, so only the items need another request. A refresh or the
     * first load reads the list too, which keeps its item count and breakdown
     * in step after an edit or removal.
     */
    fun load(refresh: Boolean = false, reloadList: Boolean = true) {
        if (listId.isBlank()) {
            _uiState.value = ListDetailUiState(loading = false, error = "List not found.")
            return
        }
        loadJob?.cancel()
        loadMoreJob?.cancel()
        val query = _uiState.value.query
        val sort = _uiState.value.sort
        val existingList = _uiState.value.list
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
                val (list, page) = withContext(Dispatchers.IO) {
                    val service = repository.service()
                    if (reloadList || existingList == null) {
                        coroutineScope {
                            val listRequest = async { service.getList(listId) }
                            val itemsRequest = async {
                                service.getListItems(
                                    listId = listId,
                                    search = query.takeIf { it.isNotBlank() },
                                    sort = sort.apiValue,
                                    limit = PAGE_SIZE,
                                    offset = 0,
                                )
                            }
                            listRequest.await() to itemsRequest.await()
                        }
                    } else {
                        existingList to service.getListItems(
                            listId = listId,
                            search = query.takeIf { it.isNotBlank() },
                            sort = sort.apiValue,
                            limit = PAGE_SIZE,
                            offset = 0,
                        )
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

    /** Refresh after returning from a media detail, so list changes show. */
    fun refreshOnResume() {
        val state = _uiState.value
        if (state.loading || state.refreshing) return
        if (state.list != null) load(refresh = true)
    }

    /**
     * Change the server-side title search. Typing is debounced so a request is
     * not sent for every character.
     */
    fun onQueryChange(query: String) {
        if (query == _uiState.value.query) return
        _uiState.update { it.copy(query = query) }
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            delay(SEARCH_DEBOUNCE_MS)
            load(reloadList = false)
        }
    }

    /** Change the server-side order of the list's titles. */
    fun selectSort(sort: ListItemSort) {
        if (sort == _uiState.value.sort) return
        searchJob?.cancel()
        _uiState.update { it.copy(sort = sort) }
        load(reloadList = false)
    }

    fun loadMore() {
        val state = _uiState.value
        if (state.loading || state.refreshing || state.loadingMore) return
        if (state.items.size >= state.total) return
        val query = state.query
        val sort = state.sort
        _uiState.update { it.copy(loadingMore = true) }
        loadMoreJob = viewModelScope.launch {
            try {
                val page = withContext(Dispatchers.IO) {
                    repository.service().getListItems(
                        listId = listId,
                        search = query.takeIf { it.isNotBlank() },
                        sort = sort.apiValue,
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
            } catch (error: CancellationException) {
                throw error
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

    fun openSharing() {
        val list = _uiState.value.list ?: return
        if (_sharing.value.loading) return
        val seed = ListSharingState(
            owner = list.owner?.username.orEmpty(),
            collaborators = list.collaborators.mapNotNull { it.username },
            viewers = list.viewers.mapNotNull { it.username },
        )
        _sharing.value = seed.copy(loading = true)
        viewModelScope.launch {
            try {
                val (collaborators, viewers) = withContext(Dispatchers.IO) {
                    coroutineScope {
                        val collaboratorsRequest = async {
                            repository.service().getListCollaborators(listId)
                        }
                        val viewersRequest = async {
                            repository.service().getListViewers(listId)
                        }
                        collaboratorsRequest.await() to viewersRequest.await()
                    }
                }
                _sharing.value = seed.copy(
                    loading = false,
                    loaded = true,
                    owner = collaborators.owner.ifBlank { seed.owner },
                    collaborators = collaborators.collaborators,
                    viewers = viewers.viewers,
                )
            } catch (error: CancellationException) {
                throw error
            } catch (error: HttpException) {
                // Viewers can read the list (and therefore its share lists) but
                // cannot open the editable sharing routes.
                _sharing.value = if (error.code() == 403) {
                    seed.copy(loading = false, loaded = true, readOnly = true)
                } else {
                    seed.copy(loading = false, error = sharingErrorMessage(error))
                }
            } catch (error: Exception) {
                _sharing.value = seed.copy(
                    loading = false,
                    error = sharingErrorMessage(error),
                )
            }
        }
    }

    fun closeSharing() {
        _sharing.value = ListSharingState()
    }

    fun addCollaborator(username: String) {
        val name = username.trim()
        val state = _sharing.value
        if (name.isBlank() || state.readOnly || state.updating) return
        if (name.equals(state.owner, ignoreCase = true) ||
            state.collaborators.any { it.equals(name, ignoreCase = true) }
        ) {
            _sharing.update { it.copy(actionMessage = "$name is already the owner or a collaborator.") }
            return
        }
        saveCollaborators(state.collaborators + name)
    }

    fun removeCollaborator(username: String) {
        val state = _sharing.value
        if (state.readOnly || state.updating) return
        saveCollaborators(state.collaborators.filterNot { it == username })
    }

    fun addViewer(username: String) {
        val name = username.trim()
        val state = _sharing.value
        if (name.isBlank() || state.readOnly || state.updating) return
        if (state.collaborators.any { it.equals(name, ignoreCase = true) }) {
            _sharing.update { it.copy(actionMessage = "$name is already a collaborator.") }
            return
        }
        if (name.equals(state.owner, ignoreCase = true) ||
            state.viewers.any { it.equals(name, ignoreCase = true) }
        ) {
            _sharing.update { it.copy(actionMessage = "$name is already the owner or a viewer.") }
            return
        }
        saveViewers(state.viewers + name)
    }

    fun removeViewer(username: String) {
        val state = _sharing.value
        if (state.readOnly || state.updating) return
        saveViewers(state.viewers.filterNot { it == username })
    }

    private fun saveCollaborators(usernames: List<String>) {
        _sharing.update { it.copy(updating = true, error = null, actionMessage = null) }
        viewModelScope.launch {
            try {
                val response = withContext(Dispatchers.IO) {
                    repository.service().updateListCollaborators(
                        listId,
                        ListUsernamesRequest(usernames),
                    )
                }
                _sharing.update {
                    it.copy(
                        updating = false,
                        collaborators = response.collaborators,
                        actionMessage = "Collaborators updated.",
                    )
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _sharing.update {
                    it.copy(updating = false, error = sharingErrorMessage(error))
                }
            }
        }
    }

    private fun saveViewers(usernames: List<String>) {
        _sharing.update { it.copy(updating = true, error = null, actionMessage = null) }
        viewModelScope.launch {
            try {
                val response = withContext(Dispatchers.IO) {
                    repository.service().updateListViewers(
                        listId,
                        ListUsernamesRequest(usernames),
                    )
                }
                _sharing.update {
                    it.copy(
                        updating = false,
                        viewers = response.viewers,
                        actionMessage = "View-only sharing updated.",
                    )
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _sharing.update {
                    it.copy(updating = false, error = sharingErrorMessage(error))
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
        const val SEARCH_DEBOUNCE_MS = 350L
    }
}

/** A message for a failed sharing read or write. */
internal fun sharingErrorMessage(error: Throwable): String {
    val http = error as? HttpException
    if (http?.code() == 404) {
        val body = runCatching { http.response()?.errorBody()?.string() }.getOrNull()
        // Floppy sends {"detail": "Unknown usernames.", "missing": ["name"]}.
        // A tiny extraction keeps the message useful without a JSON dependency in
        // the unit-test JVM, where the Android org.json stubs are not real.
        val missing = Regex(
            "\"missing\"\\s*:\\s*\\[(.*?)]",
            RegexOption.DOT_MATCHES_ALL,
        ).find(body.orEmpty())
            ?.groupValues
            ?.getOrNull(1)
            ?.split(',')
            ?.map { it.trim().trim('"') }
            ?.filter { it.isNotBlank() }
            .orEmpty()
        if (missing.isNotEmpty()) {
            val names = missing.joinToString(", ")
            return "Unknown username${if (missing.size == 1) "" else "s"}: $names."
        }
        return "That list or username no longer exists on Floppy."
    }
    return when {
        http?.code() == 403 ->
            "You do not have permission to change sharing for this list."
        http?.code() == 400 -> "Floppy rejected those usernames."
        error is IOException -> "Could not reach the server. Check the connection and try again."
        else -> "Sharing request failed: ${error.message ?: "unknown error"}"
    }
}
