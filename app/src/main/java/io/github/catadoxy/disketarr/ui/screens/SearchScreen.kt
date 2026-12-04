package io.github.catadoxy.disketarr.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import kotlinx.coroutines.delay
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import io.github.catadoxy.disketarr.data.model.LibraryType
import io.github.catadoxy.disketarr.data.model.MediaStatus
import io.github.catadoxy.disketarr.data.model.Pagination
import io.github.catadoxy.disketarr.data.model.SearchResult
import io.github.catadoxy.disketarr.data.model.TitleGridColumns
import io.github.catadoxy.disketarr.data.model.TitleLayout
import io.github.catadoxy.disketarr.data.model.listAddKey
import io.github.catadoxy.disketarr.ui.components.DisplayOptionsMenu
import io.github.catadoxy.disketarr.ui.components.SwipeableTabPager
import io.github.catadoxy.disketarr.ui.components.TitleGridCard
import io.github.catadoxy.disketarr.ui.components.UnderlineTabRow
import io.github.catadoxy.disketarr.ui.components.titleGridCells
import io.github.catadoxy.disketarr.viewmodel.SearchUiState
import io.github.catadoxy.disketarr.viewmodel.SearchViewModel
import io.github.catadoxy.disketarr.viewmodel.normalizeMediaType
import io.github.catadoxy.disketarr.viewmodel.pageNumber
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

private data class MediaTypeOption(
    val key: String,
    val label: String,
    val icon: ImageVector,
)

/**
 * Search mode used by a list's "Add title" action. Tapping the action on a
 * result adds it straight to [listName]; tapping the result still opens its
 * details. [onAdd] receives the library of the selected search tab.
 */
data class ListAddSearchUi(
    val listName: String,
    val addingKeys: Set<String> = emptySet(),
    val addedKeys: Set<String> = emptySet(),
    val message: String? = null,
    val messageIsError: Boolean = false,
    val onAdd: (SearchResult, String) -> Unit,
)

@Composable
fun SearchScreen(
    onResultClick: (SearchResult, String) -> Unit,
    title: String = "Search",
    onBack: (() -> Unit)? = null,
    listAdd: ListAddSearchUi? = null,
) {
    val viewModel: SearchViewModel = hiltViewModel()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val recentSearches by viewModel.recentSearches.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    // The categories that are shown: the user's selection, minus the ones
    // Floppy does not have and the ones its anime setting rules out.
    val categories by viewModel.settingsStore.categories.collectAsStateWithLifecycle()
    val selectedCategories = categories.effective.ifEmpty {
        io.github.catadoxy.disketarr.data.model.LibraryMediaTypes.ALL.toSet()
    }
    val mediaTypes = listOf(
        MediaTypeOption("movie", "Movie", Icons.Default.Movie),
        MediaTypeOption("tv", "TV", Icons.Default.LiveTv),
        MediaTypeOption("anime", "Anime", Icons.Default.AutoAwesome),
        MediaTypeOption("manga", "Manga", Icons.AutoMirrored.Filled.MenuBook),
        MediaTypeOption("game", "Game", Icons.Default.SportsEsports),
        MediaTypeOption("boardgame", "Board Game", Icons.Default.SportsEsports),
        MediaTypeOption("music", "Music", Icons.Default.MusicNote),
        MediaTypeOption("podcast", "Podcast", Icons.Default.MusicNote),
        MediaTypeOption("book", "Book", Icons.AutoMirrored.Filled.MenuBook),
        MediaTypeOption("comic", "Comic", Icons.AutoMirrored.Filled.MenuBook),
    ).filter { selectedCategories.contains(normalizeMediaType(it.key)) }
    var selectedType by remember { mutableStateOf("movie") }
    val settingsStore = viewModel.settingsStore
    var layout by remember { mutableStateOf(settingsStore.searchTitleLayout) }
    var columns by remember { mutableStateOf(settingsStore.searchTitleColumns) }

    /**
     * The Floppy library a result is tracked in.
     *
     * The search type decides it: an anime found in the Anime tab belongs in
     * the Anime library, even though the item itself is a TMDB "tv" show.
     */
    val searchLibrary = LibraryType.forMediaType(selectedType)

    fun submitSearch() {
        viewModel.searchMedia(query.trim(), mediaType = selectedType)
    }

    LaunchedEffect(query, selectedType) {
        if (query.trim().length >= 3) {
            delay(350)
            viewModel.searchMedia(query.trim(), mediaType = selectedType)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
            }
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
        }

        Surface(
            tonalElevation = 2.dp,
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.fillMaxWidth(),
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = {
                    query = it
                    if (query.isBlank()) {
                        viewModel.searchMedia("", mediaType = selectedType)
                    }
                },
                label = { Text("Search your media catalog") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    IconButton(onClick = { submitSearch() }) {
                        Icon(Icons.Default.Search, contentDescription = "Run search")
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { submitSearch() }),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(4.dp),
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            UnderlineTabRow(
                tabs = mediaTypes.map { it.label },
                selectedIndex = mediaTypes
                    .indexOfFirst { normalizeMediaType(it.key) == selectedType }
                    .coerceAtLeast(0),
                onSelect = { index ->
                    val normalized = normalizeMediaType(mediaTypes[index].key)
                    selectedType = normalized
                    if (query.isNotBlank()) {
                        viewModel.searchMedia(query.trim(), mediaType = normalized)
                    }
                },
                modifier = Modifier.weight(1f),
            )

            DisplayOptionsMenu(
                layout = layout,
                columns = columns,
                onLayoutChange = {
                    layout = it
                    settingsStore.searchTitleLayout = it
                },
                onColumnsChange = {
                    columns = it
                    settingsStore.searchTitleColumns = it
                },
                modifier = Modifier.padding(start = 12.dp),
            )
        }

        listAdd?.let { ListAddBanner(it) }

        SwipeableTabPager(
            pageCount = mediaTypes.size,
            selectedIndex = mediaTypes
                .indexOfFirst { normalizeMediaType(it.key) == selectedType }
                .coerceAtLeast(0),
            onPageSelected = { index ->
                val normalized = normalizeMediaType(mediaTypes[index].key)
                if (normalized != selectedType) {
                    selectedType = normalized
                    if (query.isNotBlank()) {
                        viewModel.searchMedia(query.trim(), mediaType = normalized)
                    }
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) { page ->
            val pageType = normalizeMediaType(mediaTypes[page].key)
            if (pageType != selectedType) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else {
        when (val state = uiState) {
            is SearchUiState.Idle -> {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (recentSearches.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Recent searches",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "Clear",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.clickable { viewModel.clearRecents() },
                            )
                        }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(recentSearches) { recent ->
                                FilterChip(
                                    selected = false,
                                    onClick = {
                                        query = recent
                                        viewModel.searchMedia(recent, mediaType = selectedType)
                                    },
                                    label = { Text(recent) },
                                )
                            }
                        }
                    }
                    EmptySearchState("Search movies, tv, anime, manga, comics, games, board games, music, podcasts, and books")
                }
            }
            is SearchUiState.Loading -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            is SearchUiState.Error -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    io.github.catadoxy.disketarr.ui.components.AppRetryableError(
                        message = state.message,
                        onRetry = { if (query.isNotBlank()) viewModel.searchMedia(query.trim(), mediaType = selectedType) },
                    )
                }
            }
            is SearchUiState.Success -> {
                val response = state.response
                if (response.results.isEmpty()) {
                    EmptySearchState("No results found. Try different keywords.")
                } else if (layout == TitleLayout.GRID) {
                    LazyVerticalGrid(
                        columns = titleGridCells(columns),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Text(
                                text = "${response.pagination.total} total results",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        items(response.results) { result ->
                            val addKey = result.listAddKey()
                            TitleGridCard(
                                image = result.image,
                                title = result.title ?: "Unknown Title",
                                watched = result.status == MediaStatus.COMPLETED,
                                onClick = { onResultClick(result, searchLibrary) },
                                onAdd = listAdd?.let { ui ->
                                    { ui.onAdd(result, searchLibrary) }
                                },
                                adding = listAdd?.addingKeys?.contains(addKey) == true,
                                added = listAdd?.addedKeys?.contains(addKey) == true,
                            )
                        }

                        item(span = { GridItemSpan(maxLineSpan) }) {
                            SearchPagination(
                                pagination = response.pagination,
                                onLoadPage = { page, limit ->
                                    viewModel.loadPage(page, limit)
                                },
                            )
                        }
                    }
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        item {
                            Text(
                                text = "${response.pagination.total} total results",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        items(response.results) { result ->
                            val addKey = result.listAddKey()
                            SearchResultRow(
                                result = result,
                                onClick = { onResultClick(result, searchLibrary) },
                                onAdd = listAdd?.let { ui ->
                                    { ui.onAdd(result, searchLibrary) }
                                },
                                adding = listAdd?.addingKeys?.contains(addKey) == true,
                                added = listAdd?.addedKeys?.contains(addKey) == true,
                            )
                        }

                        item {
                            SearchPagination(
                                pagination = response.pagination,
                                onLoadPage = { page, limit ->
                                    viewModel.loadPage(page, limit)
                                },
                            )
                        }
                    }
                }
            }
        }
            }
        }
    }
}

@Composable
private fun ListAddBanner(ui: ListAddSearchUi) {
    val target = ui.listName.takeIf { it.isNotBlank() } ?: "this list"
    val isError = ui.messageIsError
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = if (isError) {
            MaterialTheme.colorScheme.errorContainer
        } else {
            MaterialTheme.colorScheme.primaryContainer
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = "Adding to $target",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = if (isError) {
                    MaterialTheme.colorScheme.onErrorContainer
                } else {
                    MaterialTheme.colorScheme.onPrimaryContainer
                },
            )
            Text(
                text = ui.message ?: "Tap + on a result to add it. Tap the result itself to open it.",
                style = MaterialTheme.typography.bodySmall,
                color = if (isError) {
                    MaterialTheme.colorScheme.onErrorContainer
                } else {
                    MaterialTheme.colorScheme.onPrimaryContainer
                },
            )
        }
    }
}

@Composable
private fun SearchPagination(
    pagination: Pagination,
    onLoadPage: (page: Int, limit: Int) -> Unit,
) {
    if (pagination.total <= pagination.limit || pagination.limit <= 0) return

    val currentPage = pageNumber(pagination.offset, pagination.limit)
    val totalPages = max(1, ceil(pagination.total.toDouble() / pagination.limit.toDouble()).toInt())
    val windowStart = max(1, currentPage - 2)
    val windowEnd = min(totalPages, currentPage + 2)
    val pages = (windowStart..windowEnd).toList()

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = { onLoadPage(currentPage - 1, pagination.limit) },
                enabled = currentPage > 1,
            ) {
                Icon(Icons.Default.ChevronLeft, contentDescription = "Previous page")
            }

            pages.forEach { page ->
                val selected = page == currentPage
                Surface(
                    shape = CircleShape,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                    modifier = Modifier.padding(horizontal = 2.dp),
                ) {
                    Text(
                        text = page.toString(),
                        color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier
                            .clickable { onLoadPage(page, pagination.limit) }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }

            IconButton(
                onClick = { onLoadPage(currentPage + 1, pagination.limit) },
                enabled = currentPage < totalPages,
            ) {
                Icon(Icons.Default.ChevronRight, contentDescription = "Next page")
            }
        }
    }
}

@Composable
private fun EmptySearchState(message: String) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 24.dp),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(28.dp),
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SearchResultRow(
    result: SearchResult,
    onClick: () -> Unit,
    onAdd: (() -> Unit)? = null,
    adding: Boolean = false,
    added: Boolean = false,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AsyncImage(
                model = result.image,
                contentDescription = result.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(width = 64.dp, height = 88.dp)
                    .clip(RoundedCornerShape(14.dp)),
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 12.dp),
            ) {
                Text(
                    result.title ?: "Unknown Title",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                val subtitle = listOfNotNull(
                    result.mediaType.replaceFirstChar { it.uppercase() },
                    result.source.replaceFirstChar { it.uppercase() },
                ).joinToString(" · ")
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            if (onAdd != null) {
                when {
                    adding -> CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(20.dp),
                    )

                    added -> Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "Added to list",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp),
                    )

                    else -> IconButton(onClick = onAdd) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "Add to list",
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .background(
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    MaterialTheme.colorScheme.primary,
                                    MaterialTheme.colorScheme.tertiary,
                                ),
                            ),
                            shape = RoundedCornerShape(50),
                        ),
                )
            }
        }
    }
}

