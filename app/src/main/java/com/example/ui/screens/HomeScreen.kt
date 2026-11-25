package com.example.ui.screens

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.LocalOffer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.data.local.WatchHistoryEntity
import com.example.data.model.AiringScheduleItem
import com.example.data.model.CatalogSourceMode
import com.example.data.model.GenreSheetState
import com.example.data.model.HomeFeed
import com.example.data.model.HomeFeedSection
import com.example.data.model.HomeSectionStyle
import com.example.data.model.MediaSummary
import com.example.data.model.ProviderCatalogState
import com.example.data.model.ScheduleSheetState
import com.example.data.model.StreamingServiceItem
import com.example.data.repository.ApiResult
import com.example.ui.components.ErrorStatePanel
import com.example.ui.components.HomeShimmerPlaceholder
import com.example.ui.components.PosterCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.ZangetsuSourcePickerSheet
import com.example.ui.components.ZangetsuTopBar
import com.example.ui.theme.CinemaGold
import com.example.ui.theme.CinemaRed
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianCardBorder
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.ZangetsuGlassBorder
import com.example.ui.viewmodel.MovieBoxViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HomeScreen(
    viewModel: MovieBoxViewModel,
    onOpenDetail: (String) -> Unit,
    onPlayNow: (subjectId: String, season: Int, episode: Int) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenContinueWatching: () -> Unit,
    onOpenWatchlist: () -> Unit,
    onOpenDownloads: () -> Unit = onOpenWatchlist,
    onOpenGenres: () -> Unit = {},
    onOpenGenreCatalog: (String) -> Unit = {},
    onOpenStreamingService: (StreamingServiceItem) -> Unit = { viewModel.openStreamingProvider(it) },
    onDockCollapsedChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val homeState by viewModel.homeState.collectAsStateWithLifecycle()
    val catalogMode by viewModel.catalogSourceMode.collectAsStateWithLifecycle()
    val streamingServices by viewModel.streamingServices.collectAsStateWithLifecycle()
    val scheduleState by viewModel.scheduleSheetState.collectAsStateWithLifecycle()
    val genreState by viewModel.genreSheetState.collectAsStateWithLifecycle()
    val resolvingTitle by viewModel.resolvingTitle.collectAsStateWithLifecycle()
    val watchHistory by viewModel.watchHistory.collectAsStateWithLifecycle()

    var showSourcePicker by remember { mutableStateOf(false) }
    var seeAllSection by remember { mutableStateOf<HomeFeedSection?>(null) }

    val handleSummaryOpen: (MediaSummary) -> Unit = { summary ->
        viewModel.cacheSummary(summary)
        onOpenDetail(summary.subjectId)
    }

    val isHeroVisible = homeState is ApiResult.Success &&
        (homeState as ApiResult.Success<HomeFeed>).data.heroItems.isNotEmpty()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .testTag("home_screen")
    ) {
        when (val state = homeState) {
            is ApiResult.Loading -> {
                HomeShimmerPlaceholder(modifier = Modifier.padding(top = 74.dp))
            }
            is ApiResult.Error -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    ErrorStatePanel(
                        error = state,
                        onRetry = { viewModel.loadHome(forceRefresh = true) }
                    )
                }
            }
            is ApiResult.Success -> {
                ZangetsuHomeFeedContent(
                    feed = state.data,
                    catalogMode = catalogMode,
                    watchHistory = watchHistory,
                    streamingServices = streamingServices,
                    onOpenDetail = handleSummaryOpen,
                    onResumeHistory = { entry -> onPlayNow(entry.subjectId, entry.season, entry.episode) },
                    onOpenSchedule = { viewModel.openScheduleSheet() },
                    onOpenGenres = onOpenGenres,
                    onSelectLanguage = { lang ->
                        viewModel.onSearchQueryChanged(lang.searchQuery)
                        viewModel.submitSearch(lang.searchQuery)
                        onOpenSearch()
                    },
                    onOpenContinueWatching = onOpenContinueWatching,
                    onOpenStreamingService = onOpenStreamingService,
                    onSeeAllSection = { section ->
                        if (!section.genreFilter.isNullOrBlank()) {
                            onOpenGenreCatalog(section.genreFilter)
                        } else {
                            seeAllSection = section
                        }
                    },
                    onDockCollapsedChanged = onDockCollapsedChanged
                )
            }
        }

        // Exact Zangetsu floating Top Bar (crescent slash logo + 3 circular glass buttons)
        ZangetsuTopBar(
            isHeroVisible = isHeroVisible,
            onOpenSourcePicker = { showSourcePicker = true },
            onOpenDownloads = onOpenDownloads,
            onOpenSchedule = { viewModel.openScheduleSheet() },
            onOpenSearch = onOpenSearch,
            modifier = Modifier.align(Alignment.TopCenter)
        )

        // Matching pill when resolving an AniList / TMDB item to MovieBox streams
        if (!resolvingTitle.isNullOrBlank()) {
            Surface(
                color = ObsidianSurface.copy(alpha = 0.94f),
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(0.6.dp, ZangetsuGlassBorder),
                shadowElevation = 12.dp,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 96.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    CircularProgressIndicator(
                        color = CinemaRed,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Finding $resolvingTitle…",
                        style = MaterialTheme.typography.labelLarge,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }

    if (showSourcePicker) {
        ZangetsuSourcePickerSheet(
            activeMode = catalogMode,
            onSelectMode = { mode -> viewModel.setCatalogSourceMode(mode) },
            onDismiss = { showSourcePicker = false }
        )
    }

    if (scheduleState.isOpen) {
        ZangetsuScheduleSheet(
            state = scheduleState,
            onOpenContinueWatching = {
                viewModel.dismissScheduleSheet()
                onOpenContinueWatching()
            },
            onOpenWatchlist = {
                viewModel.dismissScheduleSheet()
                onOpenWatchlist()
            },
            onSelectItem = { item ->
                viewModel.dismissScheduleSheet()
                handleSummaryOpen(item)
            },
            onDismiss = { viewModel.dismissScheduleSheet() }
        )
    }

    if (genreState.isOpen) {
        ZangetsuGenresSheet(
            state = genreState,
            onSelectGenre = { genre -> viewModel.selectGenre(genre) },
            onSelectItem = { item ->
                viewModel.dismissGenreSheet()
                handleSummaryOpen(item)
            },
            onDismiss = { viewModel.dismissGenreSheet() }
        )
    }

    seeAllSection?.let { section ->
        SectionSeeAllSheet(
            section = section,
            onDismiss = { seeAllSection = null },
            onSelectItem = { item ->
                seeAllSection = null
                handleSummaryOpen(item)
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ZangetsuHomeFeedContent(
    feed: HomeFeed,
    catalogMode: CatalogSourceMode,
    watchHistory: List<WatchHistoryEntity>,
    streamingServices: List<StreamingServiceItem>,
    onOpenDetail: (MediaSummary) -> Unit,
    onResumeHistory: (WatchHistoryEntity) -> Unit,
    onOpenSchedule: () -> Unit,
    onOpenGenres: () -> Unit,
    onSelectLanguage: (StreamLanguageCardItem) -> Unit,
    onOpenContinueWatching: () -> Unit,
    onOpenStreamingService: (StreamingServiceItem) -> Unit,
    onSeeAllSection: (HomeFeedSection) -> Unit,
    onDockCollapsedChanged: (Boolean) -> Unit
) {
    val listState = rememberLazyListState()
    var lastIndex by remember { mutableIntStateOf(0) }
    var lastOffset by remember { mutableIntStateOf(0) }

    LaunchedEffect(listState) {
        snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
            .distinctUntilChanged()
            .collect { (index, offset) ->
                if (index == 0 && offset < 60) {
                    onDockCollapsedChanged(false)
                } else {
                    val scrollingDown = index > lastIndex || (index == lastIndex && offset > lastOffset + 12)
                    val scrollingUp = index < lastIndex || (index == lastIndex && offset < lastOffset - 12)
                    if (scrollingDown) onDockCollapsedChanged(true)
                    else if (scrollingUp) onDockCollapsedChanged(false)
                }
                lastIndex = index
                lastOffset = offset
            }
    }

    // Borrow backdrop art for the 2 shortcut pills ("Schedule & lists" & "Genres")
    val shortcutArtwork = remember(feed) {
        val pool = (feed.sections.flatMap { it.items } + feed.heroItems)
            .mapNotNull { it.backdropUrl.ifBlank { it.posterUrl }.takeIf { u -> u.isNotBlank() } }
            .distinct()
        listOf(pool.getOrNull(1) ?: pool.getOrNull(0), pool.getOrNull(2) ?: pool.getOrNull(0))
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        // Exact Zangetsu Hero proportion: ~57% of viewport height (430..530dp), full-bleed from y=0
        val heroHeight = (maxHeight * 0.57f).coerceIn(430.dp, 530.dp)

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 120.dp)
        ) {
            // 1. Full-bleed Zangetsu Hero Carousel (matches Screenshots 1 & 2)
            if (feed.heroItems.isNotEmpty()) {
                item(key = "zangetsu_hero_carousel") {
                    val heroPages = remember(feed.heroItems) { feed.heroItems.take(6) }
                    val pagerState = rememberPagerState(pageCount = { heroPages.size })

                    LaunchedEffect(heroPages.size) {
                        while (true) {
                            delay(5500)
                            if (heroPages.size > 1 && !pagerState.isScrollInProgress) {
                                val next = (pagerState.currentPage + 1) % heroPages.size
                                pagerState.animateScrollToPage(next)
                            }
                        }
                    }

                    Column(modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(heroHeight)
                        ) {
                            HorizontalPager(
                                state = pagerState,
                                modifier = Modifier.fillMaxSize()
                            ) { page ->
                                val hero = heroPages[page]
                                ZangetsuFullBleedHeroSlide(
                                    item = hero,
                                    onViewDetails = { onOpenDetail(hero) }
                                )
                            }
                        }

                        // Exact dot + active white pill row right below "View Details"
                        if (heroPages.size > 1) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                repeat(heroPages.size) { idx ->
                                    val active = pagerState.currentPage == idx
                                    Box(
                                        modifier = Modifier
                                            .padding(horizontal = 3.dp)
                                            .width(if (active) 22.dp else 6.dp)
                                            .height(6.dp)
                                            .clip(RoundedCornerShape(3.dp))
                                            .background(
                                                if (active) Color.White else Color.White.copy(alpha = 0.36f)
                                            )
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                item(key = "top_spacer") {
                    Spacer(modifier = Modifier.height(92.dp))
                }
            }

            // 2. Two Artwork Shortcut Cards ("Schedule & lists" & "Genres") matching screenshots
            item(key = "zangetsu_shortcut_cards") {
                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ZangetsuShortcutPillCard(
                        label = "Schedule & lists",
                        icon = Icons.Outlined.CalendarToday,
                        artworkUrl = shortcutArtwork.getOrNull(0),
                        tintOverlay = Color.Black.copy(alpha = 0.72f),
                        onClick = onOpenSchedule,
                        testTag = "shortcut_schedule_lists",
                        modifier = Modifier.weight(1f)
                    )
                    ZangetsuShortcutPillCard(
                        label = "Genres",
                        icon = Icons.Outlined.LocalOffer,
                        artworkUrl = shortcutArtwork.getOrNull(1),
                        tintOverlay = Color(0xFF6B1E38).copy(alpha = 0.62f),
                        onClick = onOpenGenres,
                        testTag = "shortcut_genres",
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // 2.5. Stream in your language horizontal poster carousel right above Recently released
            item(key = "stream_in_your_language") {
                Spacer(modifier = Modifier.height(22.dp))
                SectionHeader(
                    title = stringResource(R.string.section_stream_in_your_language)
                )
                Spacer(modifier = Modifier.height(12.dp))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.testTag("stream_language_row")
                ) {
                    items(streamLanguageCards, key = { it.id }) { langCard ->
                        StreamLanguagePosterCard(
                            item = langCard,
                            onClick = { onSelectLanguage(langCard) }
                        )
                    }
                }
            }

            // 3. First Primary Section ("Recently released" + "See All" right below language rail!)
            val firstSection = feed.sections.firstOrNull()
            if (firstSection != null) {
                item(key = "section_primary_${firstSection.title}") {
                    Spacer(modifier = Modifier.height(22.dp))
                    SectionHeader(
                        title = firstSection.title,
                        actionLabel = "See All",
                        onActionClick = { onSeeAllSection(firstSection) }
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(firstSection.items, key = { "${firstSection.title}_${it.subjectId}" }) { item ->
                            PosterCard(
                                item = item,
                                onClick = { onOpenDetail(item) },
                                modifier = Modifier.width(120.dp)
                            )
                        }
                    }
                }
            }

            // 4. Continue Watching 16:9 Landscape Rail (when user has watch history)
            if (watchHistory.isNotEmpty()) {
                item(key = "continue_watching") {
                    Spacer(modifier = Modifier.height(22.dp))
                    SectionHeader(
                        title = "Continue Watching",
                        actionLabel = "See All",
                        onActionClick = onOpenContinueWatching
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(watchHistory.take(12), key = { it.historyId }) { entry ->
                            ZangetsuContinueCard(
                                entry = entry,
                                onClick = { onResumeHistory(entry) }
                            )
                        }
                    }
                }
            }

            // 5. Streaming Services Row (shown in Movie/TV and MovieBox modes)
            if (catalogMode != CatalogSourceMode.ANIME && streamingServices.isNotEmpty()) {
                item(key = "streaming_services_row") {
                    Spacer(modifier = Modifier.height(22.dp))
                    SectionHeader(title = "Streaming Services")
                    Spacer(modifier = Modifier.height(12.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(streamingServices, key = { it.providerId }) { service ->
                            ZangetsuStreamingServiceCard(
                                service = service,
                                onClick = { onOpenStreamingService(service) }
                            )
                        }
                    }
                }
            }

            // 6. Remaining Discovery Rails (Standard Poster, Top 10 Ranked, & Widescreen Spotlight)
            val remainingSections = if (feed.sections.size > 1) feed.sections.drop(1) else emptyList()
            items(remainingSections, key = { it.title }) { section ->
                Spacer(modifier = Modifier.height(24.dp))
                SectionHeader(
                    title = section.title,
                    subtitle = section.subtitle,
                    actionLabel = "See All",
                    onActionClick = { onSeeAllSection(section) }
                )
                Spacer(modifier = Modifier.height(12.dp))
                when (section.style) {
                    HomeSectionStyle.TOP_RANKED -> {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            itemsIndexed(
                                items = section.items.take(10),
                                key = { _, item -> "${section.title}_${item.subjectId}" }
                            ) { index, item ->
                                ZangetsuTopRankedCard(
                                    rank = index + 1,
                                    item = item,
                                    onClick = { onOpenDetail(item) }
                                )
                            }
                        }
                    }
                    HomeSectionStyle.WIDE_BACKDROP -> {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(
                                items = section.items,
                                key = { "${section.title}_${it.subjectId}" }
                            ) { item ->
                                ZangetsuWideBackdropCard(
                                    item = item,
                                    onClick = { onOpenDetail(item) }
                                )
                            }
                        }
                    }
                    HomeSectionStyle.STANDARD_POSTER -> {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(
                                items = section.items,
                                key = { "${section.title}_${it.subjectId}" }
                            ) { item ->
                                PosterCard(
                                    item = item,
                                    onClick = { onOpenDetail(item) },
                                    modifier = Modifier.width(120.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ZangetsuTopRankedCard(
    rank: Int,
    item: MediaSummary,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(148.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag("top_ranked_card_${rank}_${item.subjectId}")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(180.dp)
        ) {
            // Bold stylized rank number peeking from the left edge of the poster
            Text(
                text = rank.toString(),
                style = MaterialTheme.typography.displayLarge.copy(
                    fontSize = if (rank >= 10) 58.sp else 72.sp,
                    lineHeight = if (rank >= 10) 58.sp else 72.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = (-3).sp,
                    shadow = Shadow(
                        color = CinemaRed.copy(alpha = 0.45f),
                        blurRadius = 12f
                    )
                ),
                color = if (rank <= 3) CinemaRed.copy(alpha = 0.92f) else Color.White.copy(alpha = 0.28f),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(bottom = 2.dp)
            )

            // Poster card offset to the right so the rank number sits cleanly beside it
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(116.dp)
                    .height(174.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(ObsidianElevated)
            ) {
                AsyncImage(
                    model = ImageRequest.Builder(LocalContext.current)
                        .data(item.posterUrl)
                        .crossfade(true)
                        .build(),
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                if (item.rating.isNotBlank() && item.rating != "0" && item.rating != "0.0") {
                    Surface(
                        color = Color.Black.copy(alpha = 0.74f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Star,
                                contentDescription = "Rating",
                                tint = CinemaGold,
                                modifier = Modifier.size(11.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = item.rating,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = TextPrimary
                            )
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = item.title,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
            color = TextPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 32.dp)
        )
    }
}

@Composable
private fun ZangetsuWideBackdropCard(
    item: MediaSummary,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        color = ObsidianElevated,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(0.6.dp, Color.White.copy(alpha = 0.08f)),
        modifier = Modifier
            .width(236.dp)
            .height(134.dp)
            .testTag("wide_backdrop_card_${item.subjectId}")
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(item.backdropUrl.ifBlank { item.posterUrl })
                    .crossfade(true)
                    .build(),
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color.Black.copy(alpha = 0.14f),
                            0.45f to Color.Black.copy(alpha = 0.26f),
                            1.0f to Color.Black.copy(alpha = 0.88f)
                        )
                    )
            )

            // Top-right gold rating badge or year pill
            val hasRating = item.rating.isNotBlank() && item.rating != "0" && item.rating != "0.0"
            if (hasRating || item.year.isNotBlank()) {
                Surface(
                    color = Color.Black.copy(alpha = 0.72f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    ) {
                        if (hasRating) {
                            Icon(
                                imageVector = Icons.Filled.Star,
                                contentDescription = "Rating",
                                tint = CinemaGold,
                                modifier = Modifier.size(11.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = item.rating,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = Color.White
                            )
                        } else {
                            Text(
                                text = item.year,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = Color.White
                            )
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        lineHeight = 18.sp
                    ),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val metaText = buildList {
                    item.genre.split(",")
                        .map { it.trim() }
                        .filter { it.isNotBlank() }
                        .take(2)
                        .forEach { add(it) }
                    if (item.year.isNotBlank()) add(item.year)
                }.joinToString(" · ")
                if (metaText.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = metaText,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.76f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * Exact full-bleed Zangetsu Hero Slide matching screenshots 1 & 2:
 * - Full-bleed poster/backdrop from y=0 with smooth gradient melting into ObsidianBg
 * - Centered stylized title, spaced uppercase genre + episode count metadata, and single white "View Details" pill
 */
@Composable
private fun ZangetsuFullBleedHeroSlide(
    item: MediaSummary,
    onViewDetails: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .clickable(onClick = onViewDetails)
    ) {
        AsyncImage(
            model = ImageRequest.Builder(LocalContext.current)
                .data(item.backdropUrl.ifBlank { item.posterUrl })
                .crossfade(true)
                .build(),
            contentDescription = item.title,
            contentScale = ContentScale.Crop,
            alignment = Alignment.TopCenter,
            modifier = Modifier.fillMaxSize()
        )

        // Seamless vertical fade melting hero into #0B0B0F
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to ObsidianBg.copy(alpha = 0.34f),
                        0.28f to Color.Transparent,
                        0.60f to ObsidianBg.copy(alpha = 0.72f),
                        0.88f to ObsidianBg.copy(alpha = 0.96f),
                        1.0f to ObsidianBg
                    )
                )
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 24.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.displayLarge.copy(
                    fontSize = 29.sp,
                    lineHeight = 32.sp,
                    letterSpacing = (-0.6).sp,
                    fontWeight = FontWeight.ExtraBold,
                    shadow = Shadow(
                        color = Color.Black.copy(alpha = 0.85f),
                        blurRadius = 14f
                    )
                ),
                color = Color.White,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(10.dp))

            val metaParts = buildList {
                item.genre.split(",")
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
                    .take(2)
                    .forEach { add(it) }
                if (item.episodeCount != null && item.episodeCount > 0) {
                    val unit = if (item.episodeCount == 1) "EPISODE" else "EPISODES"
                    add("${item.episodeCount} $unit")
                } else if (item.year.isNotBlank()) {
                    add(item.year)
                }
                if (isEmpty()) add(if (item.isSeries) "SERIES" else "MOVIE")
            }

            Text(
                text = metaParts.joinToString("  ·  ").uppercase(),
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 11.sp,
                    letterSpacing = 1.6.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = Color.White.copy(alpha = 0.86f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(18.dp))

            Button(
                onClick = onViewDetails,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.White,
                    contentColor = ObsidianBg
                ),
                shape = RoundedCornerShape(50),
                contentPadding = PaddingValues(horizontal = 30.dp, vertical = 0.dp),
                modifier = Modifier
                    .height(48.dp)
                    .widthIn(min = 164.dp)
                    .testTag("hero_play_button")
            ) {
                Text(
                    text = "View Details",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                )
            }
        }
    }
}

@Composable
private fun ZangetsuShortcutPillCard(
    label: String,
    icon: ImageVector,
    artworkUrl: String?,
    tintOverlay: Color,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = ObsidianSurface,
        border = BorderStroke(0.6.dp, Color.White.copy(alpha = 0.10f)),
        modifier = modifier
            .height(50.dp)
            .testTag(testTag)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (!artworkUrl.isNullOrBlank()) {
                AsyncImage(
                    model = artworkUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(tintOverlay)
            )
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.5.sp
                    ),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun ZangetsuContinueCard(
    entry: WatchHistoryEntity,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        color = ObsidianElevated,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .width(198.dp)
            .height(112.dp)
            .testTag("continue_card_${entry.historyId}")
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            AsyncImage(
                model = entry.posterUrl,
                contentDescription = entry.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.84f))
                        )
                    )
            )

            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 10.dp, end = 10.dp, bottom = 10.dp)
            ) {
                Text(
                    text = entry.title,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val pct = (entry.progressFraction * 100).toInt().coerceIn(0, 100)
                val subText = if (entry.isSeries && entry.season > 0) {
                    "S${entry.season} E${entry.episode} · $pct% watched"
                } else {
                    "$pct% watched"
                }
                Text(
                    text = subText,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.78f),
                    maxLines = 1
                )
            }

            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(4.dp)
                    .background(Color.White.copy(alpha = 0.25f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(entry.progressFraction.coerceIn(0.03f, 1f))
                        .height(4.dp)
                        .background(CinemaRed)
                )
            }
        }
    }
}

@Composable
private fun ZangetsuStreamingServiceCard(
    service: StreamingServiceItem,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = Color(service.brandColorHex),
        border = BorderStroke(0.6.dp, ObsidianCardBorder),
        modifier = Modifier
            .width(126.dp)
            .height(68.dp)
            .testTag("streaming_service_${service.providerId}")
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.White.copy(alpha = 0.08f), Color.Black.copy(alpha = 0.24f))
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            AsyncImage(
                model = service.logoUrl,
                contentDescription = service.name,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(10.dp))
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ZangetsuScheduleSheet(
    state: ScheduleSheetState,
    onOpenContinueWatching: () -> Unit,
    onOpenWatchlist: () -> Unit,
    onSelectItem: (MediaSummary) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val timeFormatter = remember { SimpleDateFormat("EEE, h:mm a", Locale.getDefault()) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ObsidianSurface,
        contentColor = TextPrimary,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 20.dp)
        ) {
            Text(
                text = "Schedule & lists",
                style = MaterialTheme.typography.headlineMedium,
                color = TextPrimary
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    onClick = onOpenContinueWatching,
                    shape = RoundedCornerShape(12.dp),
                    color = ObsidianElevated,
                    border = BorderStroke(0.6.dp, ObsidianCardBorder),
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("Continue Watching", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                    }
                }
                Surface(
                    onClick = onOpenWatchlist,
                    shape = RoundedCornerShape(12.dp),
                    color = ObsidianElevated,
                    border = BorderStroke(0.6.dp, ObsidianCardBorder),
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("My Watchlist", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "Upcoming Airing Schedule",
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary
            )
            Spacer(modifier = Modifier.height(10.dp))

            when {
                state.isLoading -> {
                    Box(
                        modifier = Modifier.fillMaxWidth().height(200.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = CinemaRed)
                    }
                }
                state.items.isEmpty() -> {
                    Box(
                        modifier = Modifier.fillMaxWidth().height(120.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = state.errorMessage ?: "No schedule available.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().height(340.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(state.items, key = { "${it.media.subjectId}_${it.episode}" }) { row: AiringScheduleItem ->
                            Surface(
                                onClick = { onSelectItem(row.media) },
                                shape = RoundedCornerShape(14.dp),
                                color = ObsidianElevated,
                                border = BorderStroke(0.6.dp, ObsidianCardBorder)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AsyncImage(
                                        model = row.media.posterUrl,
                                        contentDescription = row.media.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .width(46.dp)
                                            .height(64.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = row.media.title,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = "Episode ${row.episode} · ${timeFormatter.format(Date(row.airingAtEpochSec * 1000L))}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = CinemaRed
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
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ZangetsuGenresSheet(
    state: GenreSheetState,
    onSelectGenre: (String) -> Unit,
    onSelectItem: (MediaSummary) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val genres = remember {
        listOf(
            "Action", "Adventure", "Comedy", "Drama", "Fantasy",
            "Horror", "Mystery", "Romance", "Sci-Fi", "Thriller"
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ObsidianSurface,
        contentColor = TextPrimary,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 20.dp)
        ) {
            Text(
                text = "Browse by Genre",
                style = MaterialTheme.typography.headlineMedium,
                color = TextPrimary
            )
            Spacer(modifier = Modifier.height(10.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(genres) { genre ->
                    val selected = genre == state.selectedGenre
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectGenre(genre) },
                        label = { Text(genre) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CinemaRed,
                            selectedLabelColor = Color.White,
                            containerColor = ObsidianElevated,
                            labelColor = TextSecondary
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = ObsidianCardBorder,
                            selectedBorderColor = CinemaRed
                        )
                    )
                }
            }
            Spacer(modifier = Modifier.height(14.dp))

            when {
                state.isLoading -> {
                    Box(
                        modifier = Modifier.fillMaxWidth().height(220.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = CinemaRed)
                    }
                }
                state.items.isEmpty() -> {
                    Box(
                        modifier = Modifier.fillMaxWidth().height(140.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = state.errorMessage ?: "Select a genre to browse.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                }
                else -> {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.fillMaxWidth().height(400.dp)
                    ) {
                        items(state.items, key = { it.subjectId }) { item ->
                            PosterCard(
                                item = item,
                                onClick = { onSelectItem(item) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SectionSeeAllSheet(
    section: HomeFeedSection,
    onDismiss: () -> Unit,
    onSelectItem: (MediaSummary) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ObsidianSurface,
        contentColor = TextPrimary,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 20.dp)
        ) {
            Text(
                text = section.title,
                style = MaterialTheme.typography.headlineMedium,
                color = TextPrimary
            )
            Spacer(modifier = Modifier.height(14.dp))
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxWidth().height(440.dp)
            ) {
                items(section.items, key = { it.subjectId }) { item ->
                    PosterCard(
                        item = item,
                        onClick = { onSelectItem(item) }
                    )
                }
            }
        }
    }
}

private data class StreamLanguageCardItem(
    val id: String,
    val languageName: String,
    val searchQuery: String,
    @DrawableRes val drawableRes: Int
)

private val streamLanguageCards = listOf(
    StreamLanguageCardItem("hindi", "Hindi", "Hindi", R.drawable.lang_poster_hindi),
    StreamLanguageCardItem("english", "English", "English", R.drawable.lang_poster_english),
    StreamLanguageCardItem("japanese", "Japanese", "Japanese", R.drawable.lang_poster_japanese),
    StreamLanguageCardItem("tamil", "Tamil", "Tamil", R.drawable.lang_poster_tamil),
    StreamLanguageCardItem("telugu", "Telugu", "Telugu", R.drawable.lang_poster_telugu),
    StreamLanguageCardItem("malayalam", "Malayalam", "Malayalam", R.drawable.lang_poster_malayalam),
    StreamLanguageCardItem("bengali", "Bengali", "Bengali", R.drawable.lang_poster_bengali),
    StreamLanguageCardItem("kannada", "Kannada", "Kannada", R.drawable.lang_poster_kannada),
    StreamLanguageCardItem("spanish", "Spanish", "Spanish", R.drawable.lang_poster_spanish),
    StreamLanguageCardItem("french", "French", "French", R.drawable.lang_poster_french)
)

@Composable
private fun StreamLanguagePosterCard(
    item: StreamLanguageCardItem,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = ObsidianElevated,
        border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.14f)),
        shadowElevation = 6.dp,
        modifier = Modifier
            .width(126.dp)
            .aspectRatio(3f / 4f)
            .testTag("language_poster_${item.id}")
    ) {
        AsyncImage(
            model = ImageRequest.Builder(LocalContext.current)
                .data(item.drawableRes)
                .crossfade(true)
                .build(),
            contentDescription = "Watch in ${item.languageName}",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
    }
}
