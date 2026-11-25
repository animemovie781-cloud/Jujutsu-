package com.example

import android.app.DownloadManager
import android.app.PictureInPictureParams
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import coil.Coil
import coil.ImageLoader
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.example.data.network.MovieBoxApiClient
import com.example.ui.components.AppUpdateDialog
import com.example.ui.components.ZangetsuDockTab
import com.example.ui.components.ZangetsuFloatingDockOverlay
import com.example.ui.components.ZangetsuNavigationRail
import com.example.ui.screens.ContinueWatchingScreen
import com.example.ui.screens.DetailScreen
import com.example.ui.screens.DownloadDetailScreen
import com.example.ui.screens.DownloadsScreen
import com.example.ui.screens.GenreCatalogScreen
import com.example.ui.screens.GenresScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LanguageCatalogScreen
import com.example.ui.screens.MoviesScreen
import com.example.ui.screens.PlayerScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.screens.SeriesScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SourcesScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.screens.StreamingProviderScreen
import com.example.ui.screens.WatchlistScreen
import com.example.ui.theme.CineStreamTheme
import com.example.ui.theme.ObsidianBg
import com.example.ui.viewmodel.MovieBoxViewModel

object Routes {
    const val SPLASH = "splash"
    const val HOME = "home"
    const val WATCHLIST = "watchlist"
    const val SOURCES = "sources"
    const val PROFILE = "profile"
    const val MOVIES = "movies"
    const val SERIES = "series"
    const val SEARCH = "search"
    const val DETAIL = "detail/{subjectId}"
    const val PLAYER = "player/{subjectId}?se={se}&ep={ep}"
    const val CONTINUE_WATCHING = "continue_watching"
    const val DOWNLOADS = "downloads"
    const val DOWNLOAD_DETAIL = "download_detail/{rootSubjectId}"
    const val STREAMING_PROVIDER = "streaming_provider/{providerId}"
    const val GENRES = "genres"
    const val GENRE_CATALOG = "genre_catalog/{genre}"
    const val LANGUAGE_CATALOG = "language_catalog/{language}"
    const val SETTINGS = "settings"

    fun detail(subjectId: String) = "detail/$subjectId"
    fun downloadDetail(rootSubjectId: String) = "download_detail/${Uri.encode(rootSubjectId)}"
    fun streamingProvider(providerId: Int) = "streaming_provider/$providerId"
    fun genreCatalog(genre: String) = "genre_catalog/${Uri.encode(genre)}"
    fun languageCatalog(language: String) = "language_catalog/${Uri.encode(language)}"
    fun player(subjectId: String, se: Int = 0, ep: Int = 0) = "player/$subjectId?se=$se&ep=$ep"
}

private val zangetsuDockTabs = listOf(
    ZangetsuDockTab(Routes.HOME, "Home", Icons.Filled.Home, Icons.Outlined.Home),
    ZangetsuDockTab(Routes.WATCHLIST, "My List", Icons.Filled.Bookmark, Icons.Outlined.BookmarkBorder),
    ZangetsuDockTab(Routes.SOURCES, "Sources", Icons.Filled.Extension, Icons.Outlined.Extension),
    ZangetsuDockTab(Routes.PROFILE, "Profile", Icons.Filled.Person, Icons.Outlined.Person)
)

class MainActivity : ComponentActivity() {

    private var activePlayerRoute = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val imageLoader = ImageLoader.Builder(applicationContext)
            .okHttpClient(MovieBoxApiClient.okHttpClient)
            .memoryCache {
                MemoryCache.Builder(applicationContext)
                    .maxSizePercent(0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(applicationContext.cacheDir.resolve("coil_image_cache"))
                    .maxSizeBytes(120L * 1024 * 1024)
                    .build()
            }
            .crossfade(true)
            .build()
        Coil.setImageLoader(imageLoader)

        enableEdgeToEdge()
        setContent {
            CineStreamTheme {
                CineStreamRoot(
                    onPlayerRouteChanged = { isPlayer -> activePlayerRoute = isPlayer }
                )
            }
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (activePlayerRoute && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val params = PictureInPictureParams.Builder()
                .setAspectRatio(Rational(16, 9))
                .build()
            enterPictureInPictureMode(params)
        }
    }
}

@Composable
fun CineStreamRoot(
    onPlayerRouteChanged: (Boolean) -> Unit,
    viewModel: MovieBoxViewModel = viewModel()
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val currentRoute = currentDestination?.route
    val catalogMode by viewModel.catalogSourceMode.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()

    val isTopLevel = currentRoute in zangetsuDockTabs.map { it.route } ||
        currentRoute == Routes.SEARCH ||
        currentRoute == Routes.MOVIES ||
        currentRoute == Routes.SERIES
    onPlayerRouteChanged(currentRoute?.startsWith("player/") == true)

    var dockCollapsed by remember { mutableStateOf(false) }
    var modeBarOpen by remember { mutableStateOf(false) }

    LaunchedEffect(currentRoute) {
        modeBarOpen = false
        if (currentRoute != Routes.HOME) {
            dockCollapsed = false
        }
        if (currentRoute == Routes.HOME) {
            viewModel.checkForAppUpdates(manual = false)
        }
    }

    val navigateTab: (String) -> Unit = { route ->
        dockCollapsed = false
        modeBarOpen = false
        navController.navigate(route) {
            popUpTo(Routes.HOME) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
    ) {
        val useRail = maxWidth >= 600.dp && isTopLevel

        Row(modifier = Modifier.fillMaxSize()) {
            if (useRail) {
                ZangetsuNavigationRail(
                    tabs = zangetsuDockTabs,
                    currentRoute = currentRoute,
                    onSelectTab = navigateTab,
                    onOpenSearch = { navigateTab(Routes.SEARCH) }
                )
            }

            Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                NavHost(
                    navController = navController,
                    startDestination = Routes.SPLASH,
                    modifier = Modifier.fillMaxSize()
                ) {
                    composable(Routes.SPLASH) {
                        SplashScreen(
                            onFinished = {
                                navController.navigate(Routes.HOME) {
                                    popUpTo(Routes.SPLASH) { inclusive = true }
                                }
                            }
                        )
                    }

                    composable(Routes.HOME) {
                        HomeScreen(
                            viewModel = viewModel,
                            onOpenDetail = { id -> navController.navigate(Routes.detail(id)) },
                            onPlayNow = { id, se, ep -> navController.navigate(Routes.player(id, se, ep)) },
                            onOpenSearch = { navigateTab(Routes.SEARCH) },
                            onOpenContinueWatching = { navController.navigate(Routes.CONTINUE_WATCHING) },
                            onOpenWatchlist = { navigateTab(Routes.WATCHLIST) },
                            onOpenDownloads = { navController.navigate(Routes.DOWNLOADS) },
                            onOpenGenres = { navController.navigate(Routes.GENRES) },
                            onOpenGenreCatalog = { genre -> navController.navigate(Routes.genreCatalog(genre)) },
                            onOpenLanguageCatalog = { language -> navController.navigate(Routes.languageCatalog(language)) },
                            onOpenStreamingService = { service ->
                                viewModel.openStreamingProvider(service)
                                navController.navigate(Routes.streamingProvider(service.providerId))
                            },
                            onDockCollapsedChanged = { dockCollapsed = it }
                        )
                    }

                    composable(Routes.WATCHLIST) {
                        WatchlistScreen(
                            viewModel = viewModel,
                            onBack = { navigateTab(Routes.HOME) },
                            onOpenDetail = { id -> navController.navigate(Routes.detail(id)) },
                            showBackButton = false
                        )
                    }

                    composable(Routes.SOURCES) {
                        SourcesScreen(
                            viewModel = viewModel,
                            onOpenDetail = { id -> navController.navigate(Routes.detail(id)) },
                            onOpenStreamingService = { service ->
                                viewModel.openStreamingProvider(service)
                                navController.navigate(Routes.streamingProvider(service.providerId))
                            },
                            onOpenMovies = { navController.navigate(Routes.MOVIES) },
                            onOpenSeries = { navController.navigate(Routes.SERIES) },
                            onOpenSearch = { navigateTab(Routes.SEARCH) }
                        )
                    }

                    composable(Routes.MOVIES) {
                        MoviesScreen(
                            viewModel = viewModel,
                            onOpenDetail = { id -> navController.navigate(Routes.detail(id)) }
                        )
                    }

                    composable(Routes.SERIES) {
                        SeriesScreen(
                            viewModel = viewModel,
                            onOpenDetail = { id -> navController.navigate(Routes.detail(id)) }
                        )
                    }

                    composable(Routes.SEARCH) {
                        SearchScreen(
                            viewModel = viewModel,
                            onOpenDetail = { id -> navController.navigate(Routes.detail(id)) }
                        )
                    }

                    composable(Routes.PROFILE) {
                        ProfileScreen(
                            viewModel = viewModel,
                            onOpenWatchlist = { navigateTab(Routes.WATCHLIST) },
                            onOpenContinueWatching = { navController.navigate(Routes.CONTINUE_WATCHING) },
                            onOpenDownloads = { navController.navigate(Routes.DOWNLOADS) },
                            onOpenSettings = { navController.navigate(Routes.SETTINGS) }
                        )
                    }

                    composable(
                        route = Routes.DETAIL,
                        arguments = listOf(navArgument("subjectId") { type = NavType.StringType })
                    ) { entry ->
                        val subjectId = entry.arguments?.getString("subjectId").orEmpty()
                        DetailScreen(
                            subjectId = subjectId,
                            viewModel = viewModel,
                            onBack = { navController.popBackStack() },
                            onPlay = { id, se, ep -> navController.navigate(Routes.player(id, se, ep)) },
                            onOpenRelated = { relId -> navController.navigate(Routes.detail(relId)) },
                            onSearchAlternative = { query ->
                                viewModel.onSearchQueryChanged(query)
                                viewModel.submitSearch(query)
                                navigateTab(Routes.SEARCH)
                            },
                            onOpenDownloads = { navController.navigate(Routes.DOWNLOADS) }
                        )
                    }

                    composable(
                        route = Routes.PLAYER,
                        arguments = listOf(
                            navArgument("subjectId") { type = NavType.StringType },
                            navArgument("se") { type = NavType.IntType; defaultValue = 0 },
                            navArgument("ep") { type = NavType.IntType; defaultValue = 0 }
                        )
                    ) { entry ->
                        val subjectId = entry.arguments?.getString("subjectId").orEmpty()
                        val se = entry.arguments?.getInt("se") ?: 0
                        val ep = entry.arguments?.getInt("ep") ?: 0
                        PlayerScreen(
                            subjectId = subjectId,
                            season = se,
                            episode = ep,
                            viewModel = viewModel,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(Routes.CONTINUE_WATCHING) {
                        ContinueWatchingScreen(
                            viewModel = viewModel,
                            onBack = { navController.popBackStack() },
                            onResumePlay = { id, se, ep -> navController.navigate(Routes.player(id, se, ep)) },
                            onOpenDetail = { id -> navController.navigate(Routes.detail(id)) }
                        )
                    }

                    composable(Routes.DOWNLOADS) {
                        DownloadsScreen(
                            viewModel = viewModel,
                            onBack = { navController.popBackStack() },
                            onOpenGroupDetail = { rootId -> navController.navigate(Routes.downloadDetail(rootId)) }
                        )
                    }

                    composable(
                        route = Routes.DOWNLOAD_DETAIL,
                        arguments = listOf(navArgument("rootSubjectId") { type = NavType.StringType })
                    ) { entry ->
                        val rootId = Uri.decode(entry.arguments?.getString("rootSubjectId").orEmpty())
                        DownloadDetailScreen(
                            rootSubjectId = rootId,
                            viewModel = viewModel,
                            onBack = { navController.popBackStack() },
                            onPlayOffline = { id, se, ep -> navController.navigate(Routes.player(id, se, ep)) }
                        )
                    }

                    composable(
                        route = Routes.STREAMING_PROVIDER,
                        arguments = listOf(navArgument("providerId") { type = NavType.IntType })
                    ) { entry ->
                        val providerId = entry.arguments?.getInt("providerId") ?: 0
                        StreamingProviderScreen(
                            providerId = providerId,
                            viewModel = viewModel,
                            onBack = { navController.popBackStack() },
                            onOpenDetail = { id -> navController.navigate(Routes.detail(id)) }
                        )
                    }

                    composable(Routes.GENRES) {
                        GenresScreen(
                            viewModel = viewModel,
                            onBack = { navController.popBackStack() },
                            onSelectGenre = { genre ->
                                navController.navigate(Routes.genreCatalog(genre))
                            }
                        )
                    }

                    composable(
                        route = Routes.GENRE_CATALOG,
                        arguments = listOf(navArgument("genre") { type = NavType.StringType })
                    ) { entry ->
                        val genre = Uri.decode(entry.arguments?.getString("genre").orEmpty())
                        GenreCatalogScreen(
                            genre = genre,
                            viewModel = viewModel,
                            onBack = { navController.popBackStack() },
                            onOpenDetail = { id -> navController.navigate(Routes.detail(id)) }
                        )
                    }

                    composable(
                        route = Routes.LANGUAGE_CATALOG,
                        arguments = listOf(navArgument("language") { type = NavType.StringType })
                    ) { entry ->
                        val language = Uri.decode(entry.arguments?.getString("language").orEmpty())
                            .ifBlank { "Hindi" }
                        LanguageCatalogScreen(
                            language = language,
                            viewModel = viewModel,
                            onBack = { navController.popBackStack() },
                            onOpenDetail = { id -> navController.navigate(Routes.detail(id)) }
                        )
                    }

                    composable(Routes.SETTINGS) {
                        SettingsScreen(
                            viewModel = viewModel,
                            onBack = { navController.popBackStack() }
                        )
                    }
                }

                if (modeBarOpen) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.28f))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { modeBarOpen = false }
                    )
                }

                if (isTopLevel && !useRail) {
                    ZangetsuFloatingDockOverlay(
                        tabs = zangetsuDockTabs,
                        currentRoute = currentRoute,
                        activeMode = catalogMode,
                        collapsed = dockCollapsed,
                        modeBarOpen = modeBarOpen,
                        onToggleModeBar = { modeBarOpen = !modeBarOpen },
                        onDismissModeBar = { modeBarOpen = false },
                        onSelectTab = navigateTab,
                        onSelectMode = { mode ->
                            viewModel.setCatalogSourceMode(mode)
                            if (currentRoute != Routes.HOME) {
                                navigateTab(Routes.HOME)
                            }
                        },
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )
                }
            }
        }

        val pendingRelease = updateState.availableRelease
        if (updateState.showDialog && pendingRelease != null) {
            AppUpdateDialog(
                release = pendingRelease,
                downloadState = updateState.downloadState,
                onSkip = { viewModel.skipCurrentUpdate() },
                onLater = { viewModel.dismissUpdateDialog() },
                onUpdate = { viewModel.startAppUpdateDownload() },
                onOpenDownloads = {
                    val opened = runCatching {
                        context.startActivity(
                            Intent(DownloadManager.ACTION_VIEW_DOWNLOADS).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                        )
                    }.isSuccess
                    if (!opened) {
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse(pendingRelease.htmlUrl)).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                            )
                        }
                    }
                    viewModel.dismissUpdateDialog()
                },
                onOpenReleasePage = {
                    runCatching {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse(pendingRelease.htmlUrl)).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                        )
                    }
                    viewModel.dismissUpdateDialog()
                }
            )
        }
    }
}
