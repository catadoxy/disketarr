package io.github.catadoxy.disketarr.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.catadoxy.disketarr.data.model.MediaStatus
import io.github.catadoxy.disketarr.data.model.SearchResult
import io.github.catadoxy.disketarr.data.model.TitleLayout
import io.github.catadoxy.disketarr.ui.components.AppEmptyState
import io.github.catadoxy.disketarr.ui.components.AppRetryableError
import io.github.catadoxy.disketarr.ui.components.DisplayOptionsMenu
import io.github.catadoxy.disketarr.ui.components.MediaRow
import io.github.catadoxy.disketarr.ui.components.TitleGridCard
import io.github.catadoxy.disketarr.ui.components.titleGridCells
import io.github.catadoxy.disketarr.viewmodel.GenreViewModel

@Composable
fun GenreScreen(
    onBack: () -> Unit,
    onOpenDetail: (SearchResult, String) -> Unit,
) {
    val viewModel: GenreViewModel = hiltViewModel()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val layout by viewModel.layout.collectAsStateWithLifecycle()
    val columns by viewModel.columns.collectAsStateWithLifecycle()
    val isGrid = layout == TitleLayout.GRID

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 8.dp, top = 8.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Text(
                text = state.genre.ifBlank { "Genre" },
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            DisplayOptionsMenu(
                layout = layout,
                columns = columns,
                onLayoutChange = viewModel::setLayout,
                onColumnsChange = viewModel::setColumns,
            )
        }

        when {
            state.loading && state.items.isEmpty() -> Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }

            state.error != null && state.items.isEmpty() -> Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.TopCenter,
            ) {
                AppRetryableError(
                    message = state.error.orEmpty(),
                    onRetry = viewModel::load,
                    modifier = Modifier.padding(top = 48.dp),
                )
            }

            state.items.isEmpty() && !state.canLoadMore -> Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.TopCenter,
            ) {
                AppEmptyState("No tracked titles with this genre.")
            }

            else -> LazyVerticalGrid(
                columns = if (isGrid) titleGridCells(columns) else GridCells.Fixed(1),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(
                    items = state.items,
                    key = { "${it.source}|${it.mediaType}|${it.mediaId}|${it.libraryMediaType.orEmpty()}" },
                ) { item ->
                    val open = {
                        onOpenDetail(item, item.libraryMediaType.orEmpty())
                    }
                    if (isGrid) {
                        TitleGridCard(
                            image = item.image,
                            title = item.title ?: "Untitled",
                            watched = item.status == MediaStatus.COMPLETED,
                            onClick = open,
                        )
                    } else {
                        MediaRow(item = item, onClick = open)
                    }
                }

                state.error?.let { message ->
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Text(
                            text = message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(vertical = 8.dp),
                        )
                    }
                }

                if (state.canLoadMore) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Button(
                            onClick = viewModel::loadMore,
                            enabled = !state.loadingMore,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp),
                        ) {
                            Text(if (state.loadingMore) "Loading..." else "Load more")
                        }
                    }
                }
            }
        }
    }
}
