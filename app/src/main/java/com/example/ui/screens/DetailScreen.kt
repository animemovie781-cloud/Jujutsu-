package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.local.WatchHistoryEntity
import com.example.data.model.DetailResponse
import com.example.data.model.MediaSummary
import com.example.data.model.SeasonInfo
import com.example.data.repository.ApiResult
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.ErrorStatePanel
import com.example.ui.components.formatTimeMs
import com.example.data.local.DownloadItemEntity
import com.example.data.local.DownloadStatus
import com.example.ui.theme.CinemaEmerald
import com.example.ui.theme.CinemaGold
import com.example.ui.theme.CinemaRed
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianCardBorder
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.MovieBoxViewModel

@Composable
fun DetailScreen(
    subjectId: String,
    viewModel: MovieBoxViewModel,
    onBack: () -> Unit,
    onPlay: (subjectId: String, season: Int, episode: Int) -> Unit,
    onSearchAlternative: (String) -> Unit = {},
    onOpenDownloads: () -> Unit = {}
) {
    BackHandler(onBack = onBack)

    LaunchedEffect(subjectId) {
        viewModel.loadDetail(subjectId)
    }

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
                    isInWatchlist = isInWatchlist,
                    selectedSeason = uiState.selectedSeason,
                    selectedDubId = uiState.selectedDubSubjectId ?: effectivePlayId,
                    playableSubjectId = uiState.playableSubjectId,
                    isResolvingStream = uiState.isResolvingStreamSource,
                    streamMatchNotFound = uiState.streamMatchNotFound,
                    episodesResult = uiState.episodesState,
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
                    },
                    onOpenDownloads = onOpenDownloads
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DetailContent(
    detail: DetailResponse,
    isInWatchlist: Boolean,
    selectedSeason: Int,
    selectedDubId: String,
    playableSubjectId: String?,
    isResolvingStream: Boolean,
    streamMatchNotFound: Boolean,
    episodesResult: ApiResult<com.example.data.model.EpisodesResponse>?,
    resumeHistory: WatchHistoryEntity?,
    episodeHistoryMap: Map<String, WatchHistoryEntity>,
    downloadMap: Map<String, DownloadItemEntity>,
    onBack: () -> Unit,
    onPlay: (season: Int, episode: Int) -> Unit,
    onSearchAlternative: () -> Unit,
    onRetryEpisodes: () -> Unit,
    onToggleWatchlist: () -> Unit,
    onSelectDub: (String) -> Unit,
    onSelectSeason: (Int) -> Unit,
    onDownloadSingle: (season: Int, episode: Int) -> Unit,
    onDownloadSeason: (season: Int, episodeCount: Int) -> Unit,
    onOpenDownloads: () -> Unit
) {
    val chunkSize = 100
    var selectedChunk by remember(selectedSeason, detail.subjectId) {
        val resumeEp = resumeHistory?.takeIf { it.season == selectedSeason }?.episode ?: 1
        mutableIntStateOf(((resumeEp - 1).coerceAtLeast(0)) / chunkSize)
    }
    var newestFirst by remember(selectedSeason, detail.subjectId) { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 36.dp)
    ) {
        // Backdrop header
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(340.dp)
            ) {
                AsyncImage(
                    model = ImageRequest.Builder(LocalContext.current)
                        .data(detail.cover)
                        .crossfade(true)
                        .build(),
                    contentDescription = detail.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.5f),
                                    Color.Transparent,
                                    ObsidianBg.copy(alpha = 0.85f),
                                    ObsidianBg
                                )
                            )
                        )
                )
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .statusBarsPadding()
                        .padding(14.dp)
                        .align(Alignment.TopStart)
                        .background(Color.Black.copy(alpha = 0.55f), CircleShape)
                        .testTag("detail_back_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                }
            }
        }

        // Metadata & Actions
        item {
            Column(modifier = Modifier.padding(horizontal = 18.dp)) {
                Text(
                    text = detail.title.orEmpty(),
                    style = MaterialTheme.typography.headlineLarge,
                    color = TextPrimary
                )
                Spacer(modifier = Modifier.height(8.dp))

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(color = CinemaRed, shape = RoundedCornerShape(6.dp)) {
                        Text(
                            text = if (detail.isSeries) "SERIES" else "MOVIE",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    if (!detail.imdbRating.isNullOrBlank() && detail.imdbRating != "0") {
                        MetaPill(
                            icon = Icons.Filled.Star,
                            iconTint = CinemaGold,
                            text = "${detail.imdbRating} IMDb"
                        )
                    }
                    if (!detail.releaseDate.isNullOrBlank()) {
                        MetaPill(text = detail.releaseDate.take(4))
                    }
                    if (!detail.country.isNullOrBlank()) {
                        MetaPill(text = detail.country)
                    }
                    val durationSec = detail.duration?.toIntOrNull() ?: 0
                    if (durationSec > 0) {
                        MetaPill(
                            icon = Icons.Filled.Schedule,
                            text = "${durationSec / 60} min"
                        )
                    }
                    val loadedSeasons = (episodesResult as? ApiResult.Success)?.data?.seasons
                        ?.takeIf { it.isNotEmpty() }
                        ?: detail.seasons.orEmpty()
                    if (detail.isSeries && loadedSeasons.isNotEmpty()) {
                        val totalEps = loadedSeasons.sumOf { it.episodeCount }
                        val seasonLabel = if (loadedSeasons.size == 1) "1 Season" else "${loadedSeasons.size} Seasons"
                        MetaPill(
                            icon = Icons.Filled.Tv,
                            iconTint = CinemaRed,
                            text = if (totalEps > 0) "$seasonLabel • $totalEps Eps" else seasonLabel
                        )
                    }
                }

                if (!detail.genre.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = detail.genre.replace(",", " • "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = CinemaRed.copy(alpha = 0.9f)
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Primary Play / Resume + Watchlist Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val resumeLabel = when {
                        isResolvingStream -> "Finding Stream…"
                        streamMatchNotFound -> "Search CineStream"
                        resumeHistory != null && detail.isSeries ->
                            "Resume S${resumeHistory.season} E${resumeHistory.episode}"
                        resumeHistory != null && resumeHistory.positionMs > 5000L ->
                            "Resume (${formatTimeMs(resumeHistory.positionMs)})"
                        detail.isSeries -> "Watch S${selectedSeason.coerceAtLeast(1)} E1"
                        else -> "Play Movie"
                    }
                    Button(
                        enabled = !isResolvingStream,
                        onClick = {
                            if (playableSubjectId == null) {
                                onSearchAlternative()
                            } else if (detail.isSeries) {
                                val se = resumeHistory?.season?.takeIf { it > 0 } ?: selectedSeason.coerceAtLeast(1)
                                val ep = resumeHistory?.episode?.takeIf { it > 0 } ?: 1
                                onPlay(se, ep)
                            } else {
                                onPlay(0, 0)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = CinemaRed),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("detail_play_button")
                    ) {
                        if (isResolvingStream) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null)
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(resumeLabel, style = MaterialTheme.typography.labelLarge)
                    }

                    OutlinedButton(
                        onClick = onToggleWatchlist,
                        border = BorderStroke(1.dp, if (isInWatchlist) CinemaRed else ObsidianCardBorder),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (isInWatchlist) CinemaRed.copy(alpha = 0.14f) else ObsidianSurface,
                            contentColor = TextPrimary
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .height(50.dp)
                            .testTag("detail_watchlist_button")
                    ) {
                        Icon(
                            imageVector = if (isInWatchlist) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                            contentDescription = null,
                            tint = if (isInWatchlist) CinemaRed else TextPrimary
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isInWatchlist) "Saved" else "Watchlist")
                    }

                    if (!detail.isSeries) {
                        val movieDl = downloadMap["0_0"]
                        OutlinedButton(
                            onClick = { onDownloadSingle(0, 0) },
                            enabled = !playableSubjectId.isNullOrBlank(),
                            border = BorderStroke(
                                1.dp,
                                when (movieDl?.status) {
                                    DownloadStatus.COMPLETED -> CinemaEmerald
                                    DownloadStatus.FAILED -> CinemaRed
                                    else -> ObsidianCardBorder
                                }
                            ),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = ObsidianSurface,
                                contentColor = TextPrimary
                            ),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp),
                            modifier = Modifier
                                .height(50.dp)
                                .testTag("detail_download_button")
                        ) {
                            DownloadStatusBadge(item = movieDl)
                        }
                    }
                }

                // Synopsis
                if (!detail.description.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(18.dp))
                    Text("Synopsis", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = detail.description,
                        style = MaterialTheme.typography.bodyLarge,
                        color = TextSecondary
                    )
                }

                // Audio Dub Variants
                val dubs = detail.dubs.orEmpty().filter { !it.subjectId.isNullOrBlank() }
                if (dubs.size > 1) {
                    Spacer(modifier = Modifier.height(20.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Language, contentDescription = null, tint = CinemaRed, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Audio Dubs", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(dubs, key = { it.subjectId!! }) { dub ->
                            val dubId = dub.subjectId!!
                            val selected = dubId == selectedDubId
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectDub(dubId) },
                                modifier = Modifier.testTag("detail_dub_$dubId"),
                                label = {
                                    Text(
                                        text = dub.displayName,
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CinemaRed,
                                    selectedLabelColor = Color.White,
                                    containerColor = ObsidianSurface,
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
                }
            }
        }

        // Season & Episode Selector (Series)
        val hasSeriesData = detail.isSeries ||
            !detail.seasons.isNullOrEmpty() ||
            ((episodesResult as? ApiResult.Success)?.data?.seasons?.isNotEmpty() == true)

        if (hasSeriesData) {
            val effectiveSeasons = ((episodesResult as? ApiResult.Success)?.data?.seasons
                ?.takeIf { it.isNotEmpty() }
                ?: detail.seasons.orEmpty())

            item {
                Spacer(modifier = Modifier.height(24.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp)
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
                            style = MaterialTheme.typography.titleLarge,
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
                                "Matching stream…",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                    } else if (!playableSubjectId.isNullOrBlank() && effectiveSeasons.isNotEmpty()) {
                        val activeSe = effectiveSeasons.firstOrNull { it.season == selectedSeason }
                            ?: effectiveSeasons.first()
                        if (activeSe.episodeCount > 0) {
                            TextButton(
                                onClick = { onDownloadSeason(activeSe.season, activeSe.episodeCount) },
                                modifier = Modifier.testTag("detail_download_season_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Download,
                                    contentDescription = null,
                                    tint = CinemaRed,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Download All", color = CinemaRed)
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }

            if (streamMatchNotFound) {
                item {
                    Surface(
                        color = ObsidianSurface,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, ObsidianCardBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp)
                            .padding(bottom = 12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "Stream link needs manual pick",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = TextPrimary
                                )
                                Text(
                                    "Tap any episode or Search CineStream to browse matching streams.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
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
                effectiveSeasons.isNotEmpty() -> {
                    val activeSeasonInfo: SeasonInfo = effectiveSeasons.firstOrNull { it.season == selectedSeason }
                        ?: effectiveSeasons.first()
                    val epCount = activeSeasonInfo.episodeCount.coerceAtLeast(1)

                    // Horizontal Season Selector Chips (Always visible for 1 or more seasons)
                    item {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 18.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.testTag("season_selector_row")
                        ) {
                            items(effectiveSeasons, key = { it.season }) { season ->
                                val isSel = season.season == activeSeasonInfo.season
                                FilterChip(
                                    selected = isSel,
                                    onClick = { onSelectSeason(season.season) },
                                    label = {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(vertical = 4.dp)
                                        ) {
                                            Text(
                                                text = "Season ${season.season}",
                                                style = MaterialTheme.typography.labelLarge.copy(
                                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium
                                                )
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Surface(
                                                color = if (isSel) Color.Black.copy(alpha = 0.25f) else ObsidianElevated,
                                                shape = RoundedCornerShape(6.dp)
                                            ) {
                                                Text(
                                                    text = "${season.episodeCount} EP",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (isSel) Color.White else TextSecondary,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = CinemaRed,
                                        selectedLabelColor = Color.White,
                                        containerColor = ObsidianSurface,
                                        labelColor = TextPrimary
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = isSel,
                                        borderColor = ObsidianCardBorder,
                                        selectedBorderColor = CinemaRed
                                    ),
                                    modifier = Modifier.testTag("season_chip_${season.season}")
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                    }

                    // Active Season Banner Card showing current Season number, episode count & sort button
                    item {
                        Surface(
                            color = ObsidianSurface,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, ObsidianCardBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp)
                                .testTag("active_season_header")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Surface(
                                        color = CinemaRed.copy(alpha = 0.16f),
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text(
                                            text = "S${activeSeasonInfo.season}",
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                            color = CinemaRed,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            text = "Season ${activeSeasonInfo.season}",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = TextPrimary
                                        )
                                        Text(
                                            text = "$epCount ${if (epCount == 1) "Episode" else "Episodes"} available",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextSecondary
                                        )
                                    }
                                }

                                TextButton(
                                    onClick = { newestFirst = !newestFirst },
                                    modifier = Modifier.testTag("episode_sort_toggle")
                                ) {
                                    Icon(
                                        Icons.Filled.SwapVert,
                                        contentDescription = if (newestFirst) "Oldest first" else "Newest first",
                                        tint = if (newestFirst) CinemaRed else TextSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = if (newestFirst) "Newest" else "Ep 1–$epCount",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (newestFirst) CinemaRed else TextSecondary
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                    }

                    if (epCount > chunkSize) {
                        val totalChunks = ((epCount - 1) / chunkSize) + 1
                        val safeChunk = selectedChunk.coerceIn(0, totalChunks - 1)
                        item {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 18.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                items(totalChunks) { chunkIdx ->
                                    val start = chunkIdx * chunkSize + 1
                                    val end = minOf(epCount, (chunkIdx + 1) * chunkSize)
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
                                            selectedBorderColor = Color.White.copy(alpha = 0.5f)
                                        )
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                        }
                    }

                    val rangeStart = if (epCount > chunkSize) selectedChunk.coerceIn(0, ((epCount - 1) / chunkSize)) * chunkSize + 1 else 1
                    val rangeEnd = if (epCount > chunkSize) minOf(epCount, rangeStart + chunkSize - 1) else epCount
                    val visibleEpisodes = if (rangeEnd >= rangeStart) {
                        val list = (rangeStart..rangeEnd).toList()
                        if (newestFirst) list.asReversed() else list
                    } else emptyList()

                    items(visibleEpisodes, key = { "S${activeSeasonInfo.season}_E$it" }) { epNum ->
                        val epHistory = episodeHistoryMap["${activeSeasonInfo.season}_$epNum"]
                        val epDownload = downloadMap["${activeSeasonInfo.season}_$epNum"]
                        val maxRes = activeSeasonInfo.resolutions
                            ?.filter { it.epNum >= epNum }
                            ?.maxOfOrNull { it.resolution }
                        EpisodeRowCard(
                            season = activeSeasonInfo.season,
                            episode = epNum,
                            maxResolution = maxRes,
                            history = epHistory,
                            downloadItem = epDownload,
                            canDownload = !playableSubjectId.isNullOrBlank(),
                            onClick = { onPlay(activeSeasonInfo.season, epNum) },
                            onDownloadClick = { onDownloadSingle(activeSeasonInfo.season, epNum) },
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 5.dp)
                        )
                    }
                }
                episodesResult is ApiResult.Loading || episodesResult == null -> {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = CinemaRed, modifier = Modifier.size(28.dp))
                        }
                    }
                }
                episodesResult is ApiResult.Error -> {
                    item {
                        ErrorStatePanel(error = episodesResult, onRetry = onRetryEpisodes)
                    }
                }
                else -> {
                    item {
                        EmptyStatePanel(
                            title = "No Episodes Available",
                            subtitle = "No season or episode listings were returned for this series yet.",
                            icon = Icons.Filled.Tv
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MetaPill(
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    iconTint: Color = TextSecondary
) {
    Surface(
        color = ObsidianSurface,
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, ObsidianCardBorder)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(13.dp))
                Spacer(modifier = Modifier.width(4.dp))
            }
            Text(text = text, style = MaterialTheme.typography.labelMedium, color = TextPrimary)
        }
    }
}

@Composable
private fun DownloadStatusBadge(item: DownloadItemEntity?) {
    when (item?.status) {
        DownloadStatus.COMPLETED -> {
            Icon(
                imageVector = Icons.Filled.DownloadDone,
                contentDescription = "Downloaded",
                tint = CinemaEmerald,
                modifier = Modifier.size(22.dp)
            )
        }
        DownloadStatus.DOWNLOADING -> {
            CircularProgressIndicator(
                progress = { item.progressFraction.coerceAtLeast(0.05f) },
                color = CinemaRed,
                trackColor = ObsidianElevated,
                strokeWidth = 2.5.dp,
                modifier = Modifier.size(20.dp)
            )
        }
        DownloadStatus.PREPARING, DownloadStatus.QUEUED -> {
            CircularProgressIndicator(
                color = CinemaRed,
                strokeWidth = 2.dp,
                modifier = Modifier.size(20.dp)
            )
        }
        DownloadStatus.FAILED -> {
            Icon(
                imageVector = Icons.Outlined.ErrorOutline,
                contentDescription = "Retry download",
                tint = CinemaRed,
                modifier = Modifier.size(22.dp)
            )
        }
        else -> {
            Icon(
                imageVector = Icons.Outlined.Download,
                contentDescription = "Download",
                tint = TextSecondary,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
private fun EpisodeRowCard(
    season: Int,
    episode: Int,
    maxResolution: Int?,
    history: WatchHistoryEntity?,
    downloadItem: DownloadItemEntity?,
    canDownload: Boolean,
    onClick: () -> Unit,
    onDownloadClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = ObsidianSurface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, ObsidianCardBorder),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag("episode_item_S${season}_E${episode}")
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = ObsidianElevated,
                    shape = CircleShape,
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = "Play Episode $episode", tint = CinemaRed)
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Episode $episode",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val subtitle = buildString {
                        append("Season $season")
                        if (downloadItem?.status == DownloadStatus.COMPLETED) {
                            append(" • Offline ready")
                        } else if (downloadItem?.status == DownloadStatus.DOWNLOADING) {
                            append(" • Downloading ${(downloadItem.progressFraction * 100).toInt()}%")
                        } else if (history != null && history.positionMs > 5000L) {
                            append(" • Paused at ${formatTimeMs(history.positionMs)}")
                        }
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (downloadItem?.status == DownloadStatus.COMPLETED) CinemaEmerald else TextSecondary
                    )
                }
                if (maxResolution != null && maxResolution > 0) {
                    Surface(
                        color = ObsidianElevated,
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, ObsidianCardBorder)
                    ) {
                        Text(
                            text = if (maxResolution >= 2160) "4K" else "${maxResolution}p",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextPrimary,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                }
                IconButton(
                    onClick = onDownloadClick,
                    enabled = canDownload || downloadItem != null,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("episode_download_S${season}_E${episode}")
                ) {
                    DownloadStatusBadge(item = downloadItem)
                }
            }
            if (history != null && history.progressFraction > 0f) {
                LinearProgressIndicator(
                    progress = { history.progressFraction },
                    color = CinemaRed,
                    trackColor = ObsidianElevated,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                )
            }
        }
    }
}
