package io.github.catadoxy.disketarr.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import io.github.catadoxy.disketarr.data.model.PersonCount
import io.github.catadoxy.disketarr.data.model.PersonCredit
import io.github.catadoxy.disketarr.data.model.PersonHero
import io.github.catadoxy.disketarr.data.model.TitleGridColumns
import io.github.catadoxy.disketarr.data.model.TitleLayout
import io.github.catadoxy.disketarr.ui.components.AppEmptyState
import io.github.catadoxy.disketarr.ui.components.AppRetryableError
import io.github.catadoxy.disketarr.ui.components.DisplayOptionsMenu
import io.github.catadoxy.disketarr.ui.components.TitleGridCard
import io.github.catadoxy.disketarr.ui.components.titleGridCells
import io.github.catadoxy.disketarr.viewmodel.PersonSection
import io.github.catadoxy.disketarr.viewmodel.PersonUiState
import io.github.catadoxy.disketarr.viewmodel.PersonViewModel

/**
 * A cast or crew member's Floppy profile: portrait, biography and the credits
 * Floppy knows about. Reached by tapping a person card on a title.
 */
@Composable
fun PersonScreen(
    onBack: () -> Unit,
    onOpenDetail: (source: String, mediaType: String, mediaId: String) -> Unit,
) {
    val viewModel: PersonViewModel = hiltViewModel()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val layout by viewModel.layout.collectAsStateWithLifecycle()
    val columns by viewModel.columns.collectAsStateWithLifecycle()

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
                text = state.profile?.person?.name ?: "Person",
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
            state.loading && state.profile == null -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }

            state.error != null && state.profile == null -> AppRetryableError(
                message = state.error.orEmpty(),
                onRetry = viewModel::load,
                modifier = Modifier.padding(top = 48.dp),
            )

            state.profile != null -> PersonContent(
                state = state,
                layout = layout,
                columns = columns,
                onLoadMore = viewModel::loadMore,
                onOpenDetail = onOpenDetail,
            )

            else -> AppEmptyState("No profile information.")
        }
    }
}

@Composable
private fun PersonContent(
    state: PersonUiState,
    layout: TitleLayout,
    columns: TitleGridColumns,
    onLoadMore: (PersonSection) -> Unit,
    onOpenDetail: (source: String, mediaType: String, mediaId: String) -> Unit,
) {
    val profile = state.profile ?: return
    var biographyExpanded by remember(profile.personId) { mutableStateOf(false) }
    val biography = profile.person?.biography.orEmpty().trim()
    val isAuthor = profile.person?.isAuthor == true
    val watchedHeading = if (isAuthor) "Read Content" else "Watched Content"
    val watchedEmpty = if (isAuthor) "No read titles yet." else "No watched titles yet."
    val openCredit: (PersonCredit) -> Unit = { credit ->
        if (credit.source.isNotBlank() &&
            credit.mediaType.isNotBlank() &&
            credit.mediaId.isNotBlank()
        ) {
            onOpenDetail(credit.source, credit.mediaType, credit.mediaId)
        }
    }

    val isGrid = layout == TitleLayout.GRID
    LazyVerticalGrid(
        columns = if (isGrid) titleGridCells(columns) else GridCells.Fixed(1),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            PersonHeroCard(
                person = profile.person,
                counts = profile.counts,
            )
        }

        if (profile.showBiography && biography.isNotBlank()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SectionTitle("Biography")
                    Text(
                        text = biography,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = if (biographyExpanded) Int.MAX_VALUE else 6,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (biography.length > 280) {
                        TextButton(onClick = { biographyExpanded = !biographyExpanded }) {
                            Text(if (biographyExpanded) "Show less" else "Read more")
                        }
                    }
                }
            }
        }

        item(span = { GridItemSpan(maxLineSpan) }) {
            SectionHeading(
                title = watchedHeading,
                countLabel = profile.watchedTotal.takeIf { it > 0 }?.let {
                    "$it ${if (it == 1) "title" else "titles"}"
                },
            )
        }

        if (profile.watched.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                AppEmptyState(watchedEmpty)
            }
        } else {
            items(profile.watched, key = { "watched|${it.key}" }) { credit ->
                PersonCreditCard(
                    credit = credit,
                    isGrid = isGrid,
                    onClick = { openCredit(credit) },
                )
            }

            if (profile.watchedNextPage != null) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    LoadMoreBlock(
                        loading = state.loadingMore == PersonSection.WATCHED,
                        enabled = state.loadingMore == null,
                        error = state.moreError.takeIf {
                            state.moreErrorSection == PersonSection.WATCHED
                        },
                        label = "Show more watched titles",
                        onClick = { onLoadMore(PersonSection.WATCHED) },
                    )
                }
            }
        }

        item(span = { GridItemSpan(maxLineSpan) }) {
            SectionHeading(
                title = "Filmography",
                countLabel = profile.filmographyTotal.takeIf { it > 0 }?.let {
                    "$it ${if (it == 1) "title" else "titles"}"
                },
            )
        }

        if (profile.filmography.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                AppEmptyState("No credits found.")
            }
        } else {
            items(profile.filmography, key = { "filmography|${it.key}" }) { credit ->
                PersonCreditCard(
                    credit = credit,
                    isGrid = isGrid,
                    onClick = { openCredit(credit) },
                )
            }

            if (profile.filmographyNextPage != null) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    LoadMoreBlock(
                        loading = state.loadingMore == PersonSection.FILMOGRAPHY,
                        enabled = state.loadingMore == null,
                        error = state.moreError.takeIf {
                            state.moreErrorSection == PersonSection.FILMOGRAPHY
                        },
                        label = "Show more credits",
                        onClick = { onLoadMore(PersonSection.FILMOGRAPHY) },
                    )
                }
            }
        }
    }
}

@Composable
private fun PersonCreditCard(
    credit: PersonCredit,
    isGrid: Boolean,
    onClick: () -> Unit,
) {
    if (isGrid) {
        TitleGridCard(
            image = credit.imageUrl,
            title = credit.title.ifBlank { "Untitled" },
            watched = credit.watched,
            onClick = onClick,
        )
    } else {
        CreditCard(
            credit = credit,
            onClick = onClick,
        )
    }
}

@Composable
private fun SectionHeading(
    title: String,
    countLabel: String?,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SectionTitle(title)
        if (countLabel != null) {
            Text(
                text = countLabel,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun LoadMoreBlock(
    loading: Boolean,
    enabled: Boolean,
    error: String?,
    label: String,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        error?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        Button(
            onClick = onClick,
            enabled = enabled && !loading,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(if (loading) "Loading\u2026" else label)
        }
    }
}

@Composable
private fun PersonHeroCard(
    person: PersonHero?,
    counts: List<PersonCount>,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.Top,
    ) {
        PersonPortrait(
            name = person?.name,
            image = person?.imageUrl,
            modifier = Modifier
                .width(108.dp)
                .height(144.dp),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = person?.name ?: "Unknown person",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
            )
            person?.knownForDepartment?.takeIf { it.isNotBlank() }?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
            personLifeLabel(person)?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            person?.placeOfBirth?.takeIf { it.isNotBlank() }?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            val countLabels = counts.map { it.label }.filter { it.isNotBlank() }
            if (countLabels.isNotEmpty()) {
                Spacer(Modifier.height(2.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                ) {
                    Text(
                        text = countLabels.joinToString(" \u00b7 "),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun PersonPortrait(
    name: String?,
    image: String?,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = name?.take(1)?.uppercase() ?: "?",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (!image.isNullOrBlank()) {
            AsyncImage(
                model = image,
                contentDescription = name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
internal fun CreditCard(
    credit: PersonCredit,
    onClick: () -> Unit,
) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .width(56.dp)
                    .height(80.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = credit.title.take(1).uppercase().ifBlank { "?" },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (!credit.imageUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = credit.imageUrl,
                        contentDescription = credit.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = credit.title.ifBlank { "Untitled" },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val meta = creditMeta(credit)
                if (meta.isNotBlank()) {
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                val watchedLabel = creditWatchedLabel(credit)
                if (watchedLabel != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = watchedLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onBackground,
    )
}

private fun creditMeta(credit: PersonCredit): String =
    listOfNotNull(
        credit.yearLabel,
        credit.mediaTypeLabel.takeIf { it.isNotBlank() },
        credit.role.takeIf { it.isNotBlank() },
    ).joinToString(" \u00b7 ")

private fun creditWatchedLabel(credit: PersonCredit): String? {
    if (!credit.watched) return null
    val runtime = credit.watchedRuntimeLabel?.takeIf { it.isNotBlank() }
    return if (runtime != null) "Watched \u00b7 $runtime" else "Watched"
}

private fun personLifeLabel(person: PersonHero?): String? {
    val birth = person?.birthDate?.takeIf { it.isNotBlank() }
    val death = person?.deathDate?.takeIf { it.isNotBlank() }
    return when {
        birth != null && death != null -> "$birth \u2013 $death"
        birth != null -> "Born $birth"
        death != null -> "Died $death"
        else -> null
    }
}
