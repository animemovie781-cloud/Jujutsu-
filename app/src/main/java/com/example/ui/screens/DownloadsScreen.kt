package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.SolidColor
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
import com.example.data.local.DownloadItemEntity
import com.example.data.local.DownloadStatus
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
import java.util.Locale

private enum class DownloadsCategoryTab(val label: String) {
    ALL("All"),
    EPISODES("Episodes"),
    MOVIES("Movies")
}

private enum class DownloadsStatusFilter(val label: String) {
    ALL("All Items"),
    COMPLETED("Downloaded"),
    ACTIVE("Active / Paused"),
    FAILED("Failed")
}

private data class DownloadGroupSummary(
    val rootSubjectId: String,
    val title: String,
    val posterUrl: String,
    val isSeries: Boolean,
    val items: List<DownloadItemEntity>,
    val completedCount: Int,
    val totalCount: Int,
    val downloadedBytes: Long,
    val statusText: String,
    val statusColor: Color,
    val activeProgress: Float?
)

@Composable
fun DownloadsScreen(
    viewModel: MovieBoxViewModel,
    onBack: () -> Unit,
    onOpenGroupDetail: (rootSubjectId: String) -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val downloads by viewModel.downloads.collectAsStateWithLifecycle()
    val settings by viewModel.appSettings.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableStateOf(DownloadsCategoryTab.ALL) }
    var statusFilter by remember { mutableStateOf(DownloadsStatusFilter.ALL) }
    var searchOpen by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var filterMenuOpen by remember { mutableStateOf(false) }
    var folderDialogOpen by remember { mutableStateOf(false) }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri: Uri? ->
        if (treeUri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            val docId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull().orEmpty()
            val folderName = docId.substringAfterLast(':', docId)
                .substringAfterLast('/')
                .ifBlank { "Custom Folder" }
            viewModel.setCustomDownloadFolder(treeUri.toString(), "Storage › $folderName")
        }
    }

    val tabFiltered = remember(downloads, selectedTab, statusFilter, searchQuery) {
        downloads.filter { item ->
            val matchesTab = when (selectedTab) {
                DownloadsCategoryTab.ALL -> true
                DownloadsCategoryTab.EPISODES -> item.isSeries
                DownloadsCategoryTab.MOVIES -> !item.isSeries
            }
            val matchesFilter = when (statusFilter) {
                DownloadsStatusFilter.ALL -> true
                DownloadsStatusFilter.COMPLETED -> item.status == DownloadStatus.COMPLETED
                DownloadsStatusFilter.ACTIVE -> item.isActive || item.status == DownloadStatus.PAUSED
                DownloadsStatusFilter.FAILED -> item.status == DownloadStatus.FAILED
            }
            val matchesSearch = searchQuery.isBlank() ||
                item.title.contains(searchQuery.trim(), ignoreCase = true)
            matchesTab && matchesFilter && matchesSearch
        }
    }

    val groups = remember(tabFiltered) {
        tabFiltered
            .groupBy { it.rootSubjectId }
            .values
            .map { groupItems -> buildGroupSummary(groupItems) }
            .sortedByDescending { grp -> grp.items.maxOfOrNull { it.updatedAt } ?: 0L }
    }

    val totalCompletedCount = remember(tabFiltered) {
        tabFiltered.count { it.status == DownloadStatus.COMPLETED }
    }
    val totalBytes = remember(tabFiltered) {
        tabFiltered.sumOf { item ->
            if (item.status == DownloadStatus.COMPLETED) {
                item.totalBytes.coerceAtLeast(item.downloadedBytes)
            } else {
                item.downloadedBytes
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("downloads_screen")
    ) {
        // Zangetsu floating pill Top Bar
        Surface(
            color = ObsidianSurface,
            shape = RoundedCornerShape(30.dp),
            border = BorderStroke(1.dp, ObsidianCardBorder),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp)
            ) {
                IconButton(
                    onClick = {
                        if (searchOpen) {
                            searchOpen = false
                            searchQuery = ""
                        } else {
                            onBack()
                        }
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("downloads_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = TextPrimary
                    )
                }

                if (searchOpen) {
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.titleMedium.copy(color = TextPrimary),
                        cursorBrush = SolidColor(CinemaRed),
                        decorationBox = { inner ->
                            Box(contentAlignment = Alignment.CenterStart) {
                                if (searchQuery.isEmpty()) {
                                    Text(
                                        text = "Search downloads...",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = TextSecondary
                                    )
                                }
                                inner()
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp)
                            .testTag("downloads_search_input")
                    )
                } else {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Downloads",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = TextPrimary,
                            maxLines = 1
                        )
                        Text(
                            text = "Watch offline",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            maxLines = 1
                        )
                    }
                }

                IconButton(
                    onClick = {
                        if (searchOpen && searchQuery.isNotEmpty()) {
                            searchQuery = ""
                        } else {
                            searchOpen = !searchOpen
                        }
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("downloads_search_button")
                ) {
                    Surface(
                        color = ObsidianElevated,
                        shape = CircleShape,
                        border = BorderStroke(1.dp, ObsidianCardBorder),
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (searchOpen && searchQuery.isNotEmpty()) Icons.Filled.Close else Icons.Outlined.Search,
                                contentDescription = "Search Downloads",
                                tint = CinemaRed,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                Box {
                    IconButton(
                        onClick = { filterMenuOpen = true },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("downloads_filter_button")
                    ) {
                        Surface(
                            color = ObsidianElevated,
                            shape = CircleShape,
                            border = BorderStroke(
                                1.dp,
                                if (statusFilter != DownloadsStatusFilter.ALL) CinemaRed else ObsidianCardBorder
                            ),
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Image(
                                    painter = painterResource(id = R.drawable.ic_zangetsu_filter_tune),
                                    contentDescription = "Filter Downloads",
                                    colorFilter = ColorFilter.tint(CinemaRed),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    DropdownMenu(
                        expanded = filterMenuOpen,
                        onDismissRequest = { filterMenuOpen = false },
                        containerColor = ObsidianElevated
                    ) {
                        DownloadsStatusFilter.entries.forEach { option ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = option.label,
                                        color = if (statusFilter == option) CinemaRed else TextPrimary
                                    )
                                },
                                trailingIcon = if (statusFilter == option) {
                                    { Icon(Icons.Filled.Check, contentDescription = null, tint = CinemaRed, modifier = Modifier.size(16.dp)) }
                                } else null,
                                onClick = {
                                    statusFilter = option
                                    filterMenuOpen = false
                                }
                            )
                        }
                    }
                }
            }
        }

        // Category Tabs matching Zangetsu underline style
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
        ) {
            DownloadsCategoryTab.entries.forEach { tab ->
                val isSelected = selectedTab == tab
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .weight(1f)
                        .clickable { selectedTab = tab }
                        .padding(top = 10.dp)
                        .testTag("downloads_tab_${tab.name}")
                ) {
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                        ),
                        color = if (isSelected) CinemaRed else TextSecondary
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .width(72.dp)
                            .height(3.dp)
                            .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                            .background(if (isSelected) CinemaRed else Color.Transparent)
                    )
                }
            }
        }
        HorizontalDivider(color = ObsidianCardBorder, thickness = 1.dp)

        // Storage path bar: Folder icon + "Downloads › CineStream" + "Change"
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_zangetsu_folder),
                contentDescription = null,
                colorFilter = ColorFilter.tint(TextSecondary),
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = settings.downloadFolderLabel,
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            TextButton(
                onClick = { folderDialogOpen = true },
                modifier = Modifier.testTag("downloads_change_folder_button")
            ) {
                Text(
                    text = "Change",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = CinemaRed
                )
            }
        }

        // Count & total bytes line
        Text(
            text = "$totalCompletedCount downloaded · ${formatDownloadBytes(totalBytes)}",
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
        )

        if (groups.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_zangetsu_download_empty),
                        contentDescription = null,
                        modifier = Modifier.size(72.dp)
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = if (downloads.isEmpty()) "No Downloads Yet" else "No Matching Downloads",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (downloads.isEmpty()) {
                            "Tap the download button on any movie or episode to watch offline anytime."
                        } else {
                            "Try switching tabs or clearing your search or status filter."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
            }
        } else {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val columns = if (maxWidth >= 600.dp) GridCells.Adaptive(126.dp) else GridCells.Fixed(3)
                LazyVerticalGrid(
                    columns = columns,
                    contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 32.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(groups, key = { it.rootSubjectId }) { group ->
                        DownloadGroupPosterCard(
                            group = group,
                            onClick = { onOpenGroupDetail(group.rootSubjectId) },
                            onPauseAll = { viewModel.pauseShowDownloads(group.rootSubjectId) },
                            onResumeAll = { viewModel.resumeShowDownloads(group.rootSubjectId) },
                            onDeleteAll = { viewModel.deleteShowDownloads(group.rootSubjectId) }
                        )
                    }
                }
            }
        }
    }

    if (folderDialogOpen) {
        AlertDialog(
            onDismissRequest = { folderDialogOpen = false },
            containerColor = ObsidianSurface,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            title = { Text("Download Location") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Current: ${settings.downloadFolderLabel}")
                    Text(
                        "Choose an external folder via Android storage picker, or keep private app storage for fastest offline playback.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        folderDialogOpen = false
                        folderPickerLauncher.launch(null)
                    }
                ) {
                    Text("Select Folder", color = CinemaRed)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        viewModel.resetDownloadFolder()
                        folderDialogOpen = false
                    }
                ) {
                    Text("Use Default", color = TextPrimary)
                }
            }
        )
    }
}

@Composable
private fun DownloadGroupPosterCard(
    group: DownloadGroupSummary,
    onClick: () -> Unit,
    onPauseAll: () -> Unit,
    onResumeAll: () -> Unit,
    onDeleteAll: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag("download_group_${group.rootSubjectId}")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.68f)
                .clip(RoundedCornerShape(12.dp))
                .background(ObsidianElevated)
        ) {
            AsyncImage(
                model = group.posterUrl,
                contentDescription = group.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )

            // Bottom-left download counter pill matching Zangetsu screenshot
            Surface(
                color = Color.Black.copy(alpha = 0.78f),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(7.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Download,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "${group.completedCount}/${group.totalCount}",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White
                    )
                }
            }

            if (group.activeProgress != null) {
                LinearProgressIndicator(
                    progress = { group.activeProgress },
                    color = CinemaRed,
                    trackColor = Color.Black.copy(alpha = 0.55f),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(3.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = group.title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier
                        .size(28.dp)
                        .testTag("download_group_menu_${group.rootSubjectId}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.MoreVert,
                        contentDescription = "Download options",
                        tint = TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }

                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                    containerColor = ObsidianElevated
                ) {
                    DropdownMenuItem(
                        text = { Text("View Episodes", color = TextPrimary) },
                        onClick = {
                            menuExpanded = false
                            onClick()
                        }
                    )
                    if (group.items.any { it.isActive }) {
                        DropdownMenuItem(
                            text = { Text("Pause All", color = TextPrimary) },
                            onClick = {
                                menuExpanded = false
                                onPauseAll()
                            }
                        )
                    }
                    if (group.items.any { it.status == DownloadStatus.PAUSED || it.status == DownloadStatus.FAILED }) {
                        DropdownMenuItem(
                            text = { Text("Resume / Retry All", color = TextPrimary) },
                            onClick = {
                                menuExpanded = false
                                onResumeAll()
                            }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Delete All", color = CinemaRed) },
                        onClick = {
                            menuExpanded = false
                            onDeleteAll()
                        }
                    )
                }
            }
        }

        Text(
            text = formatDownloadBytes(group.downloadedBytes),
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
            maxLines = 1
        )
        Text(
            text = group.statusText,
            style = MaterialTheme.typography.bodySmall,
            color = group.statusColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun buildGroupSummary(items: List<DownloadItemEntity>): DownloadGroupSummary {
    val first = items.first()
    val completed = items.count { it.status == DownloadStatus.COMPLETED }
    val total = items.size
    val bytes = items.sumOf {
        if (it.status == DownloadStatus.COMPLETED) it.totalBytes.coerceAtLeast(it.downloadedBytes)
        else it.downloadedBytes
    }
    val downloading = items.firstOrNull { it.status == DownloadStatus.DOWNLOADING }
    val preparing = items.firstOrNull { it.status == DownloadStatus.PREPARING || it.status == DownloadStatus.QUEUED }
    val failed = items.firstOrNull { it.status == DownloadStatus.FAILED }
    val paused = items.firstOrNull { it.status == DownloadStatus.PAUSED }

    val (statusText, statusColor, progress) = when {
        downloading != null -> {
            val pct = (downloading.progressFraction * 100).toInt()
            Triple("Downloading $pct%", TextSecondary, downloading.progressFraction)
        }
        preparing != null -> Triple("Preparing...", TextSecondary, null)
        completed == total -> Triple("Downloaded", CinemaEmerald, null)
        failed != null -> Triple(failed.errorMessage ?: "Resolve failed", CinemaRed, null)
        paused != null -> Triple("Paused", TextSecondary, paused.progressFraction)
        else -> Triple("Queued", TextSecondary, null)
    }

    return DownloadGroupSummary(
        rootSubjectId = first.rootSubjectId,
        title = first.title,
        posterUrl = first.posterUrl,
        isSeries = first.isSeries,
        items = items,
        completedCount = completed,
        totalCount = total,
        downloadedBytes = bytes,
        statusText = statusText,
        statusColor = statusColor,
        activeProgress = progress
    )
}

fun formatDownloadBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.0f KB", kb.coerceAtLeast(1.0))
    val mb = kb / 1024.0
    if (mb < 1024.0) return String.format(Locale.US, "%.1f MB", mb)
    val gb = mb / 1024.0
    return String.format(Locale.US, "%.2f GB", gb)
}
