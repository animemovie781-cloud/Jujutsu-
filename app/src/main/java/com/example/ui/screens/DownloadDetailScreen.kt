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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.DownloadItemEntity
import com.example.data.local.DownloadStatus
import com.example.ui.theme.CinemaEmerald
import com.example.ui.theme.CinemaRed
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianCardBorder
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.MovieBoxViewModel

@Composable
fun DownloadDetailScreen(
    rootSubjectId: String,
    viewModel: MovieBoxViewModel,
    onBack: () -> Unit,
    onPlayOffline: (subjectId: String, season: Int, episode: Int) -> Unit
) {
    BackHandler(onBack = onBack)

    val allDownloads by viewModel.downloads.collectAsStateWithLifecycle()
    val groupItems = remember(allDownloads, rootSubjectId) {
        allDownloads.filter { it.rootSubjectId == rootSubjectId }
    }

    var newestFirst by remember { mutableStateOf(false) }
    var batchMenuOpen by remember { mutableStateOf(false) }
    var confirmDeleteAll by remember { mutableStateOf(false) }

    val sortedItems = remember(groupItems, newestFirst) {
        val sorted = groupItems.sortedWith(compareBy<DownloadItemEntity> { it.season }.thenBy { it.episode })
        if (newestFirst) sorted.asReversed() else sorted
    }

    val headerItem = sortedItems.firstOrNull()
    val completedCount = sortedItems.count { it.status == DownloadStatus.COMPLETED }
    val totalCount = sortedItems.size
    val totalBytes = sortedItems.sumOf {
        if (it.status == DownloadStatus.COMPLETED) it.totalBytes.coerceAtLeast(it.downloadedBytes)
        else it.downloadedBytes
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("download_detail_screen")
    ) {
        // Top App Bar matching Screenshot 2
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 8.dp)
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("download_detail_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = TextPrimary
                )
            }

            Text(
                text = "Downloads",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                color = TextPrimary,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 4.dp)
            )

            Box {
                IconButton(
                    onClick = { batchMenuOpen = true },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("download_detail_batch_button")
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_zangetsu_sort_checklist),
                        contentDescription = "Sort and Batch Actions",
                        colorFilter = ColorFilter.tint(TextPrimary),
                        modifier = Modifier.size(22.dp)
                    )
                }

                DropdownMenu(
                    expanded = batchMenuOpen,
                    onDismissRequest = { batchMenuOpen = false },
                    containerColor = ObsidianElevated
                ) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                if (newestFirst) "Sort Oldest First" else "Sort Newest First",
                                color = TextPrimary
                            )
                        },
                        onClick = {
                            newestFirst = !newestFirst
                            batchMenuOpen = false
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Retry / Resume All", color = TextPrimary) },
                        onClick = {
                            batchMenuOpen = false
                            viewModel.resumeShowDownloads(rootSubjectId)
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Pause All", color = TextPrimary) },
                        onClick = {
                            batchMenuOpen = false
                            viewModel.pauseShowDownloads(rootSubjectId)
                        }
                    )
                }
            }
        }

        if (headerItem == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No episodes remaining for this title.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = TextSecondary
                )
            }
        } else {
            // Media Header Row: Poster + Title + "0 of 3 · 0 B" + Trash Icon
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 10.dp)
            ) {
                AsyncImage(
                    model = headerItem.posterUrl,
                    contentDescription = headerItem.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .width(62.dp)
                        .height(88.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(ObsidianElevated)
                )

                Spacer(modifier = Modifier.width(16.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = headerItem.title,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = TextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "$completedCount of $totalCount · ${formatDownloadBytes(totalBytes)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }

                IconButton(
                    onClick = { confirmDeleteAll = true },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("download_detail_delete_all")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Delete,
                        contentDescription = "Delete all downloads",
                        tint = TextSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = if (headerItem.isSeries) "Episodes" else "Video",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = TextSecondary,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp)
            )

            LazyColumn(
                contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(sortedItems, key = { it.downloadId }) { item ->
                    DownloadEpisodeCard(
                        item = item,
                        onPrimaryClick = {
                            when (item.status) {
                                DownloadStatus.COMPLETED -> onPlayOffline(item.streamSubjectId, item.season, item.episode)
                                DownloadStatus.DOWNLOADING, DownloadStatus.PREPARING, DownloadStatus.QUEUED ->
                                    viewModel.pauseDownload(item.downloadId)
                                DownloadStatus.PAUSED, DownloadStatus.FAILED ->
                                    viewModel.resumeOrRetryDownload(item.downloadId)
                            }
                        },
                        onPlayOffline = { onPlayOffline(item.streamSubjectId, item.season, item.episode) },
                        onPause = { viewModel.pauseDownload(item.downloadId) },
                        onResumeOrRetry = { viewModel.resumeOrRetryDownload(item.downloadId) },
                        onDelete = { viewModel.deleteDownload(item.downloadId) }
                    )
                }
            }
        }
    }

    if (confirmDeleteAll) {
        AlertDialog(
            onDismissRequest = { confirmDeleteAll = false },
            containerColor = ObsidianSurface,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            title = { Text("Delete Downloads?") },
            text = { Text("Remove all downloaded files and queue entries for ${headerItem?.title ?: "this title"}?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDeleteAll = false
                        viewModel.deleteShowDownloads(rootSubjectId)
                        onBack()
                    }
                ) {
                    Text("Delete", color = CinemaRed)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteAll = false }) {
                    Text("Cancel", color = TextPrimary)
                }
            }
        )
    }
}

@Composable
private fun DownloadEpisodeCard(
    item: DownloadItemEntity,
    onPrimaryClick: () -> Unit,
    onPlayOffline: () -> Unit,
    onPause: () -> Unit,
    onResumeOrRetry: () -> Unit,
    onDelete: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }

    val (subtitleText, subtitleColor) = when (item.status) {
        DownloadStatus.FAILED -> (item.errorMessage ?: "Resolve failed") to CinemaRed
        DownloadStatus.PREPARING, DownloadStatus.QUEUED -> "Preparing..." to TextSecondary
        DownloadStatus.DOWNLOADING -> {
            val pct = (item.progressFraction * 100).toInt()
            val sizeInfo = if (item.totalBytes > 0L) {
                "${formatDownloadBytes(item.downloadedBytes)} / ${formatDownloadBytes(item.totalBytes)}"
            } else {
                formatDownloadBytes(item.downloadedBytes)
            }
            "Downloading $pct% · $sizeInfo" to TextPrimary
        }
        DownloadStatus.PAUSED -> {
            val pct = (item.progressFraction * 100).toInt()
            "Paused · $pct% · ${formatDownloadBytes(item.downloadedBytes)}" to TextSecondary
        }
        DownloadStatus.COMPLETED -> {
            val finalSize = formatDownloadBytes(item.totalBytes.coerceAtLeast(item.downloadedBytes))
            "Downloaded · ${item.qualityLabel} · $finalSize" to CinemaEmerald
        }
        else -> item.status to TextSecondary
    }

    Surface(
        color = ObsidianSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, ObsidianCardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onPrimaryClick)
            .testTag("download_episode_card_${item.downloadId}")
    ) {
        Column {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                // Square/rounded thumbnail with center state badge matching Screenshot 2
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(66.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(ObsidianElevated)
                ) {
                    AsyncImage(
                        model = item.posterUrl,
                        contentDescription = item.episodeDisplayLabel,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.56f))
                    )
                    when (item.status) {
                        DownloadStatus.FAILED -> {
                            Icon(
                                imageVector = Icons.Outlined.ErrorOutline,
                                contentDescription = "Failed",
                                tint = CinemaRed,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                        DownloadStatus.QUEUED, DownloadStatus.PREPARING -> {
                            CircularProgressIndicator(
                                color = CinemaRed,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        DownloadStatus.DOWNLOADING -> {
                            CircularProgressIndicator(
                                progress = { item.progressFraction.coerceAtLeast(0.05f) },
                                color = CinemaRed,
                                trackColor = Color.White.copy(alpha = 0.25f),
                                strokeWidth = 3.dp,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        DownloadStatus.PAUSED -> {
                            Surface(
                                color = Color.Black.copy(alpha = 0.65f),
                                shape = CircleShape,
                                modifier = Modifier.size(30.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Filled.Pause,
                                        contentDescription = "Paused",
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                        DownloadStatus.COMPLETED -> {
                            Surface(
                                color = CinemaRed,
                                shape = CircleShape,
                                modifier = Modifier.size(32.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Filled.PlayArrow,
                                        contentDescription = "Play offline",
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.width(14.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.episodeDisplayLabel,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = TextPrimary,
                        maxLines = 1
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = subtitleText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = subtitleColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("download_episode_menu_${item.downloadId}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.MoreVert,
                            contentDescription = "Episode download options",
                            tint = TextSecondary
                        )
                    }

                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                        containerColor = ObsidianElevated
                    ) {
                        when (item.status) {
                            DownloadStatus.COMPLETED -> {
                                DropdownMenuItem(
                                    text = { Text("Play Offline", color = TextPrimary) },
                                    onClick = {
                                        menuExpanded = false
                                        onPlayOffline()
                                    }
                                )
                            }
                            DownloadStatus.DOWNLOADING, DownloadStatus.PREPARING, DownloadStatus.QUEUED -> {
                                DropdownMenuItem(
                                    text = { Text("Pause", color = TextPrimary) },
                                    onClick = {
                                        menuExpanded = false
                                        onPause()
                                    }
                                )
                            }
                            DownloadStatus.PAUSED -> {
                                DropdownMenuItem(
                                    text = { Text("Resume", color = TextPrimary) },
                                    onClick = {
                                        menuExpanded = false
                                        onResumeOrRetry()
                                    }
                                )
                            }
                            DownloadStatus.FAILED -> {
                                DropdownMenuItem(
                                    text = { Text("Retry Download", color = TextPrimary) },
                                    onClick = {
                                        menuExpanded = false
                                        onResumeOrRetry()
                                    }
                                )
                            }
                        }
                        DropdownMenuItem(
                            text = { Text("Delete", color = CinemaRed) },
                            onClick = {
                                menuExpanded = false
                                onDelete()
                            }
                        )
                    }
                }
            }

            if (item.status == DownloadStatus.DOWNLOADING || item.status == DownloadStatus.PAUSED) {
                LinearProgressIndicator(
                    progress = { item.progressFraction },
                    color = if (item.status == DownloadStatus.PAUSED) TextSecondary else CinemaRed,
                    trackColor = ObsidianElevated,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                )
            }
        }
    }
}
