package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.MovieFilter
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.local.DownloadItemEntity
import com.example.data.local.DownloadStatus
import com.example.data.local.WatchHistoryEntity
import com.example.data.model.DetailResponse
import com.example.data.model.DetailTab
import com.example.data.model.EpisodeMetadata
import com.example.data.model.EpisodesResponse
import com.example.data.model.MediaSummary
import com.example.data.model.RichMediaExtras
import com.example.data.model.SeasonInfo
import com.example.data.repository.ApiResult
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.ErrorStatePanel
import com.example.ui.theme.CinemaEmerald
import com.example.ui.theme.CinemaRed
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianCardBorder
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.MovieBoxViewModel

@Composable
fun DetailScreen(
    subjectId: String,
    viewModel: MovieBoxViewModel,
    onBack: () -> Unit,
    onPlay: (subjectId: String, season: Int, episode: Int) -> Unit,
    onOpenRelated: (subjectId: String) -> Unit = {},
    onSearchAlternative: (String) -> Unit = {},
    onOpenDownloads: () -> Unit = {}
) {
    BackHandler(onBack = onBack)

    LaunchedEffect(subjectId) {
        viewModel.loadDetail(subjectId)
    }

    val context = LocalContext.current
    val uiState by viewModel.detailState.collectAsStateWithLifecycle()
    val effectivePlayId = uiState.playableSubjectId ?: subjectId
    val isInWatchlist by viewModel.observeIsInWatchlist(effectivePlayId).collectAsStateWithLifecycle(initialValue = false)
    val subjectHistory by viewModel.observeSubjectHistory(effectivePlayId).collectAsStateWithLifecycle(initialValue = emptyList())
    val allDownloads by viewModel.downloads.collectAsStateWithLifecycle()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .testTag("detail_screen")
    ) {
        when (val res = uiState.detailState) {
            is ApiResult.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = CinemaRed)
                }
            }
            is ApiResult.Error -> {
                Column(modifier = Modifier.fillMaxSize()) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .statusBarsPadding()
                            .padding(12.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        ErrorStatePanel(error = res, onRetry = { viewModel.loadDetail(subjectId, forceRefresh = true) })
                    }
                }
            }
            is ApiResult.Success -> {
                val detail = res.data
                val rootDlId = detail.subjectId?.takeIf { it.isNotBlank() } ?: subjectId
                val downloadMap = remember(allDownloads, rootDlId) {
                    allDownloads
                        .filter { it.rootSubjectId == rootDlId }
                        .associateBy { "${it.season}_${it.episode}" }
                }
                DetailContent(
                    detail = detail,
                    richExtras = uiState.richExtras,
                    isLoadingRichExtras = uiState.isLoadingRichExtras,
                    isInWatchlist = isInWatchlist,
                    isNotified = uiState.isNotified,
                    selectedSeason = uiState.selectedSeason,
                    selectedDubId = uiState.selectedDubSubjectId ?: effectivePlayId,
                    playableSubjectId = uiState.playableSubjectId,
                    isResolvingStream = uiState.isResolvingStreamSource,
                    streamMatchNotFound = uiState.streamMatchNotFound,
                    episodesResult = uiState.episodesState,
                    episodeMetadataBySeason = uiState.episodeMetadataBySeason,
                    resumeHistory = uiState.resumeHistory,
                    episodeHistoryMap = subjectHistory.associateBy { "${it.season}_${it.episode}" },
                    downloadMap = downloadMap,
                    onBack = onBack,
                    onPlay = { se, ep ->
                        val targetId = uiState.playableSubjectId
                        if (!targetId.isNullOrBlank()) {
                            onPlay(targetId, se, ep)
                        } else {
                            onSearchAlternative(detail.title.orEmpty())
                        }
                    },
                    onOpenRelated = onOpenRelated,
                    onSearchAlternative = { onSearchAlternative(detail.title.orEmpty()) },
                    onRetryEpisodes = { viewModel.loadDetail(subjectId, forceRefresh = true) },
                    onToggleWatchlist = {
                        viewModel.toggleWatchlist(
                            MediaSummary(
                                subjectId = effectivePlayId,
                                title = detail.title.orEmpty(),
                                posterUrl = detail.cover.orEmpty(),
                                rating = detail.imdbRating.orEmpty(),
                                year = detail.releaseDate?.take(4).orEmpty(),
                                isSeries = detail.isSeries,
                                genre = detail.genre.orEmpty(),
                                detailPath = detail.detailPath,
                                description = detail.description.orEmpty()
                            ),
                            isInWatchlist
                        )
                    },
                    onToggleNotify = {
                        val willEnable = !uiState.isNotified
                        viewModel.toggleNotifyForDetail(subjectId)
                        Toast.makeText(
                            context,
                            if (willEnable) "Release alerts enabled for ${detail.title.orEmpty()}" else "Release alerts disabled",
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                    onShare = {
                        val shareText = buildString {
                            append(detail.title.orEmpty())
                            if (uiState.richExtras.externalWebUrl.isNotBlank()) {
                                append("\n")
                                append(uiState.richExtras.externalWebUrl)
                            }
                        }.trim()
                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                            putExtra(Intent.EXTRA_TEXT, shareText)
                            type = "text/plain"
                        }
                        runCatching {
                            context.startActivity(Intent.createChooser(sendIntent, "Share ${detail.title.orEmpty()}"))
                        }
                    },
                    onOpenWeb = {
                        val url = uiState.richExtras.externalWebUrl.ifBlank {
                            "https://www.google.com/search?q=${Uri.encode(detail.title.orEmpty())}"
                        }
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                        }
                    },
                    onSelectDub = { dubId -> viewModel.selectDubOption(dubId) },
                    onSelectSeason = { season -> viewModel.selectSeason(season) },
                    onDownloadSingle = { se, ep ->
                        val streamTarget = uiState.playableSubjectId
                        if (streamTarget.isNullOrBlank()) {
                            onSearchAlternative(detail.title.orEmpty())
                        } else {
                            val existing = downloadMap["${if (detail.isSeries) se else 0}_${if (detail.isSeries) ep else 0}"]
                            when (existing?.status) {
                                DownloadStatus.COMPLETED -> onOpenDownloads()
                                DownloadStatus.DOWNLOADING, DownloadStatus.PREPARING, DownloadStatus.QUEUED ->
                                    viewModel.pauseDownload(existing.downloadId)
                                DownloadStatus.PAUSED, DownloadStatus.FAILED ->
                                    viewModel.resumeOrRetryDownload(existing.downloadId)
                                else -> viewModel.enqueueDownload(
                                    rootSubjectId = rootDlId,
                                    streamSubjectId = streamTarget,
                                    title = detail.title.orEmpty(),
                                    posterUrl = detail.cover.orEmpty(),
                                    isSeries = detail.isSeries,
                                    season = se,
                                    episode = ep
                                )
                            }
                        }
                    },
                    onDownloadSeason = { season, episodeCount ->
                        val streamTarget = uiState.playableSubjectId
                        if (!streamTarget.isNullOrBlank()) {
                            viewModel.enqueueSeasonDownloads(
                                rootSubjectId = rootDlId,
                                streamSubjectId = streamTarget,
                                title = detail.title.orEmpty(),
                                posterUrl = detail.cover.orEmpty(),
                                season = season,
                                episodeCount = episodeCount
                            )
                            onOpenDownloads()
                        }
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DetailContent(
    detail: DetailResponse,
    richExtras: RichMediaExtras,
    isLoadingRichExtras: Boolean,
    isInWatchlist: Boolean,
    isNotified: Boolean,
    selectedSeason: Int,
    selectedDubId: String,
    playableSubjectId: String?,
    isResolvingStream: Boolean,
    streamMatchNotFound: Boolean,
    episodesResult: ApiResult<EpisodesResponse>?,
    episodeMetadataBySeason: Map<Int, Map<Int, EpisodeMetadata>>,
    resumeHistory: WatchHistoryEntity?,
    episodeHistoryMap: Map<String, WatchHistoryEntity>,
    downloadMap: Map<String, DownloadItemEntity>,
    onBack: () -> Unit,
    onPlay: (season: Int, episode: Int) -> Unit,
    onOpenRelated: (String) -> Unit,
    onSearchAlternative: () -> Unit,
    onRetryEpisodes: () -> Unit,
    onToggleWatchlist: () -> Unit,
    onToggleNotify: () -> Unit,
    onShare: () -> Unit,
    onOpenWeb: () -> Unit,
    onSelectDub: (String) -> Unit,
    onSelectSeason: (Int) -> Unit,
    onDownloadSingle: (season: Int, episode: Int) -> Unit,
    onDownloadSeason: (season: Int, episodeCount: Int) -> Unit
) {
    val hasSeriesData = detail.isSeries ||
        !detail.seasons.isNullOrEmpty() ||
        ((episodesResult as? ApiResult.Success)?.data?.seasons?.isNotEmpty() == true)

    val effectiveSeasons = ((episodesResult as? ApiResult.Success)?.data?.seasons
        ?.takeIf { it.isNotEmpty() }
        ?: detail.seasons.orEmpty())

    val tabs = remember(hasSeriesData) {
        if (hasSeriesData) {
            listOf(DetailTab.EPISODES, DetailTab.CAST, DetailTab.RELATIONS, DetailTab.DETAILS)
        } else {
            listOf(DetailTab.CAST, DetailTab.RELATIONS, DetailTab.DETAILS)
        }
    }
    var activeTab by remember(detail.subjectId, hasSeriesData) {
        mutableStateOf(if (hasSeriesData) DetailTab.EPISODES else DetailTab.DETAILS)
    }
    var synopsisExpanded by remember(detail.subjectId) { mutableStateOf(false) }

    val chunkSize = 100
    var selectedChunk by remember(selectedSeason, detail.subjectId) {
        val resumeEp = resumeHistory?.takeIf { it.season == selectedSeason }?.episode ?: 1
        mutableIntStateOf(((resumeEp - 1).coerceAtLeast(0)) / chunkSize)
    }

    val heroSe = resumeHistory?.season?.takeIf { it > 0 } ?: selectedSeason.coerceAtLeast(1)
    val heroEp = resumeHistory?.episode?.takeIf { it > 0 } ?: 1
    val heroDownloadKey = if (hasSeriesData) "${heroSe}_${heroEp}" else "0_0"
    val heroDownloadItem = downloadMap[heroDownloadKey]

    val heroImageUrl = detail.cover?.takeIf { it.isNotBlank() } ?: richExtras.bannerUrl
    val dubs = remember(detail.dubs) { detail.dubs.orEmpty().filter { !it.subjectId.isNullOrBlank() } }
    val stickyHeaderIndex = if (!hasSeriesData && dubs.size > 1) 3 else 2

    val listState = rememberLazyListState()
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val density = LocalDensity.current
    val statusBarPx = with(density) { statusBarTop.roundToPx() }

    val isHeaderPinned by remember(listState, stickyHeaderIndex, statusBarPx) {
        derivedStateOf {
            if (listState.firstVisibleItemIndex >= stickyHeaderIndex) {
                true
            } else {
                val stickyInfo = listState.layoutInfo.visibleItemsInfo
                    .firstOrNull { it.key == "sticky_detail_controls" }
                stickyInfo != null && stickyInfo.offset <= statusBarPx
            }
        }
    }
    val pinnedTopPadding by animateDpAsState(
        targetValue = if (isHeaderPinned) statusBarTop else 4.dp,
        animationSpec = tween(durationMillis = 160),
        label = "sticky_header_top_pad"
    )

    // Keep the pinned header cleanly at Episode 1 / top of tab when switching season or tab while scrolled down
    LaunchedEffect(activeTab, selectedSeason, selectedChunk) {
        if (listState.firstVisibleItemIndex > stickyHeaderIndex) {
            listState.scrollToItem(stickyHeaderIndex)
        }
    }

    val activeSeasonInfo: SeasonInfo? = effectiveSeasons.firstOrNull { it.season == selectedSeason }
        ?: effectiveSeasons.firstOrNull()
    val activeEpCount = activeSeasonInfo?.episodeCount?.coerceAtLeast(1) ?: 0

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding(),
        contentPadding = PaddingValues(bottom = 32.dp)
    ) {
        // 1. Full-Bleed Hero Backdrop with Bottom-Anchored Title & Compact Meta Row
        item(key = "hero_header") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(310.dp)
            ) {
                AsyncImage(
                    model = ImageRequest.Builder(LocalContext.current)
                        .data(heroImageUrl)
                        .crossfade(true)
                        .build(),
                    contentDescription = detail.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                // Smooth cinematic gradient fading cleanly into ObsidianBg
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colorStops = arrayOf(
                                    0.0f to Color.Black.copy(alpha = 0.45f),
                                    0.35f to Color.Transparent,
                                    0.68f to ObsidianBg.copy(alpha = 0.72f),
                                    0.92f to ObsidianBg.copy(alpha = 0.96f),
                                    1.0f to ObsidianBg
                                )
                            )
                        )
                )

                // Top-left circular back button
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .statusBarsPadding()
                        .padding(14.dp)
                        .align(Alignment.TopStart)
                        .size(42.dp)
                        .background(Color.Black.copy(alpha = 0.50f), CircleShape)
                        .testTag("detail_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }

                // Bottom-anchored Title & single-line Zangetsu Meta Strip
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = detail.title.orEmpty(),
                        style = MaterialTheme.typography.headlineLarge.copy(
                            fontSize = 30.sp,
                            lineHeight = 34.sp,
                            fontWeight = FontWeight.ExtraBold
                        ),
                        color = TextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(6.dp))

                    val metaParts = buildList {
                        detail.releaseDate?.take(4)?.takeIf { it.isNotBlank() }?.let { add(it) }
                        if (hasSeriesData && effectiveSeasons.isNotEmpty()) {
                            val totalEps = effectiveSeasons.sumOf { it.episodeCount }
                            add(if (effectiveSeasons.size == 1) "1 Season" else "${effectiveSeasons.size} Seasons")
                            if (totalEps > 0) add("$totalEps Episodes")
                        } else {
                            val durMin = (detail.duration?.toIntOrNull() ?: 0) / 60
                            if (durMin > 0) add("$durMin min")
                            detail.imdbRating?.takeIf { it.isNotBlank() && it != "0" }?.let { add("★ $it") }
                        }
                        if (richExtras.status.isNotBlank()) {
                            add(richExtras.status)
                        }
                    }
                    if (metaParts.isNotEmpty()) {
                        Text(
                            text = metaParts.joinToString("  •  "),
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp),
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // 2. Stacked Full-Width Play (White) & Download (Dark) Buttons + Genres + Synopsis + Credits + 4 Quick Actions
        item(key = "actions_and_overview") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            ) {
                Spacer(modifier = Modifier.height(10.dp))

                // Primary White Full-Width Play Button
                val playLabel = when {
                    isResolvingStream -> "Finding Stream…"
                    streamMatchNotFound -> "Search CineStream"
                    resumeHistory != null && hasSeriesData -> "Resume S${resumeHistory.season} E${resumeHistory.episode}"
                    hasSeriesData -> "Play S$heroSe E$heroEp"
                    resumeHistory != null && resumeHistory.positionMs > 5000L -> "Resume Movie"
                    else -> "Play Movie"
                }
                Button(
                    enabled = !isResolvingStream,
                    onClick = {
                        if (playableSubjectId == null) {
                            onSearchAlternative()
                        } else if (hasSeriesData) {
                            onPlay(heroSe, heroEp)
                        } else {
                            onPlay(0, 0)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = Color.Black,
                        disabledContainerColor = Color.White.copy(alpha = 0.6f),
                        disabledContentColor = Color.Black
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("detail_play_button")
                ) {
                    if (isResolvingStream) {
                        CircularProgressIndicator(
                            color = Color.Black,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = null,
                            tint = Color.Black,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = playLabel,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = Color.Black
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Secondary Dark Full-Width Download Button
                val downloadLabel = when (heroDownloadItem?.status) {
                    DownloadStatus.COMPLETED -> if (hasSeriesData) "Downloaded S$heroSe E$heroEp" else "Downloaded"
                    DownloadStatus.DOWNLOADING -> "Downloading ${(heroDownloadItem.progressFraction * 100).toInt()}%"
                    DownloadStatus.QUEUED, DownloadStatus.PREPARING -> "Preparing Download…"
                    DownloadStatus.PAUSED -> "Resume Download"
                    DownloadStatus.FAILED -> "Retry Download"
                    else -> if (hasSeriesData) "Download S$heroSe E$heroEp" else "Download Movie"
                }
                Button(
                    enabled = !isResolvingStream && (!playableSubjectId.isNullOrBlank() || heroDownloadItem != null),
                    onClick = {
                        if (hasSeriesData) onDownloadSingle(heroSe, heroEp) else onDownloadSingle(0, 0)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ObsidianElevated,
                        contentColor = Color.White,
                        disabledContainerColor = ObsidianSurface,
                        disabledContentColor = TextMuted
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("detail_download_button")
                ) {
                    when (heroDownloadItem?.status) {
                        DownloadStatus.COMPLETED -> Icon(
                            imageVector = Icons.Filled.DownloadDone,
                            contentDescription = null,
                            tint = CinemaEmerald,
                            modifier = Modifier.size(20.dp)
                        )
                        DownloadStatus.DOWNLOADING, DownloadStatus.PREPARING, DownloadStatus.QUEUED -> CircularProgressIndicator(
                            color = CinemaRed,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                        else -> Icon(
                            imageVector = Icons.Outlined.Download,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = downloadLabel,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = if (heroDownloadItem?.status == DownloadStatus.COMPLETED) CinemaEmerald else Color.White
                    )
                }

                // Genre Bullet Line
                if (!detail.genre.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = detail.genre.split(",").map { it.trim() }.filter { it.isNotBlank() }.joinToString("  •  "),
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp),
                        color = TextSecondary
                    )
                }

                // Expandable Synopsis with Red "Read more"
                if (!detail.description.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = detail.description,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 14.sp,
                            lineHeight = 20.sp
                        ),
                        color = Color(0xFFD2D2DC),
                        maxLines = if (synopsisExpanded) Int.MAX_VALUE else 4,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (detail.description.length > 130) {
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = if (synopsisExpanded) "Show less" else "Read more",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = CinemaRed,
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .clickable { synopsisExpanded = !synopsisExpanded }
                                .padding(vertical = 2.dp)
                                .testTag("detail_synopsis_toggle")
                        )
                    }
                }

                // Starring & Creators Credits
                if (richExtras.cast.isNotEmpty() || richExtras.creators.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    if (richExtras.cast.isNotEmpty()) {
                        val topStarring = richExtras.cast.take(3).joinToString(", ") { it.name }
                        val hasMoreCast = richExtras.cast.size > 3
                        Text(
                            text = buildAnnotatedString {
                                withStyle(SpanStyle(color = TextMuted)) {
                                    append("Starring: ")
                                }
                                withStyle(SpanStyle(color = TextSecondary)) {
                                    append(topStarring)
                                    if (hasMoreCast) append("... ")
                                }
                                if (hasMoreCast) {
                                    withStyle(SpanStyle(color = CinemaRed, fontWeight = FontWeight.SemiBold)) {
                                        append("more")
                                    }
                                }
                            },
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .clickable { activeTab = DetailTab.CAST }
                                .padding(vertical = 2.dp)
                        )
                    }
                    if (richExtras.creators.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = buildAnnotatedString {
                                withStyle(SpanStyle(color = TextMuted)) {
                                    append("Creators: ")
                                }
                                withStyle(SpanStyle(color = TextSecondary)) {
                                    append(richExtras.creators.joinToString(", "))
                                }
                            },
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // 4-Icon Quick Action Bar (My List, Notify, Share, Web)
                ZangetsuQuickActionsRow(
                    isInWatchlist = isInWatchlist,
                    isNotified = isNotified,
                    hasWebUrl = true,
                    onToggleWatchlist = onToggleWatchlist,
                    onToggleNotify = onToggleNotify,
                    onShare = onShare,
                    onOpenWeb = onOpenWeb
                )
            }
        }

        // For Movies with multiple dubs, show Audio Dubs right above the tab bar
        if (!hasSeriesData && dubs.size > 1) {
            item(key = "movie_audio_dubs") {
                AudioDubsBlock(
                    dubs = dubs,
                    selectedDubId = selectedDubId,
                    onSelectDub = onSelectDub,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                )
            }
        }

        // 3. Sticky Header: Tab Bar + Audio Dubs + Seasons & Episodes + Season Selector
        // Pins cleanly below the status bar when scrolled down so only the episode list scrolls underneath
        stickyHeader(key = "sticky_detail_controls") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ObsidianBg)
                    .padding(top = pinnedTopPadding)
            ) {
                ZangetsuDetailTabBar(
                    tabs = tabs,
                    selectedTab = activeTab,
                    onSelectTab = { activeTab = it }
                )

                if (activeTab == DetailTab.EPISODES) {
                    if (dubs.size > 1) {
                        AudioDubsBlock(
                            dubs = dubs,
                            selectedDubId = selectedDubId,
                            onSelectDub = onSelectDub,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 2.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Tv,
                                contentDescription = null,
                                tint = CinemaRed,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Seasons & Episodes",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = TextPrimary
                            )
                        }
                        if (isResolvingStream) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(
                                    color = CinemaRed,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Matching…",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                            }
                        } else if (!playableSubjectId.isNullOrBlank() && activeSeasonInfo != null && activeSeasonInfo.episodeCount > 0) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onDownloadSeason(activeSeasonInfo.season, activeSeasonInfo.episodeCount) }
                                    .padding(horizontal = 6.dp, vertical = 6.dp)
                                    .testTag("detail_download_season_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Download,
                                    contentDescription = null,
                                    tint = CinemaRed,
                                    modifier = Modifier.size(17.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Download All",
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = CinemaRed
                                )
                            }
                        }
                    }

                    if (effectiveSeasons.isNotEmpty() && activeSeasonInfo != null) {
                        Spacer(modifier = Modifier.height(10.dp))
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.testTag("season_selector_row")
                        ) {
                            items(effectiveSeasons, key = { it.season }) { season ->
                                val isSel = season.season == activeSeasonInfo.season
                                Surface(
                                    color = if (isSel) CinemaRed else ObsidianSurface,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(
                                        1.dp,
                                        if (isSel) CinemaRed else ObsidianCardBorder
                                    ),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { onSelectSeason(season.season) }
                                        .testTag("season_chip_${season.season}")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                    ) {
                                        Text(
                                            text = "Season ${season.season}",
                                            style = MaterialTheme.typography.labelLarge.copy(
                                                fontSize = 13.5.sp,
                                                fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium
                                            ),
                                            color = if (isSel) Color.White else TextPrimary
                                        )
                                        Spacer(modifier = Modifier.width(7.dp))
                                        Surface(
                                            color = if (isSel) Color.Black.copy(alpha = 0.24f) else ObsidianElevated,
                                            shape = RoundedCornerShape(5.dp)
                                        ) {
                                            Text(
                                                text = "${season.episodeCount} EP",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Medium
                                                ),
                                                color = if (isSel) Color.White else TextSecondary,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Chunk range selector for long-running anime (>100 eps in a season)
                        if (activeEpCount > chunkSize) {
                            val totalChunks = ((activeEpCount - 1) / chunkSize) + 1
                            val safeChunk = selectedChunk.coerceIn(0, totalChunks - 1)
                            Spacer(modifier = Modifier.height(6.dp))
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                items(totalChunks) { chunkIdx ->
                                    val start = chunkIdx * chunkSize + 1
                                    val end = minOf(activeEpCount, (chunkIdx + 1) * chunkSize)
                                    val isSelectedChunk = chunkIdx == safeChunk
                                    FilterChip(
                                        selected = isSelectedChunk,
                                        onClick = { selectedChunk = chunkIdx },
                                        label = { Text("EP $start–$end") },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = ObsidianElevated,
                                            selectedLabelColor = Color.White,
                                            containerColor = ObsidianSurface,
                                            labelColor = TextSecondary
                                        ),
                                        border = FilterChipDefaults.filterChipBorder(
                                            enabled = true,
                                            selected = isSelectedChunk,
                                            borderColor = ObsidianCardBorder,
                                            selectedBorderColor = Color.White.copy(alpha = 0.45f)
                                        )
                                    )
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }

                if (isHeaderPinned) {
                    HorizontalDivider(
                        color = ObsidianCardBorder.copy(alpha = 0.7f),
                        thickness = 0.75.dp
                    )
                }
            }
        }

        // 4. Active Tab Scrollable Content
        when (activeTab) {
            DetailTab.EPISODES -> {
                if (streamMatchNotFound) {
                    item(key = "stream_match_notice") {
                        Surface(
                            color = ObsidianSurface,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, ObsidianCardBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Stream link needs manual pick",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = TextPrimary
                                    )
                                    Text(
                                        text = "Tap Search to browse matching streams.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                }
                                TextButton(
                                    onClick = onSearchAlternative,
                                    modifier = Modifier.testTag("episodes_search_moviebox_button")
                                ) {
                                    Icon(
                                        Icons.Filled.Search,
                                        contentDescription = null,
                                        tint = CinemaRed,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Search", color = CinemaRed)
                                }
                            }
                        }
                    }
                }

                when {
                    effectiveSeasons.isNotEmpty() && activeSeasonInfo != null -> {
                        val epCount = activeEpCount
                        val seasonMetaMap = episodeMetadataBySeason[activeSeasonInfo.season].orEmpty()
                        val defaultRuntimeMin = ((detail.duration?.toIntOrNull() ?: 0) / 60).takeIf { it > 0 }

                        val rangeStart = if (epCount > chunkSize) {
                            selectedChunk.coerceIn(0, ((epCount - 1) / chunkSize)) * chunkSize + 1
                        } else 1
                        val rangeEnd = if (epCount > chunkSize) minOf(epCount, rangeStart + chunkSize - 1) else epCount
                        val visibleEpisodes = if (rangeEnd >= rangeStart) (rangeStart..rangeEnd).toList() else emptyList()

                        item(key = "episodes_list_top_pad") { Spacer(modifier = Modifier.height(4.dp)) }

                        items(visibleEpisodes, key = { "S${activeSeasonInfo.season}_E$it" }) { epNum ->
                            val epHistory = episodeHistoryMap["${activeSeasonInfo.season}_$epNum"]
                            val epDownload = downloadMap["${activeSeasonInfo.season}_$epNum"]
                            val maxRes = activeSeasonInfo.resolutions
                                ?.filter { it.epNum >= epNum }
                                ?.maxOfOrNull { it.resolution }
                            ZangetsuEpisodeCard(
                                season = activeSeasonInfo.season,
                                episode = epNum,
                                metadata = seasonMetaMap[epNum],
                                fallbackCoverUrl = heroImageUrl,
                                defaultDurationMin = defaultRuntimeMin,
                                maxResolution = maxRes,
                                history = epHistory,
                                downloadItem = epDownload,
                                canDownload = !playableSubjectId.isNullOrBlank(),
                                onClick = { onPlay(activeSeasonInfo.season, epNum) },
                                onDownloadClick = { onDownloadSingle(activeSeasonInfo.season, epNum) },
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 5.dp)
                            )
                        }
                    }
                    episodesResult is ApiResult.Loading || episodesResult == null -> {
                        item(key = "episodes_loading") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(28.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = CinemaRed, modifier = Modifier.size(28.dp))
                            }
                        }
                    }
                    episodesResult is ApiResult.Error -> {
                        item(key = "episodes_error") {
                            ErrorStatePanel(error = episodesResult, onRetry = onRetryEpisodes)
                        }
                    }
                    else -> {
                        item(key = "episodes_empty") {
                            EmptyStatePanel(
                                title = "No Episodes Available",
                                subtitle = "No season or episode listings were returned for this series yet.",
                                icon = Icons.Filled.Tv
                            )
                        }
                    }
                }
            }

            DetailTab.CAST -> {
                if (isLoadingRichExtras && richExtras.cast.isEmpty()) {
                    item(key = "cast_loading") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(36.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = CinemaRed, modifier = Modifier.size(28.dp))
                        }
                    }
                } else if (richExtras.cast.isEmpty()) {
                    item(key = "cast_empty") {
                        Box(modifier = Modifier.padding(top = 16.dp)) {
                            EmptyStatePanel(
                                title = "No Cast Information",
                                subtitle = "Character and actor credits are not available for this title yet.",
                                icon = Icons.Filled.People
                            )
                        }
                    }
                } else {
                    item(key = "cast_spacer_top") { Spacer(modifier = Modifier.height(12.dp)) }
                    items(richExtras.cast, key = { it.id }) { member ->
                        CastMemberCard(
                            member = member,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            DetailTab.RELATIONS -> {
                if (isLoadingRichExtras && richExtras.relations.isEmpty()) {
                    item(key = "relations_loading") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(36.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = CinemaRed, modifier = Modifier.size(28.dp))
                        }
                    }
                } else if (richExtras.relations.isEmpty()) {
                    item(key = "relations_empty") {
                        Box(modifier = Modifier.padding(top = 16.dp)) {
                            EmptyStatePanel(
                                title = "No Related Titles",
                                subtitle = "Sequels, prequels, and related recommendations were not found.",
                                icon = Icons.Outlined.MovieFilter
                            )
                        }
                    }
                } else {
                    item(key = "relations_spacer_top") { Spacer(modifier = Modifier.height(12.dp)) }
                    items(richExtras.relations, key = { "${it.relationLabel}_${it.subjectId}" }) { rel ->
                        RelatedMediaCard(
                            item = rel,
                            onClick = { onOpenRelated(rel.subjectId) },
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            DetailTab.DETAILS -> {
                item(key = "details_info_section") {
                    Spacer(modifier = Modifier.height(14.dp))
                    DetailsInfoSection(
                        detail = detail,
                        richExtras = richExtras,
                        seasons = effectiveSeasons
                    )
                }
            }
        }
    }
}

@Composable
private fun AudioDubsBlock(
    dubs: List<com.example.data.model.DubOption>,
    selectedDubId: String,
    onSelectDub: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Filled.Language,
                contentDescription = null,
                tint = CinemaRed,
                modifier = Modifier.size(19.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Audio Dubs",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 16.5.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = TextPrimary
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(dubs, key = { it.subjectId!! }) { dub ->
                val dubId = dub.subjectId!!
                val selected = dubId == selectedDubId
                Surface(
                    color = if (selected) CinemaRed else ObsidianSurface,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(
                        1.dp,
                        if (selected) CinemaRed else ObsidianCardBorder
                    ),
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onSelectDub(dubId) }
                        .testTag("detail_dub_$dubId")
                ) {
                    Text(
                        text = dub.displayName,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontSize = 13.5.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                        ),
                        color = if (selected) Color.White else TextSecondary,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            }
        }
    }
}
