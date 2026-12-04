package io.github.catadoxy.disketarr.viewmodel

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.catadoxy.disketarr.data.SettingsStore
import io.github.catadoxy.disketarr.data.model.PersonProfile
import io.github.catadoxy.disketarr.data.model.TitleGridColumns
import io.github.catadoxy.disketarr.data.model.TitleLayout
import io.github.catadoxy.disketarr.data.repository.DisketarrRepository
import java.io.IOException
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

enum class PersonSection {
    WATCHED,
    FILMOGRAPHY,
}

data class PersonUiState(
    val loading: Boolean = false,
    val profile: PersonProfile? = null,
    val error: String? = null,
    val loadingMore: PersonSection? = null,
    val moreError: String? = null,
    val moreErrorSection: PersonSection? = null,
)

@HiltViewModel
class PersonViewModel @Inject constructor(
    private val repository: DisketarrRepository,
    private val settingsStore: SettingsStore,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val source: String = savedStateHandle.get<String>("source").orEmpty()
    private val personId: String = savedStateHandle.get<String>("personId").orEmpty()

    private val _uiState = MutableStateFlow(PersonUiState())
    val uiState: StateFlow<PersonUiState> = _uiState.asStateFlow()

    private val _layout = MutableStateFlow(settingsStore.personTitleLayout)
    val layout: StateFlow<TitleLayout> = _layout.asStateFlow()

    private val _columns = MutableStateFlow(settingsStore.personTitleColumns)
    val columns: StateFlow<TitleGridColumns> = _columns.asStateFlow()

    fun setLayout(layout: TitleLayout) {
        _layout.value = layout
        settingsStore.personTitleLayout = layout
    }

    fun setColumns(columns: TitleGridColumns) {
        _columns.value = columns
        settingsStore.personTitleColumns = columns
    }

    init {
        load()
    }

    fun load() {
        if (source.isBlank() || personId.isBlank()) {
            _uiState.value = PersonUiState(error = "Person not found.")
            return
        }
        if (_uiState.value.loading) return
        _uiState.value = PersonUiState(loading = true)
        viewModelScope.launch {
            try {
                val profile = withContext(Dispatchers.IO) {
                    repository.service().getPerson(
                        source = source,
                        personId = personId,
                    )
                }
                _uiState.value = PersonUiState(profile = profile)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _uiState.value = PersonUiState(error = personErrorMessage(error))
            }
        }
    }

    fun loadMore(section: PersonSection) {
        val state = _uiState.value
        val current = state.profile ?: return
        val nextPage = when (section) {
            PersonSection.WATCHED -> current.watchedNextPage
            PersonSection.FILMOGRAPHY -> current.filmographyNextPage
        } ?: return
        if (state.loading || state.loadingMore != null) return

        _uiState.update {
            it.copy(loadingMore = section, moreError = null, moreErrorSection = null)
        }
        viewModelScope.launch {
            try {
                val page = withContext(Dispatchers.IO) {
                    repository.service().getPerson(
                        source = source,
                        personId = personId,
                        section = when (section) {
                            PersonSection.WATCHED -> "watched"
                            PersonSection.FILMOGRAPHY -> "filmography"
                        },
                        creditsPage = nextPage.takeIf {
                            section == PersonSection.FILMOGRAPHY
                        },
                        watchedPage = nextPage.takeIf {
                            section == PersonSection.WATCHED
                        },
                    )
                }
                _uiState.update { latest ->
                    val profile = latest.profile ?: return@update latest
                    val updated = when (section) {
                        PersonSection.WATCHED -> profile.copy(
                            watched = (profile.watched + page.watched)
                                .distinctBy { credit -> credit.key },
                            watchedTotal = page.watchedTotal
                                .takeIf { it > 0 }
                                ?: profile.watchedTotal,
                            watchedNextPage = page.watchedNextPage,
                        )

                        PersonSection.FILMOGRAPHY -> profile.copy(
                            filmography = (profile.filmography + page.filmography)
                                .distinctBy { credit -> credit.key },
                            filmographyTotal = page.filmographyTotal
                                .takeIf { it > 0 }
                                ?: profile.filmographyTotal,
                            filmographyNextPage = page.filmographyNextPage,
                        )
                    }
                    latest.copy(
                        loadingMore = null,
                        moreError = null,
                        moreErrorSection = null,
                        profile = updated,
                    )
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(
                        loadingMore = null,
                        moreError = personErrorMessage(error),
                        moreErrorSection = section,
                    )
                }
            }
        }
    }
}

/** A message that tells the user which Floppy token scope or provider is missing. */
internal fun personErrorMessage(error: Throwable): String {
    val code = (error as? HttpException)?.code()
    return when {
        code == 403 ->
            "This token cannot read person profiles. Add the catalog:read scope " +
                "to the App token in Floppy Settings -> Integrations -> App tokens."
        code == 400 -> "Person profiles are not available for this title's source."
        code == 404 -> "That person could not be found."
        code == 502 -> "The metadata provider is currently unavailable. Try again later."
        error is IOException -> "Could not reach the server. Check the connection and try again."
        else -> "Person request failed: ${error.message ?: "unknown error"}"
    }
}
