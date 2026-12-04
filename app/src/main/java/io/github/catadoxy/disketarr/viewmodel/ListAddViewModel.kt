package io.github.catadoxy.disketarr.viewmodel

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.catadoxy.disketarr.data.model.SearchResult
import io.github.catadoxy.disketarr.data.model.canAddToList
import io.github.catadoxy.disketarr.data.model.listAddKey
import io.github.catadoxy.disketarr.data.model.listAddLibrary
import io.github.catadoxy.disketarr.data.model.listAddMediaType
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
import retrofit2.HttpException

data class ListAddUiState(
    val listName: String = "",
    val loadingList: Boolean = false,
    val listError: String? = null,
    val isSmart: Boolean = false,
    val adding: Set<String> = emptySet(),
    val added: Set<String> = emptySet(),
    val message: String? = null,
    val messageIsError: Boolean = false,
)

/**
 * Search results are added straight to one list from its "Add title" action.
 *
 * This deliberately does not track the media first: Floppy's list route creates
 * an item from provider metadata when it has not seen it yet, which is what the
 * web list page does too. The item type and library are resolved from the search
 * hit so a TMDB anime is sent as a `tv` item in the Anime library.
 */
@HiltViewModel
class ListAddViewModel @Inject constructor(
    private val repository: DisketarrRepository,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val listId: String = savedStateHandle.get<String>("listId").orEmpty()

    private val _uiState = MutableStateFlow(ListAddUiState())
    val uiState: StateFlow<ListAddUiState> = _uiState.asStateFlow()

    init {
        loadList()
    }

    fun loadList() {
        if (listId.isBlank()) {
            _uiState.update { it.copy(listError = "List not found.") }
            return
        }
        if (_uiState.value.loadingList) return
        _uiState.update { it.copy(loadingList = true, listError = null) }
        viewModelScope.launch {
            try {
                val list = withContext(Dispatchers.IO) {
                    repository.service().getList(listId)
                }
                _uiState.update {
                    it.copy(
                        loadingList = false,
                        listName = list.name,
                        isSmart = list.isSmart,
                        listError = null,
                    )
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(
                        loadingList = false,
                        listError = listErrorMessage(error, write = false),
                    )
                }
            }
        }
    }

    /**
     * Add one search hit to the list. [searchedLibrary] is the library whose
     * tab the user searched in, used for untracked TMDB anime and movies.
     */
    fun addItem(result: SearchResult, searchedLibrary: String?) {
        val state = _uiState.value
        val key = result.listAddKey()
        if (state.isSmart) {
            _uiState.update {
                it.copy(
                    message = "Smart lists are filled by their rules and cannot be edited.",
                    messageIsError = true,
                )
            }
            return
        }
        if (key in state.adding || key in state.added) return
        if (!result.canAddToList()) {
            _uiState.update {
                it.copy(
                    message = "That result is missing the ids needed to add it.",
                    messageIsError = true,
                )
            }
            return
        }

        _uiState.update {
            it.copy(
                adding = it.adding + key,
                message = null,
                messageIsError = false,
            )
        }
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    repository.service().addMediaToList(
                        mediaType = result.listAddMediaType(),
                        source = result.source,
                        mediaId = result.mediaId,
                        listId = listId,
                        libraryMediaType = result.listAddLibrary(searchedLibrary),
                    )
                }
                markAdded(result, key)
            } catch (error: CancellationException) {
                throw error
            } catch (error: HttpException) {
                when (error.code()) {
                    409 -> markAdded(result, key, alreadyThere = true)
                    400 -> failAdd(
                        key,
                        "Floppy could not add this title to a list. It may not support this media type.",
                    )
                    else -> failAdd(
                        key,
                        listErrorMessage(error, write = true, membership = true),
                    )
                }
            } catch (error: Exception) {
                failAdd(key, listErrorMessage(error, write = true, membership = true))
            }
        }
    }

    private fun markAdded(result: SearchResult, key: String, alreadyThere: Boolean = false) {
        _uiState.update {
            val name = it.listName.ifBlank { "this list" }
            val title = result.title?.takeIf { value -> value.isNotBlank() } ?: "That title"
            it.copy(
                adding = it.adding - key,
                added = it.added + key,
                message = if (alreadyThere) {
                    "$title is already in $name."
                } else {
                    "Added $title to $name."
                },
                messageIsError = false,
            )
        }
    }

    private fun failAdd(key: String, message: String) {
        _uiState.update {
            it.copy(
                adding = it.adding - key,
                message = message,
                messageIsError = true,
            )
        }
    }
}
