package io.github.catadoxy.disketarr.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.catadoxy.disketarr.data.model.CustomList
import io.github.catadoxy.disketarr.data.model.ListItemSort
import io.github.catadoxy.disketarr.data.model.MediaStatus
import io.github.catadoxy.disketarr.data.model.SearchResult
import io.github.catadoxy.disketarr.data.model.TitleLayout
import io.github.catadoxy.disketarr.ui.components.AppEmptyState
import io.github.catadoxy.disketarr.ui.components.AppRetryableError
import io.github.catadoxy.disketarr.ui.components.DisplayOptionsMenu
import io.github.catadoxy.disketarr.ui.components.MediaRow
import io.github.catadoxy.disketarr.ui.components.TitleGridCard
import io.github.catadoxy.disketarr.ui.components.titleGridCells
import io.github.catadoxy.disketarr.viewmodel.ListDetailViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ListDetailScreen(
    onBack: () -> Unit,
    onOpenDetail: (SearchResult, String) -> Unit,
    onDeleted: () -> Unit,
    onAddTitle: () -> Unit = {},
) {
    val viewModel: ListDetailViewModel = hiltViewModel()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val sharing by viewModel.sharing.collectAsStateWithLifecycle()
    val layout by viewModel.layout.collectAsStateWithLifecycle()
    val columns by viewModel.columns.collectAsStateWithLifecycle()
    val isGrid = layout == TitleLayout.GRID
    var showEdit by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }
    var showSharing by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var isEditing by remember { mutableStateOf(false) }
    var removeTarget by remember { mutableStateOf<SearchResult?>(null) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.refreshOnResume()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 4.dp, top = 8.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Text(
                text = state.list?.name ?: "List",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (isEditing) {
                TextButton(onClick = { isEditing = false }) {
                    Text("Done")
                }
            } else {
                DisplayOptionsMenu(
                    layout = layout,
                    columns = columns,
                    onLayoutChange = viewModel::setLayout,
                    onColumnsChange = viewModel::setColumns,
                )
                if (state.list != null) {
                    Box {
                        IconButton(onClick = { showMenu = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = "List actions")
                        }
                        DropdownMenu(
                            expanded = showMenu,
                            onDismissRequest = { showMenu = false },
                        ) {
                            if (state.list?.isSmart == false) {
                                DropdownMenuItem(
                                    text = { Text("Edit list") },
                                    onClick = {
                                        showMenu = false
                                        showEdit = true
                                    },
                                )
                                if (state.total > 0) {
                                    DropdownMenuItem(
                                        text = { Text("Edit list titles") },
                                        onClick = {
                                            showMenu = false
                                            isEditing = true
                                        },
                                    )
                                }
                            }
                            DropdownMenuItem(
                                text = { Text("Manage sharing") },
                                onClick = {
                                    showMenu = false
                                    showSharing = true
                                    viewModel.openSharing()
                                },
                            )
                            if (state.list?.isSmart == false) {
                                DropdownMenuItem(
                                    text = { Text("Delete list") },
                                    onClick = {
                                        showMenu = false
                                        showDelete = true
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }

        if (state.list != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = state.query,
                    onValueChange = viewModel::onQueryChange,
                    placeholder = { Text("Search this list") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (state.query.isNotBlank()) {
                            IconButton(onClick = { viewModel.onQueryChange("") }) {
                                Icon(Icons.Default.Clear, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                ListItemSortMenu(
                    selected = state.sort,
                    onSelect = viewModel::selectSort,
                    modifier = Modifier.padding(start = 4.dp),
                )
            }
            if (state.loading) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                )
            }
        }

        when {
            state.loading && state.list == null -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }

            state.error != null && state.list == null -> AppRetryableError(
                message = state.error.orEmpty(),
                onRetry = { viewModel.load() },
            )

            state.list != null -> PullToRefreshBox(
                isRefreshing = state.refreshing,
                onRefresh = { viewModel.load(refresh = true) },
                modifier = Modifier.fillMaxSize(),
            ) {
                val list = state.list ?: return@PullToRefreshBox
                val itemSidePadding = if (isGrid) 0.dp else 16.dp
                LazyVerticalGrid(
                    columns = if (isGrid) titleGridCells(columns) else GridCells.Fixed(1),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = if (isGrid) {
                        PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp)
                    } else {
                        PaddingValues(bottom = 32.dp)
                    },
                    verticalArrangement = if (isGrid) {
                        Arrangement.spacedBy(12.dp)
                    } else {
                        Arrangement.Top
                    },
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        ListHeader(
                            list = list,
                            actionMessage = state.actionMessage ?: state.error,
                            isActionError = state.error != null && state.actionMessage == null,
                            horizontalPadding = itemSidePadding,
                        )
                    }

                    if (list.isSmart) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Text(
                                text = "This is a smart list. Its items follow its rules and " +
                                    "cannot be edited here.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(
                                    horizontal = itemSidePadding,
                                    vertical = 8.dp,
                                ),
                            )
                        }
                    } else if (isEditing) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Text(
                                text = "Tap the trash icon on a title to remove it from this list.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(
                                    horizontal = itemSidePadding,
                                    vertical = 8.dp,
                                ),
                            )
                        }
                    }

                    if (state.query.isNotBlank()) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Text(
                                text = "${state.total} ${
                                    if (state.total == 1) "match" else "matches"
                                } for \"${state.query}\"",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(
                                    horizontal = itemSidePadding,
                                    vertical = 8.dp,
                                ),
                            )
                        }
                    }

                    if (state.items.isEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = itemSidePadding, vertical = 24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                AppEmptyState(
                                    when {
                                        state.query.isNotBlank() ->
                                            "No titles match that search."
                                        list.isSmart ->
                                            "No titles match this smart list's rules."
                                        else -> "No items in this list yet."
                                    },
                                )
                                Text(
                                    text = when {
                                        state.query.isNotBlank() ->
                                            "Try a different search or clear it."
                                        list.isSmart ->
                                            "Adjust the rules in Floppy to change what it shows."
                                        else ->
                                            "Tap Add title to search for a title to add."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    } else {
                        items(state.items, key = { it.listKey() }) { item ->
                            val openItem = {
                                onOpenDetail(item, item.libraryMediaType.orEmpty())
                            }
                            val removeItem: (() -> Unit)? = if (isEditing && !list.isSmart) {
                                { removeTarget = item }
                            } else {
                                null
                            }
                            if (isGrid) {
                                TitleGridCard(
                                    image = item.image,
                                    title = item.title ?: "Untitled",
                                    watched = item.status == MediaStatus.COMPLETED,
                                    onClick = openItem,
                                    onRemove = removeItem,
                                )
                            } else {
                                MediaRow(
                                    item = item,
                                    onClick = openItem,
                                    onRemove = removeItem,
                                )
                            }
                        }
                    }

                    if (state.items.size < state.total) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Button(
                                onClick = viewModel::loadMore,
                                enabled = !state.loadingMore,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = itemSidePadding, vertical = 12.dp),
                            ) {
                                Text(if (state.loadingMore) "Loading..." else "Load more")
                            }
                        }
                    }

                    if (!list.isSmart && !isEditing && state.query.isBlank()) {
                        if (isGrid) {
                            item {
                                AddTitleCard(onClick = onAddTitle)
                            }
                        } else {
                            item(span = { GridItemSpan(maxLineSpan) }) {
                                Button(
                                    onClick = onAddTitle,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = itemSidePadding, vertical = 12.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Add,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text("Add title")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEdit && state.list != null) {
        ListEditDialog(
            initial = state.list,
            saving = state.updating,
            error = null,
            onDismiss = { showEdit = false },
            onSave = { name, description, visibility, allowRecommendations, tags ->
                showEdit = false
                viewModel.updateList(name, description, visibility, allowRecommendations, tags)
            },
        )
    }

    if (showDelete && state.list != null) {
        AlertDialog(
            onDismissRequest = { if (!state.deleting) showDelete = false },
            title = { Text("Delete list?") },
            text = {
                Text(
                    "Delete \"${state.list?.name.orEmpty()}\"? The titles stay in your library.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteList { onDeleted() }
                        showDelete = false
                    },
                    enabled = !state.deleting,
                ) {
                    Text(if (state.deleting) "Deleting..." else "Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDelete = false }, enabled = !state.deleting) {
                    Text("Cancel")
                }
            },
        )
    }

    if (showSharing) {
        ListSharingDialog(
            state = sharing,
            onDismiss = {
                showSharing = false
                viewModel.closeSharing()
            },
            onAddCollaborator = viewModel::addCollaborator,
            onRemoveCollaborator = viewModel::removeCollaborator,
            onAddViewer = viewModel::addViewer,
            onRemoveViewer = viewModel::removeViewer,
        )
    }

    removeTarget?.let { item ->
        AlertDialog(
            onDismissRequest = { removeTarget = null },
            title = { Text("Remove from list?") },
            text = { Text("Remove \"${item.title ?: "this title"}\" from this list?") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.removeItem(item)
                    removeTarget = null
                }) {
                    Text("Remove")
                }
            },
            dismissButton = {
                TextButton(onClick = { removeTarget = null }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun ListItemSortMenu(
    selected: ListItemSort,
    onSelect: (ListItemSort) -> Unit,
    modifier: Modifier = Modifier,
) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        IconButton(onClick = { open = true }) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.Sort,
                contentDescription = "Sort list titles",
                tint = if (selected == ListItemSort.CUSTOM) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.primary
                },
            )
        }
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
        ) {
            Text(
                text = "SORT BY",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, top = 10.dp, bottom = 2.dp),
            )
            ListItemSort.entries.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option.label) },
                    trailingIcon = {
                        if (option == selected) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    },
                    onClick = {
                        open = false
                        onSelect(option)
                    },
                )
            }
        }
    }
}

@Composable
private fun ListHeader(
    list: CustomList,
    actionMessage: String?,
    isActionError: Boolean,
    horizontalPadding: Dp = 16.dp,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            ListCover(
                list = list,
                modifier = Modifier
                    .width(96.dp)
                    .height(132.dp),
            )
            Spacer(Modifier.width(14.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (list.description.isNotBlank()) {
                    Text(
                        text = list.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = listSummary(list),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                list.owner?.username?.let { username ->
                    Text(
                        text = "Created by $username",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (list.tags.isNotEmpty()) {
                    Text(
                        text = list.tags.joinToString(" · "),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        if (list.mediaTypeBreakdown.isNotEmpty()) {
            Text(
                text = list.mediaTypeBreakdown.joinToString(" · ") {
                    "${it.label} ${it.count}"
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        actionMessage?.takeIf { it.isNotBlank() }?.let { message ->
            Surface(
                color = if (isActionError) {
                    MaterialTheme.colorScheme.errorContainer
                } else {
                    MaterialTheme.colorScheme.primaryContainer
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isActionError) {
                        MaterialTheme.colorScheme.onErrorContainer
                    } else {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    },
                    modifier = Modifier.padding(12.dp),
                )
            }
        }
    }
}

@Composable
private fun AddTitleCard(onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(0.56f),
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = Icons.Default.Add,
                contentDescription = "Add a title to this list",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(28.dp),
            )
            Text(
                text = "Add title",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}

private fun SearchResult.listKey(): String =
    "$source|$mediaType|$mediaId|${libraryMediaType.orEmpty()}|${seasonNumber ?: -1}"
