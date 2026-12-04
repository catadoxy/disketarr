package io.github.catadoxy.disketarr.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Search
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import io.github.catadoxy.disketarr.data.model.DiscoverRail
import io.github.catadoxy.disketarr.data.model.SearchResult
import io.github.catadoxy.disketarr.ui.components.AppEmptyState
import io.github.catadoxy.disketarr.ui.components.AppRetryableError
import io.github.catadoxy.disketarr.ui.components.AppScreenHeader
import io.github.catadoxy.disketarr.ui.components.MediaRow
import io.github.catadoxy.disketarr.ui.components.SwipeableTabPager
import io.github.catadoxy.disketarr.ui.components.UnderlineTabRow
import io.github.catadoxy.disketarr.viewmodel.BrowseDateGroup
import io.github.catadoxy.disketarr.viewmodel.BrowseFilter
import io.github.catadoxy.disketarr.viewmodel.BrowseTab
import io.github.catadoxy.disketarr.viewmodel.BrowseUiState
import io.github.catadoxy.disketarr.viewmodel.BrowseViewModel
import io.github.catadoxy.disketarr.viewmodel.FILTERABLE_TABS
import io.github.catadoxy.disketarr.viewmodel.HistoryDateFilter
import io.github.catadoxy.disketarr.viewmodel.MOVIE_HISTORY_DEFAULT_STATUS
import io.github.catadoxy.disketarr.viewmodel.MOVIE_HISTORY_STATUS_OPTIONS
import io.github.catadoxy.disketarr.viewmodel.UpcomingMonthFilter
import io.github.catadoxy.disketarr.viewmodel.groupWatchedByDate
import java.time.LocalDate

/** Sort options Disketarr's media list accepts. */
private val SORT_OPTIONS = listOf(
    "date_added" to "Recently added",
    "title" to "Title",
    "score" to "My score",
    "progress" to "Progress",
    // Disketarr has no "episodes left" sort (sort=episodes_left returns 400), but
    // time_left is the remaining watch time, so shows order by how much is left.
    "time_left" to "Time left",
    "next_episode_air_date" to "Next episode",
    "release_date" to "Release date",
)

/** Narrow enough to leave the list behind it visible on a phone. */
private val FILTER_MENU_WIDTH = 240.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowseScreen(
    viewModel: BrowseViewModel,
    title: String,
    onOpenDetail: (SearchResult, String) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenLists: () -> Unit,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val filter = uiState.filter

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        AppScreenHeader(title = title) {
            IconButton(onClick = onOpenLists) {
                Icon(Icons.Default.Bookmarks, contentDescription = "Lists")
            }
            IconButton(onClick = onOpenSearch) {
                Icon(Icons.Default.Search, contentDescription = "Search for something to add")
            }
            // Discover is curated and takes no filters. The media-list tabs use
            // the general filter menu; History and Upcoming have their own
            // endpoint-specific filters.
            if (uiState.tab in FILTERABLE_TABS) {
                FilterMenu(
                    filter = filter,
                    showProgress = viewModel.mediaType == "tv" || viewModel.mediaType == "anime",
                    onApply = viewModel::applyFilter,
                )
            }
            when {
                uiState.tab == BrowseTab.HISTORY && viewModel.mediaType == "movie" ->
                    ChoiceFilterMenu(
                        title = "History status",
                        contentDescription = "History filters",
                        options = MOVIE_HISTORY_STATUS_OPTIONS,
                        selected = uiState.historyStatus,
                        active = uiState.historyStatus != MOVIE_HISTORY_DEFAULT_STATUS,
                        onSelect = viewModel::selectHistoryStatus,
                    )

                uiState.tab == BrowseTab.HISTORY ->
                    ChoiceFilterMenu(
                        title = "Watched",
                        contentDescription = "History filters",
                        options = HistoryDateFilter.entries.map { it to it.label },
                        selected = uiState.historyDateFilter,
                        active = uiState.historyDateFilter != HistoryDateFilter.ALL,
                        onSelect = viewModel::selectHistoryDateFilter,
                    )

                uiState.tab == BrowseTab.UPCOMING ->
                    ChoiceFilterMenu(
                        title = "Air dates",
                        contentDescription = "Upcoming filters",
                        options = UpcomingMonthFilter.entries.map { it to it.label },
                        selected = uiState.upcomingMonthFilter,
                        active = uiState.upcomingMonthFilter != UpcomingMonthFilter.THIS_AND_NEXT,
                        onSelect = viewModel::selectUpcomingMonthFilter,
                    )
            }
        }

        UnderlineTabRow(
            tabs = viewModel.tabs.map { it.label },
            selectedIndex = viewModel.tabs.indexOf(uiState.tab).coerceAtLeast(0),
            onSelect = { viewModel.selectTab(viewModel.tabs[it]) },
        )

        PullToRefreshBox(
            isRefreshing = uiState.loading,
            onRefresh = { viewModel.forceRefresh() },
            modifier = Modifier.fillMaxSize(),
        ) {
            SwipeableTabPager(
                pageCount = viewModel.tabs.size,
                selectedIndex = viewModel.tabs.indexOf(uiState.tab).coerceAtLeast(0),
                onPageSelected = { page -> viewModel.selectTab(viewModel.tabs[page]) },
                modifier = Modifier.fillMaxSize(),
            ) { page ->
                val tab = viewModel.tabs[page]
                BrowsePage(
                    tab = tab,
                    // A page that is not the selected tab has not been loaded
                    // yet - it shows a loading placeholder until the swipe
                    // settles and the view model fetches it.
                    state = if (tab == uiState.tab) uiState else null,
                    mediaType = viewModel.mediaType,
                    onOpenDetail = onOpenDetail,
                    onRetry = viewModel::forceRefresh,
                    onLoadMore = viewModel::loadMore,
                )
            }
        }
    }
}

@Composable
private fun BrowsePage(
    tab: BrowseTab,
    state: BrowseUiState?,
    mediaType: String,
    onOpenDetail: (SearchResult, String) -> Unit,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
) {
    if (state == null ||
        (state.loading && state.items.orEmpty().isEmpty() && state.rails.orEmpty().isEmpty())
    ) {
        RefreshableEmpty("Loading…")
        return
    }

    when {
        state.error != null && state.items.orEmpty().isEmpty() && state.rails.orEmpty().isEmpty() ->
            RefreshableError(state.error.orEmpty()) { onRetry() }

        tab == BrowseTab.DISCOVER -> DiscoverRails(state.rails, onOpenDetail, mediaType)

        state.items.isEmpty() ->
            RefreshableEmpty(
                emptyMessage(
                    tab = tab,
                    mediaType = mediaType,
                    historyStatus = state.historyStatus,
                    historyDateFilter = state.historyDateFilter,
                    upcomingMonthFilter = state.upcomingMonthFilter,
                ),
            )

        else -> {
            // History and Upcoming are diaries: the same date grouping makes
            // them readable and lets a long day's entries be folded away.
            val showDateHeaders = tab == BrowseTab.HISTORY || tab == BrowseTab.UPCOMING
            val today = LocalDate.now()
            val dateGroups = remember(state.items, today, showDateHeaders) {
                if (showDateHeaders) groupWatchedByDate(state.items, today) else emptyList()
            }
            val hasDateHeaders = dateGroups.any { it.date != null }
            var collapsedDates by remember(tab) { mutableStateOf(emptySet<String>()) }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 32.dp),
            ) {
                if (hasDateHeaders) {
                    datedMediaRows(
                        groups = dateGroups,
                        collapsed = collapsedDates,
                        onToggle = { key ->
                            collapsedDates = if (key in collapsedDates) {
                                collapsedDates - key
                            } else {
                                collapsedDates + key
                            }
                        },
                        onOpenDetail = onOpenDetail,
                        fallbackLibrary = mediaType,
                    )
                } else {
                    // History is one row per play, so the same show can appear
                    // many times. Keying by source/type/id alone collides and
                    // crashes the list, so include the position.
                    itemsIndexed(state.items) { _, item ->
                        MediaRow(item = item, onClick = { onOpenDetail(item, item.libraryMediaType ?: mediaType) })
                    }
                }
                if (state.canLoadMore) {
                    item {
                        Button(
                            onClick = onLoadMore,
                            enabled = !state.loading,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                        ) {
                            Text(if (state.loading) "Loading…" else "See more")
                        }
                    }
                }
            }
        }
    }
}

/**
 * Renders date groups with a collapsible header per day. Keys combine the date
 * with the row identity and its position within the day: a history page can
 * contain the same show several times on the same date.
 */
private fun LazyListScope.datedMediaRows(
    groups: List<BrowseDateGroup>,
    collapsed: Set<String>,
    onToggle: (String) -> Unit,
    onOpenDetail: (SearchResult, String) -> Unit,
    fallbackLibrary: String,
) {
    groups.forEach { group ->
        val isCollapsed = group.key in collapsed
        item(key = "date-${group.key}") {
            DateHeader(
                group = group,
                collapsed = isCollapsed,
                onToggle = { onToggle(group.key) },
            )
        }
        if (!isCollapsed) {
            itemsIndexed(
                items = group.items,
                key = { index, item ->
                    "row-${group.key}|${item.source}|${item.mediaType}|${item.mediaId}|" +
                        "${item.nextEpisode?.seasonNumber ?: -1}|" +
                        "${item.nextEpisode?.episodeNumber ?: -1}|$index"
                },
            ) { _, item ->
                MediaRow(
                    item = item,
                    onClick = { onOpenDetail(item, item.libraryMediaType ?: fallbackLibrary) },
                )
            }
        }
    }
}

/** A tappable day heading; the chevron points down while the day is open. */
@Composable
private fun DateHeader(
    group: BrowseDateGroup,
    collapsed: Boolean,
    onToggle: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .clickable(onClick = onToggle)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = group.label,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = group.items.size.toString(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.weight(1f))
        Icon(
            imageVector = if (collapsed) {
                Icons.AutoMirrored.Filled.KeyboardArrowRight
            } else {
                Icons.Default.KeyboardArrowDown
            },
            contentDescription = if (collapsed) {
                "Expand ${group.label}"
            } else {
                "Collapse ${group.label}"
            },
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
}

/**
 * An empty or loading state that can still be pulled. A plain Column has nothing
 * to scroll, so [PullToRefreshBox] never sees a drag.
 */
@Composable
private fun RefreshableEmpty(text: String) {
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        item {
            AppEmptyState(text = text, modifier = Modifier.padding(top = 48.dp))
        }
    }
}

@Composable
private fun RefreshableError(message: String, onRetry: () -> Unit) {
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        item {
            AppRetryableError(message = message, onRetry = onRetry, modifier = Modifier.padding(top = 48.dp))
        }
    }
}

private fun emptyMessage(
    tab: BrowseTab,
    mediaType: String,
    historyStatus: String?,
    historyDateFilter: HistoryDateFilter,
    upcomingMonthFilter: UpcomingMonthFilter,
): String = when (tab) {
    BrowseTab.IN_PROGRESS -> "Nothing in progress right now."
    BrowseTab.HISTORY -> if (mediaType == "movie") {
        if (historyStatus == MOVIE_HISTORY_DEFAULT_STATUS) {
            "Nothing completed yet."
        } else {
            "No movies with that status."
        }
    } else if (historyDateFilter != HistoryDateFilter.ALL) {
        "No history in this date range."
    } else {
        "No history yet."
    }
    BrowseTab.UPCOMING -> if (upcomingMonthFilter != UpcomingMonthFilter.THIS_AND_NEXT) {
        "Nothing upcoming in that month."
    } else {
        "Nothing upcoming."
    }
    BrowseTab.WATCHED -> "Nothing watched yet."
    BrowseTab.PLANNED -> "Nothing planned yet."
    BrowseTab.DISCOVER -> "Nothing to discover right now."
}

@Composable
private fun DiscoverRails(
    rails: List<DiscoverRail>,
    onOpenDetail: (SearchResult, String) -> Unit,
    /** The library a catalog hit is filed in when it is tracked. */
    fallbackLibrary: String,
) {
    if (rails.orEmpty().isEmpty()) {
        AppEmptyState("Nothing to discover right now.", modifier = Modifier.fillMaxWidth())
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        items(rails) { rail ->
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = rail.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
                rail.summary?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(rail.items, key = { "${it.source}|${it.mediaId}" }) { item ->
                        PosterCard(item = item, onClick = { onOpenDetail(item, item.libraryMediaType ?: fallbackLibrary) })
                    }
                }
            }
        }
    }
}

@Composable
private fun PosterCard(item: SearchResult, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .width(112.dp)
            .clickable(onClick = onClick),
    ) {
        AsyncImage(
            model = item.image,
            contentDescription = item.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .width(112.dp)
                .height(168.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
        )
        Text(
            text = item.title ?: "Untitled",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}

/** Status/date filter over one native [DropdownMenu]. */
@Composable
private fun <T> ChoiceFilterMenu(
    title: String,
    contentDescription: String,
    options: List<Pair<T, String>>,
    selected: T,
    active: Boolean,
    onSelect: (T) -> Unit,
) {
    var open by remember { mutableStateOf(false) }

    Box {
        IconButton(onClick = { open = true }) {
            Icon(
                imageVector = Icons.Default.FilterList,
                contentDescription = contentDescription,
                tint = if (active) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            modifier = Modifier.width(FILTER_MENU_WIDTH),
        ) {
            MenuLabel(title)
            options.forEach { (value, label) ->
                MenuOption(label, selected == value) {
                    open = false
                    onSelect(value)
                }
            }
        }
    }
}

/** The two panes of the filter dropdown. */
private enum class FilterPane { GENERAL, SORT }

@Composable
private fun FilterMenu(
    filter: BrowseFilter,
    /** Progress is documented as TV/anime only, so it is hidden for movies. */
    showProgress: Boolean,
    onApply: (BrowseFilter) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    var pane by remember { mutableStateOf(FilterPane.GENERAL) }
    var showRatingDialog by remember { mutableStateOf(false) }

    Box {
        IconButton(onClick = { open = true }) {
            Icon(
                imageVector = Icons.Default.FilterList,
                contentDescription = "Filter",
                tint = if (filter.isActive) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }

        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            modifier = Modifier.width(FILTER_MENU_WIDTH),
        ) {
            // Split over two panes so the dropdown stays short, and every option
            // applies as soon as it is tapped - there is no Apply button to reach.
            Row(modifier = Modifier.fillMaxWidth()) {
                PaneTab("General", pane == FilterPane.GENERAL) { pane = FilterPane.GENERAL }
                PaneTab("Sort by", pane == FilterPane.SORT) { pane = FilterPane.SORT }
            }
            HorizontalDivider()

            if (pane == FilterPane.GENERAL) {
                // No status filter: each tab pins its own status, and offering a
                // different one here would contradict the list you are looking at.
                MenuLabel("My rating")
                MenuOption(
                    "Any",
                    filter.rating == null && filter.ratingMin == null && filter.ratingMax == null,
                ) {
                    onApply(filter.copy(rating = null, ratingMin = null, ratingMax = null))
                }
                MenuOption("Not rated", filter.rating == "not_rated") {
                    onApply(filter.copy(rating = "not_rated", ratingMin = null, ratingMax = null))
                }
                MenuOption(
                    "8 or higher",
                    filter.rating == null && filter.ratingMin == 8.0 && filter.ratingMax == null,
                ) {
                    onApply(filter.copy(rating = null, ratingMin = 8.0, ratingMax = null))
                }
                MenuOption(
                    "5 or higher",
                    filter.rating == null && filter.ratingMin == 5.0 && filter.ratingMax == null,
                ) {
                    onApply(filter.copy(rating = null, ratingMin = 5.0, ratingMax = null))
                }
                MenuOption(
                    text = customRatingLabel(filter),
                    selected = hasCustomRating(filter),
                ) {
                    open = false
                    showRatingDialog = true
                }

                if (showProgress) {
                    HorizontalDivider()
                    MenuLabel("Progress")
                    MenuOption("Any", filter.progress == null) {
                        onApply(filter.copy(progress = null))
                    }
                    MenuOption("Caught up", filter.progress == "caught_up") {
                        onApply(filter.copy(progress = "caught_up"))
                    }
                    MenuOption("Not caught up", filter.progress == "not_caught_up") {
                        onApply(filter.copy(progress = "not_caught_up"))
                    }
                }

                HorizontalDivider()
                MenuLabel("Collection")
                MenuOption("Any", filter.collection == null) {
                    onApply(filter.copy(collection = null))
                }
                MenuOption("Collected", filter.collection == "collected") {
                    onApply(filter.copy(collection = "collected"))
                }
                MenuOption("Not collected", filter.collection == "not_collected") {
                    onApply(filter.copy(collection = "not_collected"))
                }
            } else {
                MenuLabel("Sort by")
                MenuOption("Default", filter.sort == null) {
                    onApply(filter.copy(sort = null))
                }
                SORT_OPTIONS.forEach { (value, label) ->
                    MenuOption(label, filter.sort == value) {
                        onApply(filter.copy(sort = value))
                    }
                }
                MenuOption(
                    // Unset means the server's own default (ascending for most
                    // sorts), so the label must not claim a direction it is not.
                    text = when (filter.direction) {
                        "asc" -> "Ascending"
                        "desc" -> "Descending"
                        else -> "Direction (default)"
                    },
                    selected = false,
                ) {
                    onApply(filter.copy(direction = if (filter.direction == "desc") "asc" else "desc"))
                }
            }

            if (filter.isActive) {
                HorizontalDivider()
                DropdownMenuItem(
                    text = { Text("Clear filters") },
                    onClick = { open = false; onApply(BrowseFilter()) },
                )
            }
        }
    }

    if (showRatingDialog) {
        RatingRangeDialog(
            initialMin = filter.ratingMin,
            initialMax = filter.ratingMax,
            onDismiss = { showRatingDialog = false },
            onClear = {
                showRatingDialog = false
                onApply(filter.copy(rating = null, ratingMin = null, ratingMax = null))
            },
            onApply = { min, max ->
                showRatingDialog = false
                onApply(filter.copy(rating = null, ratingMin = min, ratingMax = max))
            },
        )
    }
}

private fun hasCustomRating(filter: BrowseFilter): Boolean =
    filter.rating == null &&
        (
            filter.ratingMax != null ||
                (filter.ratingMin != null && filter.ratingMin != 8.0 && filter.ratingMin != 5.0)
            )

private fun customRatingLabel(filter: BrowseFilter): String {
    if (!hasCustomRating(filter)) return "Custom rating\u2026"

    val min = filter.ratingMin
    val max = filter.ratingMax
    return when {
        min != null && max != null && min == max ->
            "Exactly ${formatRatingValue(min)}"
        min != null && max != null ->
            "${formatRatingValue(min)}\u2013${formatRatingValue(max)}"
        min != null -> "${formatRatingValue(min)} or higher"
        max != null -> "${formatRatingValue(max)} or lower"
        else -> "Custom rating\u2026"
    }
}

private fun formatRatingValue(value: Double): String =
    if (value % 1.0 == 0.0) {
        value.toInt().toString()
    } else {
        String.format(java.util.Locale.US, "%.1f", value)
    }

@Composable
private fun RatingRangeDialog(
    initialMin: Double?,
    initialMax: Double?,
    onDismiss: () -> Unit,
    onClear: () -> Unit,
    onApply: (Double?, Double?) -> Unit,
) {
    var minText by remember(initialMin) {
        mutableStateOf(initialMin?.let { formatRatingValue(it) }.orEmpty())
    }
    var maxText by remember(initialMax) {
        mutableStateOf(initialMax?.let { formatRatingValue(it) }.orEmpty())
    }

    val min = minText.trim().takeIf { it.isNotEmpty() }?.toDoubleOrNull()
    val max = maxText.trim().takeIf { it.isNotEmpty() }?.toDoubleOrNull()
    val minInvalid = minText.isNotBlank() && (min == null || min !in 0.0..10.0)
    val maxInvalid = maxText.isNotBlank() && (max == null || max !in 0.0..10.0)
    val rangeInvalid = min != null && max != null && min > max
    val valid = !minInvalid && !maxInvalid && !rangeInvalid

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Custom rating") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Matches your own scores. Leave a field empty for no bound; " +
                        "use the same value in both for an exact rating.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = minText,
                    onValueChange = { minText = it },
                    label = { Text("Minimum") },
                    placeholder = { Text("0") },
                    singleLine = true,
                    isError = minInvalid || rangeInvalid,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = maxText,
                    onValueChange = { maxText = it },
                    label = { Text("Maximum") },
                    placeholder = { Text("10") },
                    singleLine = true,
                    isError = maxInvalid || rangeInvalid,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (minInvalid || maxInvalid) {
                    Text(
                        text = "Enter a rating from 0 to 10.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                } else if (rangeInvalid) {
                    Text(
                        text = "The minimum cannot be above the maximum.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onApply(min, max) },
                enabled = valid,
            ) {
                Text("Apply")
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onClear) { Text("Clear") }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}

/** One pane switch inside the filter dropdown. */
@Composable
private fun RowScope.PaneTab(text: String, selected: Boolean, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .weight(1f)
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
        Spacer(Modifier.height(6.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(
                    color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                    shape = RoundedCornerShape(2.dp),
                ),
        )
    }
}

@Composable
private fun MenuLabel(text: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, top = 10.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun MenuOption(text: String, selected: Boolean, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(text, style = MaterialTheme.typography.bodyMedium) },
        trailingIcon = {
            if (selected) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
            }
        },
        onClick = onClick,
    )
}
