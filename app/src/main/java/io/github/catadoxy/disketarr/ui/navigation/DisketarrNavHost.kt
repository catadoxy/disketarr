package io.github.catadoxy.disketarr.ui.navigation

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.catadoxy.disketarr.data.BottomNav
import io.github.catadoxy.disketarr.data.SettingsStore
import io.github.catadoxy.disketarr.data.model.LibraryType
import io.github.catadoxy.disketarr.ui.screens.AnimeScreen
import io.github.catadoxy.disketarr.ui.screens.DetailsScreen
import io.github.catadoxy.disketarr.ui.screens.GenreScreen
import io.github.catadoxy.disketarr.ui.screens.ListAddSearchUi
import io.github.catadoxy.disketarr.ui.screens.ListDetailScreen
import io.github.catadoxy.disketarr.ui.screens.ListsScreen
import io.github.catadoxy.disketarr.ui.screens.MoviesScreen
import io.github.catadoxy.disketarr.ui.screens.PersonScreen
import io.github.catadoxy.disketarr.ui.screens.SearchScreen
import io.github.catadoxy.disketarr.ui.screens.SettingsScreen
import io.github.catadoxy.disketarr.ui.screens.SetupScreen
import io.github.catadoxy.disketarr.ui.screens.ShowsScreen
import io.github.catadoxy.disketarr.ui.screens.StatisticsScreen
import io.github.catadoxy.disketarr.ui.screens.StudioScreen
import io.github.catadoxy.disketarr.viewmodel.ListAddViewModel


private object Routes {
    const val SETUP = "setup"
    const val SHOWS = "shows"
    const val MOVIES = "movies"
    const val ANIME = "anime"
    const val SEARCH = "search"
    const val STATISTICS = "statistics"
    const val SETTINGS = "settings"
    const val LISTS = "lists"
    const val LIST_DETAIL = "lists/{listId}"
    const val LIST_ADD = "lists/{listId}/add"
    const val DETAILS = "details/{source}/{mediaType}/{mediaId}?library={library}&season={season}"
    const val PERSON = "person/{source}/{personId}"
    const val STUDIO = "studio/{source}/{studioId}"
    const val GENRE = "genre/{genre}"

    fun listDetail(listId: Int): String = "lists/$listId"

    fun listAdd(listId: String): String = "lists/$listId/add"

    fun person(source: String, personId: String): String = "person/$source/$personId"

    fun studio(source: String, studioId: String): String = "studio/$source/$studioId"

    fun genre(genre: String): String = "genre/${Uri.encode(genre)}"

    /**
     * The details screen needs the Floppy *library* as well as the media type:
     * a title can be tracked in the TV and in the Anime library at the same
     * time, each with its own status and progress, and Floppy answers with the
     * TV library's copy unless it is told which one is meant.
     *
     * A season row also carries its season number. The details screen still
     * shows the parent show, but list changes have to target the season entry
     * rather than the show.
     */
    fun details(
        source: String,
        mediaType: String,
        mediaId: String,
        library: String? = null,
        seasonNumber: Int? = null,
    ): String {
        val itemType = detailRouteMediaType(mediaType, source)
        val base = "details/$source/$itemType/$mediaId"
        val query = buildList {
            val wanted = library?.lowercase()?.takeIf { LibraryType.isSupported(it) }
            // The media type already implies the TV library, so it does not
            // have to be spelled out.
            if (wanted != null && wanted != LibraryType.forMediaType(itemType)) {
                add("library=$wanted")
            }
            if (seasonNumber != null && seasonNumber > 0) add("season=$seasonNumber")
        }
        return if (query.isEmpty()) base else "$base?${query.joinToString("&")}"
    }
}

/**
 * Disketarr's library can represent a show's season as a `season` row, but the
 * top-level detail endpoint only accepts supported parent media types. The row's
 * media_id is the parent show ID, so open the show's detail endpoint instead of
 * requesting the unsupported `/media/season/{source}/{id}/` route.
 *
 * The path segment is the *item* type: a TMDB anime is a "tv" item even though
 * the search reports it as "anime", and only MyAnimeList has "anime" items.
 */
internal fun detailRouteMediaType(mediaType: String, source: String? = null): String = when (mediaType.lowercase()) {
    "season", "episode" -> "tv"
    "anime" -> if (source?.lowercase() == "mal") "anime" else "tv"
    else -> mediaType
}

private data class BottomNavItem(
    val route: String,
    val label: String,
    val icon: ImageVector,
)

@Composable
fun DisketarrNavHost(
    settingsStore: SettingsStore,
    deepLink: Uri? = null,
) {
    val navController: NavHostController = rememberNavController()

    LaunchedEffect(deepLink) {
        val (source, mediaType, mediaId) = parseDeepLink(deepLink) ?: return@LaunchedEffect
        navController.navigate(
            Routes.details(
                source,
                mediaType,
                mediaId,
                deepLinkLibrary(deepLink),
                deepLinkSeason(deepLink),
            ),
        ) {
            launchSingleTop = true
        }
    }
    val categories by settingsStore.categories.collectAsStateWithLifecycle()
    // The categories that are actually shown: the user's selection, minus the
    // ones Floppy does not have and the ones its anime setting rules out.
    val selectedCategories = categories.effective
    val navOrder by settingsStore.bottomNavOrder.collectAsStateWithLifecycle()
    val hiddenBottomNav by settingsStore.hiddenBottomNav.collectAsStateWithLifecycle()

    val navCandidates = mapOf(
        BottomNav.TV to BottomNavItem(Routes.SHOWS, "Shows", Icons.Default.LiveTv),
        BottomNav.MOVIE to BottomNavItem(Routes.MOVIES, "Movies", Icons.Default.Movie),
        BottomNav.ANIME to BottomNavItem(Routes.ANIME, "Anime", Icons.Default.AutoAwesome),
        BottomNav.LISTS to BottomNavItem(Routes.LISTS, "Lists", Icons.Default.Bookmarks),
        BottomNav.STATISTICS to BottomNavItem(Routes.STATISTICS, "Stats", Icons.Default.BarChart),
        BottomNav.SETTINGS to BottomNavItem(Routes.SETTINGS, "Settings", Icons.Default.Settings),
    )
    val bottomNavItems = navOrder.mapNotNull { id ->
        when {
            id in BottomNav.CATEGORIES -> navCandidates[id]?.takeIf { id in selectedCategories }
            id in BottomNav.HIDEABLE -> navCandidates[id]?.takeIf { id !in hiddenBottomNav }
            else -> navCandidates[id]
        }
    }
    val startDestination = if (!settingsStore.isConfigured) {
        Routes.SETUP
    } else {
        // Keep the launch destination stable while the user rearranges the bar.
        // Changing NavHost's start destination would rebuild its graph and can
        // throw the user out of Settings mid-edit.
        remember { bottomNavItems.firstOrNull()?.route ?: Routes.STATISTICS }
    }
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    val showBottomBar = currentRoute !in listOf(
        Routes.SETUP,
        Routes.DETAILS,
        Routes.LIST_DETAIL,
        Routes.LIST_ADD,
        Routes.PERSON,
        Routes.STUDIO,
        Routes.GENRE,
    )
    val showAddFab = currentRoute == Routes.SHOWS || currentRoute == Routes.MOVIES

    Scaffold(
        bottomBar = {
            if (showBottomBar) {
                NavigationBar(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    tonalElevation = 0.dp,
                ) {
                    bottomNavItems.forEach { item ->
                        key(item.route) {
                            val selected = currentRoute == item.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    if (!selected) {
                                        if (item.route == startDestination) {
                                            // The start destination is already the
                                            // root of the back stack. Navigating to
                                            // it with popUpTo + restoreState can
                                            // leave the previous tab on screen, so
                                            // return to it explicitly instead.
                                            val popped = navController.popBackStack(
                                                route = startDestination,
                                                inclusive = false,
                                                saveState = true,
                                            )
                                            if (!popped) {
                                                navController.navigate(item.route) {
                                                    launchSingleTop = true
                                                }
                                            }
                                        } else {
                                            navController.navigate(item.route) {
                                                popUpTo(startDestination) {
                                                    saveState = true
                                                }
                                                launchSingleTop = true
                                                restoreState = true
                                            }
                                        }
                                    }
                                },
                                icon = { Icon(item.icon, contentDescription = item.label) },
                                label = { Text(item.label) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    selectedTextColor = MaterialTheme.colorScheme.onSurface,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                            )
                        }
                    }
                }
            }
        },
        floatingActionButton = {
            if (showAddFab) {
                FloatingActionButton(
                    onClick = {
                        navController.navigate(Routes.SEARCH) { launchSingleTop = true }
                    },
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add to library")
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = startDestination,
            modifier = Modifier.padding(innerPadding),
        ) {
            composable(Routes.SETUP) {
                SetupScreen(
                    onSetupComplete = {
                        navController.navigate(Routes.SHOWS) {
                            popUpTo(Routes.SETUP) { inclusive = true }
                        }
                    },
                )
            }

            composable(Routes.SHOWS) {
                ShowsScreen(
                    onOpenDetail = { result, library ->
                        navController.navigate(
                            Routes.details(
                                result.source,
                                result.mediaType,
                                result.mediaId,
                                library,
                                result.seasonNumber,
                            ),
                        )
                    },
                    onOpenSearch = {
                        navController.navigate(Routes.SEARCH) { launchSingleTop = true }
                    },
                    onOpenLists = { navController.navigate(Routes.LISTS) { launchSingleTop = true } },
                )
            }

            composable(Routes.MOVIES) {
                MoviesScreen(
                    onOpenDetail = { result, library ->
                        navController.navigate(
                            Routes.details(
                                result.source,
                                result.mediaType,
                                result.mediaId,
                                library,
                                result.seasonNumber,
                            ),
                        )
                    },
                    onOpenSearch = {
                        navController.navigate(Routes.SEARCH) { launchSingleTop = true }
                    },
                    onOpenLists = { navController.navigate(Routes.LISTS) { launchSingleTop = true } },
                )
            }

            composable(Routes.ANIME) {
                AnimeScreen(
                    onOpenDetail = { result, library ->
                        navController.navigate(
                            Routes.details(
                                result.source,
                                result.mediaType,
                                result.mediaId,
                                library,
                                result.seasonNumber,
                            ),
                        )
                    },
                    onOpenSearch = {
                        navController.navigate(Routes.SEARCH) { launchSingleTop = true }
                    },
                    onOpenLists = { navController.navigate(Routes.LISTS) { launchSingleTop = true } },
                )
            }

            composable(Routes.SEARCH) {
                SearchScreen(
                    onResultClick = { result, library ->
                        navController.navigate(
                            Routes.details(
                                result.source,
                                result.mediaType,
                                result.mediaId,
                                library,
                                result.seasonNumber,
                            ),
                        )
                    },
                )
            }

            composable(Routes.STATISTICS) {
                StatisticsScreen()
            }

            composable(Routes.LISTS) {
                ListsScreen(
                    onOpenList = { listId ->
                        navController.navigate(Routes.listDetail(listId))
                    },
                )
            }

            composable(
                Routes.LIST_DETAIL,
                arguments = listOf(navArgument("listId") { type = NavType.StringType }),
            ) { backStackEntry ->
                val listId = backStackEntry.arguments?.getString("listId").orEmpty()
                ListDetailScreen(
                    onBack = { navController.popBackStack() },
                    onOpenDetail = { result, library ->
                        navController.navigate(
                            Routes.details(
                                result.source,
                                result.mediaType,
                                result.mediaId,
                                library,
                                result.seasonNumber,
                            ),
                        )
                    },
                    onDeleted = { navController.popBackStack() },
                    onAddTitle = {
                        navController.navigate(Routes.listAdd(listId)) { launchSingleTop = true }
                    },
                )
            }

            composable(
                Routes.LIST_ADD,
                arguments = listOf(navArgument("listId") { type = NavType.StringType }),
            ) {
                val addViewModel: ListAddViewModel = hiltViewModel()
                val addState by addViewModel.uiState.collectAsStateWithLifecycle()
                SearchScreen(
                    title = "Add to list",
                    onBack = { navController.popBackStack() },
                    onResultClick = { result, library ->
                        navController.navigate(
                            Routes.details(
                                result.source,
                                result.mediaType,
                                result.mediaId,
                                library,
                                result.seasonNumber,
                            ),
                        )
                    },
                    listAdd = ListAddSearchUi(
                        listName = addState.listName,
                        addingKeys = addState.adding,
                        addedKeys = addState.added,
                        message = addState.message ?: addState.listError,
                        messageIsError = addState.messageIsError || addState.listError != null,
                        onAdd = addViewModel::addItem,
                    ),
                )
            }

            composable(Routes.SETTINGS) {
                SettingsScreen(
                    onResetToSetup = {
                        navController.navigate(Routes.SETUP) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                inclusive = true
                            }
                            launchSingleTop = true
                        }
                    },
                )
            }

            composable(
                Routes.DETAILS,
                arguments = listOf(
                    navArgument("source") { type = NavType.StringType },
                    navArgument("mediaType") { type = NavType.StringType },
                    navArgument("mediaId") { type = NavType.StringType },
                    navArgument("library") { type = NavType.StringType; defaultValue = "" },
                    navArgument("season") { type = NavType.IntType; defaultValue = -1 },
                ),
            ) { backStackEntry ->
                val source = backStackEntry.arguments?.getString("source").orEmpty()
                val mediaType = backStackEntry.arguments?.getString("mediaType").orEmpty()
                val mediaId = backStackEntry.arguments?.getString("mediaId").orEmpty()
                val library = backStackEntry.arguments?.getString("library").orEmpty()
                val seasonNumber = backStackEntry.arguments?.getInt("season")
                    ?.takeIf { it > 0 }
                DetailsScreen(
                    source = source,
                    mediaType = mediaType,
                    mediaId = mediaId,
                    library = library,
                    seasonNumber = seasonNumber,
                    onBack = { navController.popBackStack() },
                    onOpenList = { listId ->
                        navController.navigate(Routes.listDetail(listId))
                    },
                    onOpenPerson = { personSource, personId ->
                        if (personSource.isNotBlank() && personId.isNotBlank()) {
                            navController.navigate(Routes.person(personSource, personId))
                        }
                    },
                    onOpenStudio = { studioSource, studioId ->
                        if (studioSource.isNotBlank() && studioId.isNotBlank()) {
                            navController.navigate(Routes.studio(studioSource, studioId))
                        }
                    },
                    onOpenGenre = { genre ->
                        if (genre.isNotBlank()) {
                            navController.navigate(Routes.genre(genre))
                        }
                    },
                )
            }

            composable(
                Routes.PERSON,
                arguments = listOf(
                    navArgument("source") { type = NavType.StringType },
                    navArgument("personId") { type = NavType.StringType },
                ),
            ) {
                PersonScreen(
                    onBack = { navController.popBackStack() },
                    onOpenDetail = { source, mediaType, mediaId ->
                        navController.navigate(
                            Routes.details(source, mediaType, mediaId),
                        )
                    },
                )
            }

            composable(
                Routes.STUDIO,
                arguments = listOf(
                    navArgument("source") { type = NavType.StringType },
                    navArgument("studioId") { type = NavType.StringType },
                ),
            ) {
                StudioScreen(
                    onBack = { navController.popBackStack() },
                    onOpenDetail = { source, mediaType, mediaId ->
                        navController.navigate(
                            Routes.details(source, mediaType, mediaId),
                        )
                    },
                )
            }

            composable(
                Routes.GENRE,
                arguments = listOf(
                    navArgument("genre") { type = NavType.StringType },
                ),
            ) {
                GenreScreen(
                    onBack = { navController.popBackStack() },
                    onOpenDetail = { result, library ->
                        navController.navigate(
                            Routes.details(
                                result.source,
                                result.mediaType,
                                result.mediaId,
                                library,
                            ),
                        )
                    },
                )
            }
        }
    }
}

/**
 * Parses `Disketarr://details/{source}/{mediaType}/{mediaId}` deep links.
 *
 * The Floppy library is optional: `.../{mediaId}?library=anime` picks the Anime
 * library's copy of a title, which matters for shows tracked in both.
 */
private fun parseDeepLink(uri: Uri?): Triple<String, String, String>? {
    if (uri == null || uri.scheme != "disketarr") return null
    // Supported forms:
    //   Disketarr://details/{source}/{mediaType}/{mediaId}  (host = "details")
    //   Disketarr:///details/{source}/{mediaType}/{mediaId} (legacy path form)
    val detailSegments = if (uri.host == "details") uri.pathSegments else {
        if (uri.pathSegments.size >= 4 && uri.pathSegments[0] == "details") {
            uri.pathSegments.subList(1, uri.pathSegments.size)
        } else {
            uri.pathSegments
        }
    }
    if (detailSegments.size < 3) return null
    val source = Uri.decode(detailSegments[0])
    val mediaType = detailRouteMediaType(Uri.decode(detailSegments[1]))
    val mediaId = Uri.decode(detailSegments[2])
    if (source.isBlank() || mediaType.isBlank() || mediaId.isBlank()) return null
    return Triple(source, mediaType, mediaId)
}

/**
 * The Floppy library a deep link points at, if it names one.
 *
 * `disketarr://details/tmdb/tv/253811?library=anime` opens the Anime
 * library's copy of the show.
 */
private fun deepLinkLibrary(uri: Uri?): String? {
    if (uri == null || uri.scheme != "disketarr") return null
    val requested = uri.getQueryParameter("library") ?: return null
    return requested.takeIf { LibraryType.isSupported(it) }
}

/** The season a deep link points at, if it names one. */
private fun deepLinkSeason(uri: Uri?): Int? {
    if (uri == null || uri.scheme != "disketarr") return null
    return uri.getQueryParameter("season")?.toIntOrNull()?.takeIf { it > 0 }
}