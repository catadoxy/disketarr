package io.github.catadoxy.disketarr.viewmodel

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.catadoxy.disketarr.data.model.StudioProfile
import io.github.catadoxy.disketarr.data.repository.DisketarrRepository
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import retrofit2.HttpException

data class StudioUiState(
    val loading: Boolean = false,
    val profile: StudioProfile? = null,
    val error: String? = null,
)

@HiltViewModel
class StudioViewModel @Inject constructor(
    private val repository: DisketarrRepository,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val source: String = savedStateHandle.get<String>("source").orEmpty()
    private val studioId: String = savedStateHandle.get<String>("studioId").orEmpty()

    private val _uiState = MutableStateFlow(StudioUiState())
    val uiState: StateFlow<StudioUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun load() {
        if (source.isBlank() || studioId.isBlank()) {
            _uiState.value = StudioUiState(error = "Studio not found.")
            return
        }
        if (_uiState.value.loading) return
        _uiState.value = StudioUiState(loading = true)
        viewModelScope.launch {
            try {
                val profile = withContext(Dispatchers.IO) {
                    repository.service().getStudio(source = source, studioId = studioId)
                }
                _uiState.value = StudioUiState(profile = profile)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _uiState.value = StudioUiState(error = studioErrorMessage(error))
            }
        }
    }
}

internal fun studioErrorMessage(error: Throwable): String {
    val code = (error as? HttpException)?.code()
    return when {
        code == 403 ->
            "This token cannot read studio profiles. Add the catalog:read scope " +
                "to the App token in Floppy Settings -> Integrations -> App tokens."
        code == 400 -> "Studio profiles are not available for this title's source."
        code == 404 -> "That production company could not be found."
        code == 502 -> "The metadata provider is currently unavailable. Try again later."
        error is IOException -> "Could not reach the server. Check the connection and try again."
        else -> "Studio request failed: ${error.message ?: "unknown error"}"
    }
}
