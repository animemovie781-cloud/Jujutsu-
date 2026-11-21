package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DownloadForOffline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.DownloadStatus
import com.example.data.model.CatalogSourceMode
import com.example.data.model.MediaSummary
import com.example.data.repository.ApiResult
import com.example.player.VideoCacheManager
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.PosterCard
import com.example.ui.components.formatTimeMs
import com.example.ui.theme.CinemaEmerald
import com.example.ui.theme.CinemaRed
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianCardBorder
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.ZangetsuAccentSoft
import com.example.ui.viewmodel.MovieBoxViewModel
import kotlinx.coroutines.launch
import java.util.Locale

// Screen 10: Watchlist
@Composable
fun WatchlistScreen(
    viewModel: MovieBoxViewModel,
    onBack: () -> Unit,
    onOpenDetail: (String) -> Unit,
    showBackButton: Boolean = true
) {
    if (showBackButton) {
        BackHandler(onBack = onBack)
    }
    val items by viewModel.watchlist.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .statusBarsPadding()
            .testTag("watchlist_screen")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (showBackButton) 8.dp else 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (showBackButton) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary)
                }
            }
            Text("My List", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
        }

        if (items.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                EmptyStatePanel(
                    title = "My List Is Empty",
                    subtitle = "Bookmark movies, series, and anime from any detail page to find them quickly here.",
                    icon = Icons.Filled.Bookmark
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 112.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 116.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                items(items, key = { it.subjectId }) { entry ->
                    Box {
                        PosterCard(
                            item = MediaSummary(
                                subjectId = entry.subjectId,
                                title = entry.title,
                                posterUrl = entry.posterUrl,
                                rating = entry.rating,
                                year = entry.year,
                                isSeries = entry.isSeries,
                                genre = entry.genre
                            ),
                            onClick = { onOpenDetail(entry.subjectId) }
                        )
                        IconButton(
                            onClick = { viewModel.removeFromWatchlist(entry.subjectId) },
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(bottom = 36.dp, end = 4.dp)
                                .size(32.dp)
                                .background(Color.Black.copy(alpha = 0.7f), CircleShape)
                        ) {
                            Icon(Icons.Filled.DeleteOutline, contentDescription = "Remove", tint = CinemaRed, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
    }
}

// Screen 11: Continue Watching
@Composable
fun ContinueWatchingScreen(
    viewModel: MovieBoxViewModel,
    onBack: () -> Unit,
    onResumePlay: (subjectId: String, season: Int, episode: Int) -> Unit,
    onOpenDetail: (String) -> Unit
) {
    BackHandler(onBack = onBack)
    val history by viewModel.watchHistory.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .statusBarsPadding()
            .testTag("continue_watching_screen")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary)
                }
                Text("Continue Watching", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
            }
            if (history.isNotEmpty()) {
                TextButton(onClick = { viewModel.clearWatchHistory() }) {
                    Text("Clear All", color = CinemaRed)
                }
            }
        }

        if (history.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                EmptyStatePanel(
                    title = "No Watch History Yet",
                    subtitle = "Your playback progress is saved automatically in Room whenever you watch.",
                    icon = Icons.Filled.History
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(history, key = { it.historyId }) { entry ->
                    Surface(
                        color = ObsidianSurface,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, ObsidianCardBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onResumePlay(entry.subjectId, entry.season, entry.episode) }
                    ) {
                        Column {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(96.dp)
                                        .height(64.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(ObsidianElevated)
                                ) {
                                    AsyncImage(
                                        model = entry.posterUrl,
                                        contentDescription = entry.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    Icon(
                                        Icons.Filled.PlayArrow,
                                        contentDescription = "Resume",
                                        tint = Color.White,
                                        modifier = Modifier
                                            .align(Alignment.Center)
                                            .background(CinemaRed.copy(alpha = 0.85f), CircleShape)
                                            .padding(4.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { onOpenDetail(entry.subjectId) }
                                ) {
                                    Text(
                                        text = entry.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val sub = buildString {
                                        if (entry.isSeries && entry.season > 0) append("S${entry.season} E${entry.episode} • ")
                                        append("${formatTimeMs(entry.positionMs)}")
                                        if (entry.durationMs > 0L) append(" / ${formatTimeMs(entry.durationMs)}")
                                    }
                                    Text(text = sub, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                                }
                                IconButton(onClick = { viewModel.deleteHistoryItem(entry.historyId) }) {
                                    Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete history", tint = TextSecondary)
                                }
                            }
                            LinearProgressIndicator(
                                progress = { entry.progressFraction },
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
        }
    }
}

// Screen 12: Profile
@Composable
fun ProfileScreen(
    viewModel: MovieBoxViewModel,
    onOpenWatchlist: () -> Unit,
    onOpenContinueWatching: () -> Unit,
    onOpenDownloads: () -> Unit = {},
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val watchlist by viewModel.watchlist.collectAsStateWithLifecycle()
    val history by viewModel.watchHistory.collectAsStateWithLifecycle()
    val activeMode by viewModel.catalogSourceMode.collectAsStateWithLifecycle()
    val downloads by viewModel.downloads.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .statusBarsPadding()
            .testTag("profile_screen"),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text("Profile", style = MaterialTheme.typography.headlineLarge, color = TextPrimary)
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
                border = BorderStroke(1.dp, ObsidianCardBorder),
                shape = RoundedCornerShape(18.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_profile_avatar),
                        contentDescription = "Profile Avatar",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(68.dp)
                            .clip(CircleShape)
                    )
                    Spacer(modifier = Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("CineStream Viewer", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                        Spacer(modifier = Modifier.height(2.dp))
                        Text("Local Library & CineStream Player", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                StatCard(
                    value = watchlist.size.toString(),
                    label = "Watchlist",
                    modifier = Modifier.weight(1f)
                )
                StatCard(
                    value = history.size.toString(),
                    label = "In Progress",
                    modifier = Modifier.weight(1f)
                )
                val totalMin = (history.sumOf { it.positionMs } / 60_000L).toInt()
                StatCard(
                    value = "${totalMin}m",
                    label = "Watched",
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Metadata & Discovery Mode",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
                CatalogSourceMode.entries.forEach { mode ->
                    val isSelected = activeMode == mode
                    val (subtitle, icon) = when (mode) {
                        CatalogSourceMode.ANIME ->
                            "AniList GraphQL (Trending, Recently Released & Schedule) + CineStream video" to Icons.Filled.PlayCircle
                        CatalogSourceMode.MOVIE_TV ->
                            "TMDB (Now Playing, Popular, Genres & Platforms) + CineStream video" to Icons.Filled.Movie
                        CatalogSourceMode.MOVIEBOX ->
                            "Direct CineStream backend catalog, series & stream resolver" to Icons.Filled.Hub
                    }
                    Surface(
                        onClick = { viewModel.setCatalogSourceMode(mode) },
                        shape = RoundedCornerShape(16.dp),
                        color = if (isSelected) ZangetsuAccentSoft else ObsidianSurface,
                        border = BorderStroke(
                            width = if (isSelected) 1.2.dp else 1.dp,
                            color = if (isSelected) CinemaRed else ObsidianCardBorder
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("profile_mode_${mode.name}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                color = if (isSelected) CinemaRed else ObsidianElevated,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.size(42.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = mode.displayName,
                                        tint = if (isSelected) Color.White else TextSecondary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = mode.displayName,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                            if (isSelected) {
                                Spacer(modifier = Modifier.width(8.dp))
                                Icon(
                                    imageVector = Icons.Filled.CheckCircle,
                                    contentDescription = "Selected",
                                    tint = CinemaRed,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            val completedCount = downloads.count { it.status == DownloadStatus.COMPLETED }
            val activeCount = downloads.count { it.isActive }
            val totalBytes = downloads.sumOf {
                if (it.status == DownloadStatus.COMPLETED) it.totalBytes.coerceAtLeast(it.downloadedBytes)
                else it.downloadedBytes
            }
            val dlSub = buildString {
                append("$completedCount downloaded")
                if (activeCount > 0) append(" • $activeCount active")
                append(" • ${formatDownloadBytes(totalBytes)}")
            }
            ProfileNavRow(
                icon = Icons.Filled.DownloadForOffline,
                title = "Downloads",
                subtitle = dlSub,
                onClick = onOpenDownloads,
                tag = "profile_downloads_row"
            )
        }

        item {
            ProfileNavRow(
                icon = Icons.Filled.Bookmark,
                title = "My Watchlist",
                subtitle = "${watchlist.size} saved titles",
                onClick = onOpenWatchlist,
                tag = "profile_watchlist_row"
            )
        }

        item {
            ProfileNavRow(
                icon = Icons.Filled.History,
                title = "Continue Watching",
                subtitle = "${history.size} resumable items",
                onClick = onOpenContinueWatching,
                tag = "profile_history_row"
            )
        }

        item {
            ProfileNavRow(
                icon = Icons.Filled.Settings,
                title = "Playback & App Settings",
                subtitle = "Quality, subtitles, cache & stream connectivity",
                onClick = onOpenSettings,
                tag = "profile_settings_row"
            )
        }
    }
}

@Composable
private fun StatCard(value: String, label: String, modifier: Modifier = Modifier) {
    Surface(
        color = ObsidianSurface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, ObsidianCardBorder),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 16.dp, horizontal = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold), color = CinemaRed)
            Spacer(modifier = Modifier.height(2.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, color = TextSecondary)
        }
    }
}

@Composable
private fun ProfileNavRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    tag: String
) {
    Surface(
        color = ObsidianSurface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, ObsidianCardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = CinemaRed.copy(alpha = 0.14f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.size(42.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = CinemaRed)
                }
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = TextSecondary)
        }
    }
}

// Screen 13: Settings (DataStore)
@Composable
fun SettingsScreen(
    viewModel: MovieBoxViewModel,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by viewModel.appSettings.collectAsStateWithLifecycle()
    val healthState by viewModel.healthState.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()

    var cacheSizeText by remember {
        mutableStateOf(String.format(Locale.US, "%.1f MB", VideoCacheManager.getCacheSizeMb(context)))
    }
    var cacheMessage by remember { mutableStateOf<String?>(null) }
    var repoInput by remember { mutableStateOf("") }
    var repoError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(settings.githubUpdateRepo, updateState.configuredRepo) {
        if (repoInput.isBlank()) {
            repoInput = settings.githubUpdateRepo.ifBlank { updateState.configuredRepo }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .statusBarsPadding()
            .testTag("settings_screen")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary)
            }
            Text("Settings", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
        }

        LazyColumn(
            contentPadding = PaddingValues(18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Default Stream Quality
            item {
                Text("Default Playback Quality", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("1080p", "720p", "480p", "360p").forEach { q ->
                        val sel = settings.defaultQuality == q
                        FilterChip(
                            selected = sel,
                            onClick = { scope.launch { viewModel.settingsStore.setDefaultQuality(q) } },
                            label = { Text(q) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CinemaRed,
                                selectedLabelColor = Color.White,
                                containerColor = ObsidianSurface,
                                labelColor = TextSecondary
                            )
                        )
                    }
                }
            }

            // Preferred Subtitle Language
            item {
                Text("Default Subtitle Language", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("en" to "English", "es" to "Spanish", "hi" to "Hindi", "off" to "Off").forEach { (code, label) ->
                        val sel = settings.preferredSubtitleCode == code
                        FilterChip(
                            selected = sel,
                            onClick = { scope.launch { viewModel.settingsStore.setPreferredSubtitleCode(code) } },
                            label = { Text(label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CinemaRed,
                                selectedLabelColor = Color.White,
                                containerColor = ObsidianSurface,
                                labelColor = TextSecondary
                            )
                        )
                    }
                }
            }

            // Autoplay Next Episode
            item {
                Surface(
                    color = ObsidianSurface,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, ObsidianCardBorder)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Auto-Play Next Episode", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                            Text("Automatically advance to the next episode in series.", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                        }
                        Switch(
                            checked = settings.autoPlayNextEpisode,
                            onCheckedChange = { enabled ->
                                scope.launch { viewModel.settingsStore.setAutoPlayNextEpisode(enabled) }
                            },
                            colors = SwitchDefaults.colors(checkedTrackColor = CinemaRed)
                        )
                    }
                }
            }

            // Subtitle Scale
            item {
                Surface(
                    color = ObsidianSurface,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, ObsidianCardBorder)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            "Subtitle Text Scale (${String.format(Locale.US, "%.1fx", settings.subtitleTextScale)})",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Slider(
                            value = settings.subtitleTextScale,
                            onValueChange = { scale ->
                                scope.launch { viewModel.settingsStore.setSubtitleTextScale(scale) }
                            },
                            valueRange = 0.7f..1.6f,
                            colors = SliderDefaults.colors(thumbColor = CinemaRed, activeTrackColor = CinemaRed)
                        )
                    }
                }
            }

            // Storage & Cache
            item {
                Surface(
                    color = ObsidianSurface,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, ObsidianCardBorder)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Storage, contentDescription = null, tint = CinemaRed)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Media Cache ($cacheSizeText)", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        }
                        if (cacheMessage != null) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(cacheMessage!!, style = MaterialTheme.typography.bodyMedium, color = CinemaEmerald)
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = {
                                cacheMessage = viewModel.clearAppCaches()
                                cacheSizeText = String.format(Locale.US, "%.1f MB", VideoCacheManager.getCacheSizeMb(context))
                            },
                            border = BorderStroke(1.dp, ObsidianCardBorder)
                        ) {
                            Text("Clear Video & Metadata Cache", color = TextPrimary)
                        }
                    }
                }
            }

            // Direct MovieBox Connectivity Check
            item {
                Surface(
                    color = ObsidianSurface,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, ObsidianCardBorder)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Direct CineStream Connectivity", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        Spacer(modifier = Modifier.height(6.dp))
                        when (val h = healthState) {
                            is ApiResult.Loading -> Text("Checking direct CineStream connection…", color = TextSecondary)
                            is ApiResult.Success -> {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = CinemaEmerald, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("${h.data.service} v${h.data.version} (${h.data.status})", color = CinemaEmerald)
                                }
                            }
                            is ApiResult.Error -> Text(h.message, color = CinemaRed)
                            null -> Text("Tap below to verify direct CineStream BFF & CDN connectivity.", color = TextSecondary)
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = { viewModel.checkApiHealth() },
                            colors = ButtonDefaults.buttonColors(containerColor = CinemaRed)
                        ) {
                            Text("Test Direct Connectivity")
                        }
                    }
                }
            }

            // App Updates (GitHub Releases)
            item {
                Surface(
                    color = ObsidianSurface,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, ObsidianCardBorder)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.SystemUpdate,
                                contentDescription = null,
                                tint = CinemaRed,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "App Updates (GitHub Releases)",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary
                                )
                                Text(
                                    text = "Current version: v${com.example.BuildConfig.VERSION_NAME}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Auto-check on launch", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                                Text(
                                    "Notify when a newer GitHub Release is published.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                            Switch(
                                checked = settings.autoCheckUpdates,
                                onCheckedChange = { enabled ->
                                    scope.launch { viewModel.settingsStore.setAutoCheckUpdates(enabled) }
                                },
                                colors = SwitchDefaults.colors(checkedTrackColor = CinemaRed)
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        OutlinedTextField(
                            value = repoInput,
                            onValueChange = {
                                repoInput = it
                                repoError = null
                            },
                            label = { Text("GitHub Repository (owner/repo)") },
                            placeholder = { Text("e.g. username/CineStream") },
                            singleLine = true,
                            isError = repoError != null,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = CinemaRed,
                                unfocusedBorderColor = ObsidianCardBorder,
                                focusedLabelColor = CinemaRed,
                                unfocusedLabelColor = TextSecondary,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary,
                                cursorColor = CinemaRed
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_github_repo_input")
                        )

                        if (repoError != null) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(repoError!!, style = MaterialTheme.typography.bodySmall, color = CinemaRed)
                        } else if (!updateState.statusMessage.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = updateState.statusMessage!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (updateState.statusMessage!!.contains("up to date", ignoreCase = true) ||
                                    updateState.statusMessage!!.startsWith("Saved")
                                ) CinemaEmerald else TextSecondary
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(
                                onClick = {
                                    repoError = viewModel.saveGitHubUpdateRepo(repoInput)
                                },
                                border = BorderStroke(1.dp, ObsidianCardBorder),
                                modifier = Modifier.testTag("settings_save_repo_button")
                            ) {
                                Text("Save Repo", color = TextPrimary)
                            }
                            Button(
                                enabled = !updateState.isChecking,
                                onClick = {
                                    val err = if (repoInput.isNotBlank()) viewModel.saveGitHubUpdateRepo(repoInput) else null
                                    repoError = err
                                    if (err == null) {
                                        viewModel.checkForAppUpdates(manual = true)
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = CinemaRed),
                                modifier = Modifier.testTag("settings_check_updates_button")
                            ) {
                                if (updateState.isChecking) {
                                    CircularProgressIndicator(
                                        color = Color.White,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                }
                                Text(if (updateState.isChecking) "Checking…" else "Check for Updates")
                            }
                        }
                    }
                }
            }
        }
    }
}
