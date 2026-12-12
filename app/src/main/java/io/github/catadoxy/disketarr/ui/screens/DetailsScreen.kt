package io.github.catadoxy.disketarr.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.RadioButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Slider
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.graphics.Brush
import io.github.catadoxy.disketarr.data.model.SeasonSummary
import io.github.catadoxy.disketarr.ui.components.SwipeableTabPager
import io.github.catadoxy.disketarr.ui.components.UnderlineTabRow
import io.github.catadoxy.disketarr.ui.components.mediaTypeLabel
import io.github.catadoxy.disketarr.viewmodel.isShowMediaType
import io.github.catadoxy.disketarr.viewmodel.nextEpisode
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import io.github.catadoxy.disketarr.data.model.CastMember
import io.github.catadoxy.disketarr.data.model.CrewMember
import io.github.catadoxy.disketarr.data.model.LinkedStudio
import io.github.catadoxy.disketarr.data.model.MediaDetail
import io.github.catadoxy.disketarr.data.model.MediaStatus
import io.github.catadoxy.disketarr.data.model.RewatchState
import io.github.catadoxy.disketarr.data.model.SeasonEpisode
import io.github.catadoxy.disketarr.data.model.isSafeToUntrack
import io.github.catadoxy.disketarr.viewmodel.DetailsUiState
import io.github.catadoxy.disketarr.viewmodel.DetailsViewModel
import io.github.catadoxy.disketarr.viewmodel.RatingPrompt
import io.github.catadoxy.disketarr.viewmodel.AppearsOnState

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale

private fun formatRatingValue(value: Double): String {
    return if (value % 1.0 == 0.0) {
        value.toInt().toString()
    } else {
        String.format(Locale.US, "%.1f", value)
    }
}

private fun sourceLabel(source: String?): String {
    return when (source?.lowercase()) {
        "tmdb" -> "TMDB"
        "mal", "myanimelist" -> "MAL"
        "igdb" -> "IGDB"
        "jellyfin" -> "Jellyfin"
        "trakt" -> "Trakt"
        "imdb" -> "IMDb"
        "anilist" -> "AniList"
        else -> source?.uppercase()?.take(4) ?: "SCORE"
    }
}

@Composable
private fun sourceAccent(source: String?): Color {
    return when (source?.lowercase()) {
        "tmdb" -> Color(0xFF22D3EE) // cyan
        "mal", "myanimelist" -> Color(0xFF818CF8) // indigo
        "igdb" -> Color(0xFFF472B6) // pink
        "trakt" -> Color(0xFFFB7185) // rose
        "imdb" -> Color(0xFFFBBF24) // amber
        "anilist" -> Color(0xFF60A5FA) // blue
        else -> MaterialTheme.colorScheme.primary
    }
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailsScreen(
    source: String,
    mediaType: String,
    mediaId: String,
    /**
     * The Floppy library this title is shown from. A title can be tracked in
     * the TV and in the Anime library at once, each with its own status and
     * progress, so the screen has to say which copy it means.
     */
    library: String = "",
    /**
     * The season a list row pointed at, when this is a season entry. The
     * screen still shows the parent show, but list changes target that season.
     */
    seasonNumber: Int? = null,
    onBack: () -> Unit = {},
    onOpenList: (Int) -> Unit = {},
    onOpenPerson: (source: String, personId: String) -> Unit = { _, _ -> },
    onOpenStudio: (source: String, studioId: String) -> Unit = { _, _ -> },
    onOpenGenre: (String) -> Unit = {},
) {
    val viewModel: DetailsViewModel = hiltViewModel()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val actionMessage by viewModel.actionMessage.collectAsStateWithLifecycle()
    val listPicker by viewModel.listPicker.collectAsStateWithLifecycle()
    val appearsOn by viewModel.appearsOn.collectAsStateWithLifecycle()
    val historyBusy by viewModel.historyBusy.collectAsStateWithLifecycle()
    val ratingPrompt by viewModel.ratingPrompt.collectAsStateWithLifecycle()
    val lastActionMessage = actionMessage

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.refreshAppearsOn()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(source, mediaType, mediaId, library) {
        viewModel.load(source, mediaType, mediaId, library)
    }

    var selectedTab by remember(mediaType, source, mediaId) { mutableIntStateOf(0) }

    when (val state = uiState) {
        is DetailsUiState.Loading -> {
            Column(modifier = Modifier.fillMaxSize()) {
                DetailsTopBar(title = "", showTitle = false, onBack = onBack)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("Loading\u2026", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        is DetailsUiState.Error -> {
            Column(modifier = Modifier.fillMaxSize()) {
                DetailsTopBar(title = "", showTitle = false, onBack = onBack)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(state.message, color = MaterialTheme.colorScheme.error)
                }
            }
        }
        is DetailsUiState.Success -> {
            val detail = state.detail
            var showLists by remember(detail.id, detail.mediaId, seasonNumber) { mutableStateOf(false) }
            var showAppearsOn by remember(detail.id, detail.mediaId, seasonNumber) {
                mutableStateOf(false)
            }
            LaunchedEffect(detail.id, detail.mediaId, seasonNumber) {
                viewModel.loadAppearsOn(detail, seasonNumber)
            }
            val hasEpisodes = state.seasons.isNotEmpty()
            val nextEpisode = state.nextEpisode
            val historyEntries = remember(detail.consumptions) {
                detail.consumptions.orEmpty().sortedByDescending {
                    it.created ?: it.progressedAt ?: ""
                }
            }
            val hasHistory = historyEntries.isNotEmpty() &&
                seasonNumber == null &&
                (
                    detail.mediaType.equals("movie", ignoreCase = true) ||
                        isShowMediaType(detail.mediaType)
                    )
            val tabs = buildList {
                add("Overview")
                if (hasEpisodes) add("Episodes")
                if (hasHistory) add("History")
            }
            val activeTab = tabs[selectedTab.coerceIn(0, tabs.lastIndex)]
            val overviewScrollState = rememberScrollState()
            val episodesScrollState = rememberScrollState()
            val historyScrollState = rememberScrollState()
            val overviewScrolled by remember {
                derivedStateOf { overviewScrollState.value > 360 }
            }
            val showTopTitle = activeTab != "Overview" || overviewScrolled

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background),
            ) {
                DetailsTopBar(
                    title = detail.title ?: "Details",
                    showTitle = showTopTitle,
                    onBack = onBack,
                )
                UnderlineTabRow(
                    tabs = tabs,
                    selectedIndex = tabs.indexOf(activeTab),
                    onSelect = { selectedTab = it },
                )

                PullToRefreshBox(
                    isRefreshing = false,
                    onRefresh = { viewModel.reload(source, mediaType, mediaId) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                ) {
                    SwipeableTabPager(
                        pageCount = tabs.size,
                        selectedIndex = tabs.indexOf(activeTab).coerceAtLeast(0),
                        onPageSelected = { selectedTab = it },
                        modifier = Modifier.fillMaxSize(),
                    ) { page ->
                        val isOverview = tabs[page] == "Overview"
                        val pageScrollState = when (tabs[page]) {
                            "Overview" -> overviewScrollState
                            "Episodes" -> episodesScrollState
                            else -> historyScrollState
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(pageScrollState)
                                .padding(top = if (isOverview) 0.dp else 20.dp, bottom = 20.dp),
                            verticalArrangement = if (isOverview) {
                                Arrangement.Top
                            } else {
                                Arrangement.spacedBy(20.dp)
                            },
                        ) {
                            when (tabs[page]) {
                                "Overview" -> {
                                    OverviewTab(
                                        detail = detail,
                                        viewModel = viewModel,
                                        nextEpisode = nextEpisode,
                                        nextIsRewatch = state.seasonRewatch?.actionable == true,
                                        showRewatch = state.showRewatch,
                                        rewatchBusy = state.rewatchBusy,
                                        remaining = state.seasons
                                            .firstOrNull { it.seasonNumber == state.selectedSeason }
                                            ?.episodesLeft,
                                        actionMessage = lastActionMessage,
                                        appearsOn = appearsOn,
                                        onSetWatched = {
                                            viewModel.markNextEpisodeWatched(mediaType, source, mediaId)
                                        },
                                        onStartShowRewatch = { since ->
                                            viewModel.startRewatch(mediaType, source, mediaId, sinceDate = since)
                                        },
                                        onStopShowRewatch = {
                                            viewModel.stopRewatch(mediaType, source, mediaId)
                                        },
                                        onCancelShowRewatch = {
                                            viewModel.cancelRewatch(mediaType, source, mediaId)
                                        },
                                        onOpenLists = {
                                            viewModel.openLists(detail, seasonNumber)
                                            showLists = true
                                        },
                                        onOpenAppearsOn = { showAppearsOn = true },
                                        onOpenPerson = onOpenPerson,
                                        onOpenStudio = onOpenStudio,
                                        onOpenGenre = onOpenGenre,
                                    )
                                }

                                "History" -> {
                                    DetailsHistoryTab(
                                        entries = historyEntries,
                                        actionMessage = lastActionMessage,
                                        busy = historyBusy,
                                        canLogAnotherWatch = detail.mediaType.equals(
                                            "movie",
                                            ignoreCase = true,
                                        ),
                                        onLogAnotherWatch = {
                                            viewModel.logAnotherWatch(detail)
                                        },
                                        onSaveEntry = { entry, update ->
                                            viewModel.updateHistoryEntry(detail, entry, update)
                                        },
                                        onDeleteEntry = { entry ->
                                            viewModel.deleteHistoryEntry(detail, entry)
                                        },
                                    )
                                }

                                "Episodes" -> state.seasons.forEach { summary ->
                                    SeasonSection(
                                        summary = summary,
                                        selectedSeason = state.selectedSeason,
                                        episodes = if (summary.seasonNumber == state.selectedSeason) {
                                            state.episodes
                                        } else {
                                            emptyList()
                                        },
                                        loading = state.loadingEpisodes && summary.seasonNumber == state.selectedSeason,
                                        rewatch = if (summary.seasonNumber == state.selectedSeason) {
                                            state.seasonRewatch
                                        } else {
                                            null
                                        },
                                        rewatchBusy = state.rewatchBusy,
                                        onSelect = {
                                            viewModel.toggleSeason(mediaType, source, mediaId, summary.seasonNumber)
                                        },
                                        onToggleEpisode = { episode ->
                                            viewModel.toggleEpisodeWatched(mediaType, source, mediaId, episode)
                                        },
                                        onStartRewatch = { since ->
                                            viewModel.startRewatch(
                                                mediaType, source, mediaId,
                                                seasonNumber = summary.seasonNumber,
                                                sinceDate = since,
                                            )
                                        },
                                        onStopRewatch = {
                                            viewModel.stopRewatch(
                                                mediaType, source, mediaId,
                                                seasonNumber = summary.seasonNumber,
                                            )
                                        },
                                        onCancelRewatch = {
                                            viewModel.cancelRewatch(
                                                mediaType, source, mediaId,
                                                seasonNumber = summary.seasonNumber,
                                            )
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            ratingPrompt?.let { prompt ->
                RatingPromptDialog(
                    prompt = prompt,
                    onConfirm = { score, notes -> viewModel.confirmRatingPrompt(score, notes) },
                    onSkip = { viewModel.skipRatingPrompt() },
                    onDismiss = { viewModel.cancelRatingPrompt() },
                )
            }

            if (showLists) {
                ListPickerSheet(
                    state = listPicker,
                    onDismiss = {
                        showLists = false
                        viewModel.clearListPickerMessage()
                        viewModel.refreshAppearsOn()
                    },
                    onToggle = { list, checked ->
                        viewModel.toggleListMembership(detail, list, checked, seasonNumber)
                    },
                    onCreate = { name, description, visibility, allowRecommendations, tags ->
                        viewModel.createListAndAdd(
                            detail = detail,
                            name = name,
                            description = description,
                            visibility = visibility,
                            allowRecommendations = allowRecommendations,
                            tags = tags,
                            seasonNumber = seasonNumber,
                        )
                    },
                    onRetry = viewModel::loadLists,
                )
            }

            if (showAppearsOn) {
                AppearsOnSheet(
                    state = appearsOn,
                    onDismiss = { showAppearsOn = false },
                    onOpenList = { listId ->
                        showAppearsOn = false
                        onOpenList(listId)
                    },
                    onRetry = {
                        viewModel.loadAppearsOn(detail, seasonNumber, force = true)
                    },
                )
            }
        }
    }
}

@Composable
private fun DetailsTopBar(
    title: String,
    showTitle: Boolean,
    onBack: () -> Unit,
) {
    val background by animateColorAsState(
        targetValue = if (showTitle) {
            MaterialTheme.colorScheme.surface
        } else {
            Color.Transparent
        },
        label = "detailsTopBarBackground",
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(background)
            .padding(start = 4.dp, end = 8.dp, top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Back",
            )
        }
        AnimatedVisibility(
            visible = showTitle,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 4.dp),
            )
        }
    }
}

/**
 * The whole Overview tab: one hero, one title, one ratings block, then the
 * actions, synopsis and credits that used to live in a second tab. Keeping all
 * of it in one scroll column lets the backdrop scroll away instead of sitting
 * behind fixed metadata.
 */
@Composable
private fun OverviewTab(
    detail: MediaDetail,
    viewModel: DetailsViewModel,
    nextEpisode: SeasonEpisode?,
    nextIsRewatch: Boolean,
    showRewatch: RewatchState?,
    rewatchBusy: Boolean,
    remaining: Int?,
    actionMessage: String?,
    appearsOn: AppearsOnState,
    onSetWatched: () -> Unit,
    onStartShowRewatch: (String?) -> Unit,
    onStopShowRewatch: () -> Unit,
    onCancelShowRewatch: () -> Unit,
    onOpenLists: () -> Unit,
    onOpenAppearsOn: () -> Unit,
    onOpenPerson: (source: String, personId: String) -> Unit,
    onOpenStudio: (source: String, studioId: String) -> Unit,
    onOpenGenre: (String) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        BackdropHeader(detail)

        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Poster(detail)
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    TitleBlock(detail)
                    if (isShowMediaType(detail.mediaType)) {
                        SeriesReminderAction(detail = detail, viewModel = viewModel)
                        // The whole-show pass sits with the other title actions,
                        // under Remind me. Offered only once the show is
                        // Completed (Floppy's own gate; lifetime 100% also
                        // covers a show still reading In Progress after a
                        // season-level pass ended). While a run is open the
                        // block shows its progress instead.
                        RewatchSection(
                            scopeLabel = "this show",
                            state = showRewatch,
                            busy = rewatchBusy,
                            canStart = detail.consumptions?.firstOrNull()?.status == MediaStatus.COMPLETED ||
                                showRewatch?.lifetime?.percent == 100,
                            onStart = onStartShowRewatch,
                            onStop = onStopShowRewatch,
                            onCancel = onCancelShowRewatch,
                            compact = true,
                        )
                    }
                    TitleStatusActions(detail = detail, viewModel = viewModel)
                }
            }

            TitleFacts(detail)

            RatingsSection(detail = detail, viewModel = viewModel)

            if (nextEpisode != null) {
                NextEpisodeBlock(
                    detail = detail,
                    episode = nextEpisode,
                    remaining = remaining,
                    rewatching = nextIsRewatch,
                    onSetWatched = onSetWatched,
                )
            }

            ActionMessage(actionMessage)

            ListActions(
                appearsOn = appearsOn,
                onOpenLists = onOpenLists,
                onOpenAppearsOn = onOpenAppearsOn,
            )

            SynopsisBlock(detail.synopsis)

            if (!detail.genres.isNullOrEmpty()) {
                GenreSection(genres = detail.genres, onOpenGenre = onOpenGenre)
            }

            if (!detail.studiosLinked.isNullOrEmpty()) {
                ProductionSection(
                    studios = detail.studiosLinked,
                    onOpenStudio = onOpenStudio,
                )
            }

            if (!detail.cast.isNullOrEmpty()) {
                CastSection(detail.cast) { personId ->
                    onOpenPerson(detail.source.orEmpty(), personId)
                }
            }

            val crew = (detail.crew.orEmpty() + detail.details?.crew.orEmpty())
                .filter { !it.name.isNullOrBlank() }
                .distinctBy { Triple(it.personId, it.department, it.job) }
            if (crew.isNotEmpty()) {
                CrewSection(crew) { personId ->
                    onOpenPerson(detail.source.orEmpty(), personId)
                }
            }
        }
    }
}

@Composable
private fun SeriesReminderAction(detail: MediaDetail, viewModel: DetailsViewModel) {
    var enabled by remember(detail.id, detail.mediaId) {
        mutableStateOf(viewModel.isSeriesReminderEnabled(detail))
    }
    // Same chip as Watched/Track so the title actions share one size and shape.
    StatusChip(
        label = if (enabled) "Reminders On" else "Remind me",
        icon = if (enabled) {
            Icons.Default.Notifications
        } else {
            Icons.Outlined.NotificationsNone
        },
        containerColor = if (enabled) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        },
        contentColor = if (enabled) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        descriptor = "Toggle series reminders",
        onClick = {
            viewModel.toggleSeriesReminder(detail)
            enabled = !enabled
        },
    )
}

@Composable
private fun TitleStatusActions(detail: MediaDetail, viewModel: DetailsViewModel) {
    val tracked = !detail.consumptions.isNullOrEmpty()
    val watched = detail.isWatchedTitle()
    var showTrackDialog by remember(detail.id, detail.mediaId) { mutableStateOf(false) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (watched) {
            StatusChip(
                label = "Watched",
                icon = Icons.Default.CheckCircle,
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
        if (!tracked) {
            StatusChip(
                label = "Track",
                icon = Icons.Default.Check,
                descriptor = "Track this title",
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                onClick = { showTrackDialog = true },
            )
        } else if (detail.isSafeToUntrack()) {
            StatusChip(
                label = "Untrack",
                icon = Icons.Default.Delete,
                descriptor = "Untrack this title",
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                onClick = { viewModel.untrack(detail) },
            )
        }
    }

    if (showTrackDialog) {
        AlertDialog(
            onDismissRequest = { showTrackDialog = false },
            title = { Text("Track this title") },
            text = { Text("How do you want to track it?") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.markWatched(detail)
                    showTrackDialog = false
                }) { Text("Mark watched") }
            },
            dismissButton = {
                TextButton(onClick = {
                    viewModel.addToTracker(detail)
                    showTrackDialog = false
                }) { Text("Add as planned") }
            },
        )
    }
}

@Composable
private fun StatusChip(
    label: String,
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    descriptor: String? = null,
    onClick: (() -> Unit)? = null,
) {
    Box(
        modifier = Modifier
            .height(56.dp)
            .clip(RoundedCornerShape(50))
            .then(
                if (onClick != null) {
                    Modifier.clickable(onClickLabel = descriptor, onClick = onClick)
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(50),
            color = containerColor,
            contentColor = contentColor,
            modifier = Modifier.height(48.dp),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
        }
    }
}

private fun MediaDetail.isWatchedTitle(): Boolean =
    consumptions.orEmpty().any { it.status == MediaStatus.COMPLETED }

/** The compact facts that are not part of the poster/title block. */
@Composable
private fun TitleFacts(detail: MediaDetail) {
    val details = detail.details
    val facts = buildList {
        details?.status?.takeIf { it.isNotBlank() }?.let(::add)
        details?.runtime?.toString()?.takeIf { it.isNotBlank() }?.let(::add)
        val seasons = details?.seasons?.takeIf { it > 0 }
        val episodes = details?.episodes?.takeIf { it > 0 }
        if (seasons != null || episodes != null) {
            add(
                listOfNotNull(
                    seasons?.let { "$it ${if (it == 1) "season" else "seasons"}" },
                    episodes?.let { "$it ${if (it == 1) "episode" else "episodes"}" },
                ).joinToString(" \u00b7 "),
            )
        }
    }
    val directors = directorNames(detail)
    val directorSummary = when {
        directors.isEmpty() -> null
        directors.size <= 2 -> directors.joinToString(", ")
        else -> directors.take(2).joinToString(", ") + " +${directors.size - 2} more"
    }
    val userStatus = detail.consumptions?.firstOrNull()?.status?.let(::statusLabel)
    if (facts.isEmpty() && directorSummary == null && userStatus == null) return

    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        if (facts.isNotEmpty()) {
            Text(
                text = facts.joinToString(" \u00b7 "),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (directorSummary != null) {
            Text(
                text = "Directed by $directorSummary",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (userStatus != null) {
            Text(
                text = "In your library: $userStatus",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.secondary,
            )
        }
    }
}

internal data class DetailRating(
    val label: String,
    val score: Double,
    val count: Int?,
    val source: String?,
)

/**
 * The source score and IMDb score only. [MediaDetail.score] is the score from
 * the title's source (TMDB, MAL, ...), not a separate Floppy community score,
 * so it must not be rendered twice under two names.
 */
internal fun detailRatings(detail: MediaDetail): List<DetailRating> {
    val source = detail.source?.lowercase(Locale.US)
    return buildList {
        detail.score?.let { score ->
            add(
                DetailRating(
                    label = sourceLabel(detail.source),
                    score = score,
                    count = detail.scoreCount,
                    source = detail.source,
                ),
            )
        }
        if (source != "imdb") {
            detail.imdbRating?.let { score ->
                add(
                    DetailRating(
                        label = "IMDb",
                        score = score,
                        count = detail.imdbRatingCount,
                        source = "imdb",
                    ),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RatingsSection(detail: MediaDetail, viewModel: DetailsViewModel) {
    val ratings = remember(
        detail.id,
        detail.mediaId,
        detail.source,
        detail.score,
        detail.scoreCount,
        detail.imdbRating,
        detail.imdbRatingCount,
    ) {
        detailRatings(detail)
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Ratings",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (ratings.isEmpty()) {
                PersonalRating(
                    detail = detail,
                    viewModel = viewModel,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        ratings.forEach { rating ->
                            RatingValue(rating)
                        }
                    }
                    VerticalDivider(
                        modifier = Modifier.fillMaxHeight(),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )
                    PersonalRating(
                        detail = detail,
                        viewModel = viewModel,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun RatingValue(rating: DetailRating) {
    val accent = sourceAccent(rating.source)
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = rating.label,
            style = MaterialTheme.typography.labelSmall,
            color = accent,
        )
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = "${formatRatingValue(rating.score)}/10",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            rating.count?.let { count ->
                Text(
                    text = "  ${formatVotes(count)} votes",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun PersonalRating(
    detail: MediaDetail,
    viewModel: DetailsViewModel,
    modifier: Modifier = Modifier,
) {
    // Only the user's own score belongs here. `detail.score` is the source score
    // and using it as the starting point made an unrated title look rated.
    val userScore = detail.consumptions?.firstOrNull()?.score
    var selectedScore by remember(detail.id, detail.mediaId, userScore) {
        mutableFloatStateOf((userScore ?: 0.0).coerceIn(0.0, 10.0).toFloat())
    }
    var hasScore by remember(detail.id, detail.mediaId, userScore) {
        mutableStateOf(userScore != null)
    }
    var ratingExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .clickable { ratingExpanded = !ratingExpanded }
                .padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Your rating",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = if (hasScore) {
                        "${formatRatingValue(selectedScore.toDouble())}/10"
                    } else {
                        "Not rated"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            TextButton(
                onClick = { ratingExpanded = !ratingExpanded },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.Star,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(2.dp))
                Text(
                    text = when {
                        ratingExpanded -> "Close"
                        hasScore -> "Edit"
                        else -> "Rate"
                    },
                )
            }
        }

        if (ratingExpanded) {
            Text(
                text = if (hasScore) {
                    "${formatRatingValue(selectedScore.toDouble())} / 10"
                } else {
                    "Not rated"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Slider(
                value = selectedScore,
                onValueChange = {
                    selectedScore = it
                    hasScore = true
                },
                valueRange = 0f..10f,
                steps = 19,
                onValueChangeFinished = {
                    viewModel.rate(detail, selectedScore.toDouble())
                    ratingExpanded = false
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/**
 * The optional rating(/notes) ask shown after marking watched when the
 * preference is on (issue #34). Episodes get the rating only: Floppy's
 * episode-watch endpoint takes a score but no notes. The Skip button marks
 * watched plain (as if the preference were off); dismissing the dialog
 * (back/scrim) cancels the mark entirely.
 */
@Composable
private fun RatingPromptDialog(
    prompt: RatingPrompt,
    onConfirm: (score: Double?, notes: String?) -> Unit,
    onSkip: () -> Unit,
    onDismiss: () -> Unit,
) {
    var score by remember(prompt) { mutableStateOf<Float?>(null) }
    var notes by remember(prompt) { mutableStateOf("") }
    val showNotes = prompt is RatingPrompt.Title

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                when (prompt) {
                    is RatingPrompt.Title -> "Rate this title"
                    is RatingPrompt.EpisodeMark -> "Rate this episode"
                }
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (showNotes) {
                        "Add a rating and notes while you mark it watched."
                    } else {
                        "Add a rating while you mark it watched."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Star,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = score?.let { "${formatRatingValue(it.toDouble())} / 10" } ?: "Not rated",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    if (score != null) {
                        TextButton(onClick = { score = null }) { Text("Clear") }
                    }
                }
                Slider(
                    value = score ?: 0f,
                    onValueChange = { score = it },
                    valueRange = 0f..10f,
                    steps = 19,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (showNotes) {
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Notes (optional)") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2,
                        maxLines = 4,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(score?.toDouble(), notes) }) {
                Text("Mark watched")
            }
        },
        dismissButton = {
            TextButton(onClick = onSkip) { Text("Skip") }
        },
    )
}

@Composable
private fun NextEpisodeBlock(
    detail: MediaDetail,
    episode: SeasonEpisode,
    remaining: Int?,
    onSetWatched: () -> Unit,
    rewatching: Boolean = false,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = buildString {
                append(if (rewatching) "Next rewatch episode" else "Next to watch")
                remaining?.takeIf { it > 0 }?.let { append(" \u00b7 $it remaining") }
            },
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
        )
        NextEpisodeCard(episode = episode, fallbackImage = detail.image)
        Button(
            onClick = onSetWatched,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
            Text("  Set watched")
        }
    }
}

/**
 * The rewatch pass controls for one scope (the whole show on the Overview tab,
 * one season in the Episodes tab). Renders nothing until Floppy reports a run
 * state, so older servers simply never show it. An explicit pass ends with
 * "End rewatch"; a run Floppy only inferred from repeat plays is dismissed
 * with "Cancel rewatch" - neither deletes a play.
 */
@Composable
private fun RewatchSection(
    scopeLabel: String,
    state: RewatchState?,
    busy: Boolean,
    canStart: Boolean,
    onStart: (sinceDate: String?) -> Unit,
    onStop: () -> Unit,
    onCancel: () -> Unit,
    /** Narrow title-column placement: the progress text yields instead of wrapping. */
    compact: Boolean = false,
) {
    if (state == null) return

    var showStartDialog by remember(state.active, state.kind) { mutableStateOf(false) }
    var showStopDialog by remember { mutableStateOf(false) }
    var showCancelDialog by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when {
            state.actionable -> {
                val progress = state.rewatch
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    StatusChip(
                        label = "Rewatching",
                        icon = Icons.Default.Replay,
                        containerColor = if (state.isExplicit) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                        contentColor = if (state.isExplicit) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                    Text(
                        text = rewatchProgressText(progress)
                            ?: if (state.isInferred) "Replay detected" else "",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = if (compact) Modifier.weight(1f) else Modifier,
                    )
                }
                progress?.percent?.let { percent ->
                    LinearProgressIndicator(
                        progress = { (percent / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (state.isExplicit) {
                    StatusChip(
                        label = "End rewatch",
                        icon = Icons.Default.Check,
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        descriptor = "End rewatch",
                        onClick = if (busy) null else ({ showStopDialog = true }),
                    )
                } else {
                    StatusChip(
                        label = "Cancel rewatch",
                        icon = Icons.Default.Close,
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        descriptor = "Cancel rewatch",
                        onClick = if (busy) null else ({ showCancelDialog = true }),
                    )
                }
            }

            state.isFinished -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    StatusChip(
                        label = "Rewatched",
                        icon = Icons.Default.CheckCircle,
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                    Text(
                        text = rewatchProgressText(state.rewatch).orEmpty(),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = if (compact) Modifier.weight(1f) else Modifier,
                    )
                }
            }

            canStart -> {
                StatusChip(
                    label = "Start rewatch",
                    icon = Icons.Default.Replay,
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    descriptor = "Start rewatch",
                    onClick = if (busy) null else ({ showStartDialog = true }),
                )
            }
        }
    }

    if (showStartDialog) {
        StartRewatchDialog(
            scopeLabel = scopeLabel,
            onDismiss = { showStartDialog = false },
            onConfirm = { since ->
                showStartDialog = false
                onStart(since)
            },
        )
    }

    if (showStopDialog) {
        AlertDialog(
            onDismissRequest = { showStopDialog = false },
            title = { Text("End rewatch?") },
            text = {
                Text(
                    "The pass ends and $scopeLabel returns to Completed. " +
                        "Every play stays in your history."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showStopDialog = false
                    onStop()
                }) { Text("End rewatch") }
            },
            dismissButton = {
                TextButton(onClick = { showStopDialog = false }) { Text("Keep rewatching") }
            },
        )
    }

    if (showCancelDialog) {
        AlertDialog(
            onDismissRequest = { showCancelDialog = false },
            title = { Text("Cancel this rewatch run?") },
            text = {
                Text(
                    "Floppy stops showing this replay of $scopeLabel. " +
                        "Every play stays in your history."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showCancelDialog = false
                    onCancel()
                }) { Text("Cancel rewatch") }
            },
            dismissButton = {
                TextButton(onClick = { showCancelDialog = false }) { Text("Keep it") }
            },
        )
    }
}

/** "3/10 · 30%" for a pass progress triple, or null when nothing is countable. */
private fun rewatchProgressText(progress: io.github.catadoxy.disketarr.data.model.RewatchProgress?): String? {
    if (progress == null) return null
    val count = progress.watched?.let { w ->
        progress.total?.let { t -> "$w/$t" } ?: w.toString()
    }
    val percent = progress.percent?.let { "$it%" }
    return listOfNotNull(count, percent).joinToString(" \u00b7 ").takeIf { it.isNotBlank() }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StartRewatchDialog(
    scopeLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (sinceDate: String?) -> Unit,
) {
    var sinceMode by remember { mutableStateOf(false) }
    var pickedDate by remember { mutableStateOf<LocalDate?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Start rewatch") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "Start a new pass over $scopeLabel. Episodes you mark watched " +
                        "count towards the pass; earlier plays stay in your history."
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable { sinceMode = false },
                ) {
                    RadioButton(selected = !sinceMode, onClick = { sinceMode = false })
                    Text("Start now")
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable { sinceMode = true },
                ) {
                    RadioButton(selected = sinceMode, onClick = { sinceMode = true })
                    Text("Start on a date\u2026")
                }
                if (sinceMode) {
                    OutlinedButton(
                        onClick = { showDatePicker = true },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text(
                            pickedDate?.let { picked ->
                                picked.format(
                                    java.time.format.DateTimeFormatter
                                        .ofPattern("d MMM yyyy", Locale.getDefault())
                                )
                            } ?: "Pick a date"
                        )
                    }
                    Text(
                        "Plays already logged from that date count towards the pass.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !sinceMode || pickedDate != null,
                onClick = { onConfirm(if (sinceMode) pickedDate?.toString() else null) },
            ) { Text("Start rewatch") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis =
                (pickedDate ?: LocalDate.now()).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickedDate = datePickerState.selectedDateMillis?.let { millis ->
                        Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                    }
                    showDatePicker = false
                }) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }
}

@Composable
private fun ListActions(
    appearsOn: AppearsOnState,
    onOpenLists: () -> Unit,
    onOpenAppearsOn: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OutlinedButton(
            onClick = onOpenLists,
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(12.dp),
        ) {
            Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = null)
            Spacer(Modifier.width(4.dp))
            Text("Manage lists", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }

        if (appearsOn.lists.isNotEmpty() || appearsOn.error != null) {
            OutlinedButton(
                onClick = onOpenAppearsOn,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
            ) {
                Icon(Icons.AutoMirrored.Filled.List, contentDescription = null)
                Spacer(Modifier.width(4.dp))
                Text(
                    text = if (appearsOn.lists.isEmpty()) {
                        "Appears on"
                    } else {
                        "Appears on (${appearsOn.lists.size})"
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Wide backdrop artwork, faded into the page background. */
@Composable
private fun BackdropHeader(detail: MediaDetail) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(200.dp),
    ) {
        AsyncImage(
            model = detail.backdrop ?: detail.image,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surfaceVariant),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, MaterialTheme.colorScheme.background),
                    ),
                ),
        )
    }
}

@Composable
private fun NextEpisodeCard(episode: SeasonEpisode, fallbackImage: String?) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            AsyncImage(
                model = fallbackImage,
                contentDescription = episode.title ?: episode.code,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(150.dp),
            )
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = episode.title ?: episode.code,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = listOfNotNull(
                        "Season ${episode.seasonNumber ?: 1} Episode ${episode.episodeNumber}",
                        formatIsoDate(episode.airDate),
                    ).joinToString(" \u00b7 "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private fun formatVotes(count: Int): String =
    String.format(Locale.US, "%,d", count)

internal fun directorNames(detail: MediaDetail): List<String> =
    (detail.crew.orEmpty() + detail.details?.crew.orEmpty())
        .filter { member ->
            val job = member.job.orEmpty()
            job.equals("Director", ignoreCase = true) ||
                job.equals("Series Director", ignoreCase = true)
        }
        .mapNotNull { it.name?.takeIf(String::isNotBlank) }
        .distinct()


@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppearsOnSheet(
    state: AppearsOnState,
    onDismiss: () -> Unit,
    onOpenList: (Int) -> Unit,
    onRetry: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Appears on",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1f),
                )
                if (state.lists.isNotEmpty()) {
                    Text(
                        text = state.lists.size.toString(),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (state.loading && state.lists.isEmpty()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(vertical = 24.dp),
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                    )
                    Text(
                        text = "Loading lists\u2026",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            state.error?.let { message ->
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
                TextButton(onClick = onRetry) { Text("Retry") }
            }

            if (!state.loading && state.error == null && state.lists.isEmpty()) {
                Text(
                    text = "This title is not on any lists yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 16.dp),
                )
            }

            if (state.lists.isNotEmpty()) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 520.dp),
                    contentPadding = PaddingValues(bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(state.lists, key = { it.id }) { list ->
                        ListCard(
                            list = list,
                            onClick = { onOpenList(list.id) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Poster(detail: MediaDetail) {
    Box(
        modifier = Modifier
            .width(132.dp)
            .shadow(8.dp, RoundedCornerShape(14.dp)),
    ) {
        AsyncImage(
            model = detail.image,
            contentDescription = detail.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .width(132.dp)
                .height(198.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
        )
    }
}

@Composable
private fun TitleBlock(detail: MediaDetail) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            detail.title ?: "Unknown Title",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )

        val meta = listOfNotNull(
            mediaTypeLabel(detail.mediaType),
            detail.details?.seasonNumber?.let { "Season $it" },
            detail.details?.episodeNumber?.let { "Ep $it" },
            formatIsoDate(detail.details?.displayDate),
        ).joinToString(" \u00b7 ")

        if (meta.isNotBlank()) {
            Text(
                meta,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ActionMessage(actionMessage: String?) {
    if (actionMessage.isNullOrBlank()) return
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            actionMessage,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(12.dp),
        )
    }
}

@Composable
private fun SynopsisBlock(synopsis: String?) {
    if (synopsis.isNullOrBlank()) return

    var expanded by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            synopsis,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = if (expanded) Int.MAX_VALUE else 4,
            overflow = TextOverflow.Ellipsis,
        )
        if (synopsis.length > 180) {
            TextButton(
                onClick = { expanded = !expanded },
                contentPadding = PaddingValues(0.dp),
            ) {
                Text(if (expanded) "Show less" else "Read more")
            }
        }
    }
}

@Composable
private fun GenreSection(genres: List<String>, onOpenGenre: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            "Genres",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            genres.take(6).forEach { genre ->
                Surface(
                    onClick = { onOpenGenre(genre) },
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                ) {
                    Text(
                        genre,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ProductionSection(
    studios: List<LinkedStudio>,
    onOpenStudio: (source: String, studioId: String) -> Unit,
) {
    val distinct = studios.distinctBy { "${it.source}|${it.studioId}" }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            "Production",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground,
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(distinct) { studio ->
                StudioCard(
                    studio = studio,
                    onClick = {
                        if (studio.source.isNotBlank() && studio.studioId.isNotBlank()) {
                            onOpenStudio(studio.source, studio.studioId)
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun StudioCard(
    studio: LinkedStudio,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .width(150.dp)
            .clickable(onClick = onClick),
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = studio.name.take(1).uppercase().ifBlank { "?" },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (!studio.logo.isNullOrBlank()) {
                    AsyncImage(
                        model = studio.logo,
                        contentDescription = studio.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .padding(6.dp),
                    )
                }
            }
            Text(
                text = studio.name.ifBlank { "Unknown studio" },
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun SeasonSection(
    summary: SeasonSummary,
    selectedSeason: Int?,
    episodes: List<SeasonEpisode>,
    loading: Boolean,
    rewatch: RewatchState?,
    rewatchBusy: Boolean,
    onSelect: () -> Unit,
    onToggleEpisode: (SeasonEpisode) -> Unit,
    onStartRewatch: (sinceDate: String?) -> Unit,
    onStopRewatch: () -> Unit,
    onCancelRewatch: () -> Unit,
) {
    val expanded = summary.seasonNumber == selectedSeason
    // The season rows do not always carry a total, so fall back to the episode
    // list once it is loaded - otherwise a 2-of-8 season reads "2/2".
    val total = summary.totalEpisodes ?: episodes.size.takeIf { it > 0 && expanded }
    val watched = summary.progress ?: episodes.count { it.watched }.takeIf { expanded }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onSelect)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (summary.seasonNumber == 0) "Specials" else "Season ${summary.seasonNumber}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f),
            )
            if (total != null) {
                Text(
                    text = "${watched ?: 0}/$total",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Progress bar plus the remaining/released breakdown, like a season card.
        if (total != null && total > 0) {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                LinearProgressIndicator(
                    progress = { ((watched ?: 0).toFloat() / total).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(),
                )
                val breakdown = listOfNotNull(
                    summary.episodesLeft?.takeIf { it > 0 }?.let { "$it remaining" },
                    summary.unreleased?.let { "$it to be released" },
                ).joinToString(" \u00b7 ")
                if (breakdown.isNotBlank()) {
                    Text(
                        text = breakdown,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        if (!expanded) {
            if (rewatch?.actionable == true) {
                Text(
                    text = buildString {
                        append("Rewatching")
                        rewatchProgressText(rewatch.rewatch)?.let { append(" \u00b7 $it") }
                    },
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.padding(start = 16.dp, top = 4.dp),
                )
            }
            Text(
                text = "Tap to show episodes",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, bottom = 4.dp),
            )
        }

        if (expanded) {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                // Season-scoped pass controls sit above the episodes they
                // count. Specials never start one; a finished season can.
                RewatchSection(
                    scopeLabel = "this season",
                    state = rewatch,
                    busy = rewatchBusy,
                    canStart = summary.seasonNumber > 0 &&
                        (summary.status == MediaStatus.COMPLETED || rewatch?.lifetime?.percent == 100),
                    onStart = onStartRewatch,
                    onStop = onStopRewatch,
                    onCancel = onCancelRewatch,
                )
                if (loading) {
                    Text(
                        text = "Loading episodes\u2026",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else if (episodes.isEmpty()) {
                    Text(
                        text = "No episodes returned for this season.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    episodes.forEach { episode ->
                        EpisodeRow(
                            episode = episode,
                            rewatchActive = rewatch?.actionable == true,
                            onClick = { onToggleEpisode(episode) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EpisodeRow(episode: SeasonEpisode, rewatchActive: Boolean = false, onClick: () -> Unit) {
    // Three states while a pass is open: done again in this pass, watched in
    // an earlier pass only (tap logs the rewatch play), or never watched.
    val icon = when {
        episode.rewatched -> Icons.Default.CheckCircle
        episode.watched && rewatchActive -> Icons.Outlined.CheckCircle
        episode.watched -> Icons.Default.CheckCircle
        else -> Icons.Outlined.Circle
    }
    val description = when {
        episode.rewatched -> "Watched again"
        episode.watched && rewatchActive -> "Watched once, not yet rewatched"
        episode.watched -> "Watched"
        else -> "Not watched"
    }
    val tint = if (episode.watched && !episode.rewatched && rewatchActive) {
        MaterialTheme.colorScheme.onSurfaceVariant
    } else if (episode.watched) {
        MaterialTheme.colorScheme.secondary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = tint,
            modifier = Modifier.size(22.dp),
        )

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = episode.title?.let { "${episode.code}  $it" } ?: episode.code,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val meta = listOfNotNull(
                episode.runtimeMinutes?.let { "${it}m" },
                formatEpisodeAirDate(episode.airDate),
                "Watched again".takeIf { episode.rewatched },
            ).joinToString(" \u00b7 ")
            if (meta.isNotBlank()) {
                Text(
                    text = meta,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private fun formatEpisodeAirDate(raw: String?): String? = formatIsoDate(raw)

/**
 * Disketarr sends full ISO date-times (e.g. `2016-02-11T00:00:00+02:00`). Showing
 * that verbatim looks broken, so render just the date.
 */
private fun formatIsoDate(raw: String?): String? {
    if (raw.isNullOrBlank()) return null
    val parsed = runCatching { java.time.OffsetDateTime.parse(raw) }.getOrNull()
        ?: runCatching { java.time.Instant.parse(raw).atOffset(java.time.ZoneOffset.UTC) }.getOrNull()
        ?: return raw
    return java.time.format.DateTimeFormatter
        .ofPattern("d MMM yyyy", java.util.Locale.getDefault())
        .format(parsed.toLocalDate())
}

@Composable
private fun CastSection(
    cast: List<CastMember>,
    onOpenPerson: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            "Cast",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground,
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(cast.take(12)) { member ->
                CastCard(
                    member = member,
                    onClick = personClick(member.personId, onOpenPerson),
                )
            }
        }
    }
}

@Composable
private fun CastCard(
    member: CastMember,
    onClick: (() -> Unit)? = null,
) {
    PersonCard(
        name = member.name,
        image = member.image,
        subtitle = member.character,
        onClick = onClick,
    )
}

@Composable
private fun CrewSection(
    crew: List<CrewMember>,
    onOpenPerson: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            "Crew",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground,
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(crew) { member ->
                CrewCard(
                    member = member,
                    onClick = personClick(member.personId, onOpenPerson),
                )
            }
        }
    }
}

@Composable
private fun CrewCard(
    member: CrewMember,
    onClick: (() -> Unit)? = null,
) {
    PersonCard(
        name = member.name,
        image = member.image,
        subtitle = listOfNotNull(
            member.job?.takeIf { it.isNotBlank() },
            member.department?.takeIf { it.isNotBlank() },
        ).distinct().joinToString(" \u00b7 "),
        onClick = onClick,
    )
}

private fun personClick(
    personId: String?,
    onOpenPerson: (String) -> Unit,
): (() -> Unit)? = personId
    ?.takeIf { it.isNotBlank() }
    ?.let { id -> { onOpenPerson(id) } }

/** The shared circle-portrait card used by both Cast and Crew. */
@Composable
private fun PersonCard(
    name: String?,
    image: String?,
    subtitle: String?,
    onClick: (() -> Unit)? = null,
) {
    Column(
        modifier = Modifier
            .width(96.dp)
            .then(
                if (onClick != null) {
                    Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onClick)
                } else {
                    Modifier
                },
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(84.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                name?.take(1)?.uppercase() ?: "?",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (!image.isNullOrBlank()) {
                AsyncImage(
                    model = image,
                    contentDescription = name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(84.dp)
                        .clip(CircleShape),
                )
            }
        }
        Text(
            name ?: "Unknown",
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
        if (!subtitle.isNullOrBlank()) {
            Text(
                subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
    }
}

private fun statusLabel(status: Int?): String? {
    // Disketarr codes: 0 Planning, 1 In progress, 2 Paused, 3 Completed, 4 Dropped.
    return MediaStatus.options.firstOrNull { it.first == status }?.second
}
