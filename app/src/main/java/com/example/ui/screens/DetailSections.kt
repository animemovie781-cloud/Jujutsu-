package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.local.DownloadItemEntity
import com.example.data.local.DownloadStatus
import com.example.data.local.WatchHistoryEntity
import com.example.data.model.CastMember
import com.example.data.model.DetailResponse
import com.example.data.model.DetailTab
import com.example.data.model.EpisodeMetadata
import com.example.data.model.RelatedMediaItem
import com.example.data.model.RichMediaExtras
import com.example.data.model.SeasonInfo
import com.example.ui.components.formatTimeMs
import com.example.ui.theme.CinemaEmerald
import com.example.ui.theme.CinemaGold
import com.example.ui.theme.CinemaRed
import com.example.ui.theme.ObsidianCardBorder
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
internal fun ZangetsuQuickActionsRow(
    isInWatchlist: Boolean,
    isNotified: Boolean,
    hasWebUrl: Boolean,
    onToggleWatchlist: () -> Unit,
    onToggleNotify: () -> Unit,
    onShare: () -> Unit,
    onOpenWeb: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        QuickActionItem(
            icon = if (isInWatchlist) Icons.Filled.Check else Icons.Filled.Add,
            label = "My List",
            active = isInWatchlist,
            onClick = onToggleWatchlist,
            modifier = Modifier
                .weight(1f)
                .testTag("detail_watchlist_button")
        )
        QuickActionItem(
            icon = if (isNotified) Icons.Filled.NotificationsActive else Icons.Outlined.Notifications,
            label = "Notify",
            active = isNotified,
            onClick = onToggleNotify,
            modifier = Modifier
                .weight(1f)
                .testTag("detail_notify_button")
        )
        QuickActionItem(
            icon = Icons.Outlined.IosShare,
            label = "Share",
            active = false,
            onClick = onShare,
            modifier = Modifier
                .weight(1f)
                .testTag("detail_share_button")
        )
        QuickActionItem(
            icon = Icons.Filled.Language,
            label = "Web",
            active = false,
            enabled = hasWebUrl,
            onClick = onOpenWeb,
            modifier = Modifier
                .weight(1f)
                .testTag("detail_web_button")
        )
    }
}

@Composable
private fun QuickActionItem(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val contentAlpha = if (enabled) 1f else 0.4f
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = (if (active) CinemaRed else Color.White).copy(alpha = contentAlpha),
            modifier = Modifier.size(23.dp)
        )
        Spacer(modifier = Modifier.height(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 12.sp,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
            ),
            color = (if (active) CinemaRed else TextSecondary).copy(alpha = contentAlpha),
            maxLines = 1
        )
    }
}

@Composable
internal fun ZangetsuDetailTabBar(
    tabs: List<DetailTab>,
    selectedTab: DetailTab,
    onSelectTab: (DetailTab) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            tabs.forEach { tab ->
                val isSelected = tab == selectedTab
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                        .clickable { onSelectTab(tab) }
                        .testTag("detail_tab_${tab.name.lowercase()}")
                ) {
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontSize = 15.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (isSelected) CinemaRed else TextSecondary,
                        maxLines = 1,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 10.dp, bottom = 10.dp)
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.76f)
                            .height(2.5.dp)
                            .clip(RoundedCornerShape(topStart = 2.dp, topEnd = 2.dp))
                            .background(if (isSelected) CinemaRed else Color.Transparent)
                    )
                }
            }
        }
        HorizontalDivider(
            thickness = 1.dp,
            color = ObsidianCardBorder
        )
    }
}

@Composable
internal fun ZangetsuDownloadStatusIcon(
    item: DownloadItemEntity?,
    defaultTint: Color = Color.White.copy(alpha = 0.88f)
) {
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
                tint = defaultTint,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
internal fun ZangetsuEpisodeCard(
    season: Int,
    episode: Int,
    metadata: EpisodeMetadata?,
    fallbackCoverUrl: String?,
    defaultDurationMin: Int?,
    maxResolution: Int?,
    history: WatchHistoryEntity?,
    downloadItem: DownloadItemEntity?,
    canDownload: Boolean,
    onClick: () -> Unit,
    onDownloadClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val thumbUrl = metadata?.thumbnailUrl?.takeIf { it.isNotBlank() } ?: fallbackCoverUrl
    val epTitleText = if (!metadata?.title.isNullOrBlank()) {
        "$episode. ${metadata!!.title}"
    } else {
        "$episode. Episode $episode"
    }
    val runtimeMin = metadata?.runtimeMin ?: defaultDurationMin?.takeIf { it > 0 }

    val metaLine = buildList {
        if (runtimeMin != null && runtimeMin > 0) add("$runtimeMin min")
        if (!metadata?.airDate.isNullOrBlank()) add(metadata!!.airDate!!)
        if (downloadItem?.status == DownloadStatus.COMPLETED) {
            add("Offline")
        } else if (downloadItem?.status == DownloadStatus.DOWNLOADING) {
            add("${(downloadItem.progressFraction * 100).toInt()}%")
        } else if (history != null && history.positionMs > 5000L) {
            add("Paused ${formatTimeMs(history.positionMs)}")
        }
        if (isEmpty()) {
            add("Season $season")
            if (maxResolution != null && maxResolution > 0) {
                add(if (maxResolution >= 2160) "4K" else "${maxResolution}p")
            }
        }
    }.joinToString("  •  ")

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
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 6.dp, top = 6.dp, bottom = 6.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 16:9 Episode Thumbnail with Rating Badge & Circular Play Button (matching Zangetsu reference)
            Box(
                modifier = Modifier
                    .width(126.dp)
                    .height(72.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(ObsidianElevated)
            ) {
                if (!thumbUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = ImageRequest.Builder(LocalContext.current)
                            .data(thumbUrl)
                            .crossfade(true)
                            .build(),
                        contentDescription = epTitleText,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                // Subtle bottom-left vignette so badges & play button stay crisp
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.20f),
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.55f)
                                )
                            )
                        )
                )

                // Top-left gold star rating badge (e.g., ★ 8.6)
                if (!metadata?.rating.isNullOrBlank()) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.72f),
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(5.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Star,
                                contentDescription = null,
                                tint = CinemaGold,
                                modifier = Modifier.size(11.dp)
                            )
                            Spacer(modifier = Modifier.width(2.5.dp))
                            Text(
                                text = metadata!!.rating!!,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = Color.White
                            )
                        }
                    }
                }

                // Bottom-left circular play indicator with red arrow
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(6.dp)
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.68f))
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = "Play Episode $episode",
                        tint = CinemaRed,
                        modifier = Modifier.size(18.dp)
                    )
                }

                // Watch progress bar along bottom edge of thumbnail
                if (history != null && history.progressFraction > 0f) {
                    LinearProgressIndicator(
                        progress = { history.progressFraction },
                        color = CinemaRed,
                        trackColor = Color.White.copy(alpha = 0.25f),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(3.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            // Episode Title + Runtime • Air Date
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = epTitleText,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(5.dp))
                Text(
                    text = metaLine,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                    color = if (downloadItem?.status == DownloadStatus.COMPLETED) CinemaEmerald else TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Right Download Button
            IconButton(
                onClick = onDownloadClick,
                enabled = canDownload || downloadItem != null,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("episode_download_S${season}_E${episode}")
            ) {
                ZangetsuDownloadStatusIcon(item = downloadItem)
            }
        }
    }
}

@Composable
internal fun CastMemberCard(
    member: CastMember,
    modifier: Modifier = Modifier
) {
    Surface(
        color = ObsidianSurface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, ObsidianCardBorder),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(54.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(ObsidianElevated)
            ) {
                if (member.imageUrl.isNotBlank()) {
                    AsyncImage(
                        model = ImageRequest.Builder(LocalContext.current)
                            .data(member.imageUrl)
                            .crossfade(true)
                            .build(),
                        contentDescription = member.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.Person,
                        contentDescription = null,
                        tint = TextMuted,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = member.name,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (member.role.isNotBlank()) {
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = member.role,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (member.role.equals("Main", ignoreCase = true)) CinemaRed else TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (!member.voiceActorName.isNullOrBlank()) {
                Spacer(modifier = Modifier.width(8.dp))
                Column(
                    horizontalAlignment = Alignment.End,
                    modifier = Modifier.weight(0.85f)
                ) {
                    Text(
                        text = member.voiceActorName,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.End
                    )
                    Text(
                        text = "Japanese VA",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                }
                if (!member.voiceActorImageUrl.isNullOrBlank()) {
                    Spacer(modifier = Modifier.width(8.dp))
                    AsyncImage(
                        model = ImageRequest.Builder(LocalContext.current)
                            .data(member.voiceActorImageUrl)
                            .crossfade(true)
                            .build(),
                        contentDescription = member.voiceActorName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(ObsidianElevated)
                    )
                }
            }
        }
    }
}

@Composable
internal fun RelatedMediaCard(
    item: RelatedMediaItem,
    onClick: () -> Unit,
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
            .testTag("related_item_${item.subjectId}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(item.posterUrl)
                    .crossfade(true)
                    .build(),
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .width(64.dp)
                    .height(92.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(ObsidianElevated)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Surface(
                    color = CinemaRed.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(5.dp)
                ) {
                    Text(
                        text = item.relationLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = CinemaRed,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(5.dp))
                val infoLine = buildList {
                    if (item.format.isNotBlank()) add(item.format)
                    if (item.year.isNotBlank()) add(item.year)
                    if (item.rating.isNotBlank()) add("★ ${item.rating}")
                }.joinToString("  •  ")
                if (infoLine.isNotBlank()) {
                    Text(
                        text = infoLine,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DetailsInfoSection(
    detail: DetailResponse,
    richExtras: RichMediaExtras,
    seasons: List<SeasonInfo>,
    modifier: Modifier = Modifier
) {
    val totalEpisodes = seasons.sumOf { it.episodeCount }
    val durationMin = (detail.duration?.toIntOrNull() ?: 0) / 60

    val rows = buildList {
        val formatVal = richExtras.formatLabel.ifBlank { if (detail.isSeries) "TV Series" else "Movie" }
        add("Format" to formatVal)
        if (richExtras.status.isNotBlank()) add("Status" to richExtras.status)
        if (!detail.releaseDate.isNullOrBlank()) add("Release Date" to detail.releaseDate)
        if (richExtras.seasonAirLabel.isNotBlank()) add("Aired Season" to richExtras.seasonAirLabel)
        if (detail.isSeries && seasons.isNotEmpty()) {
            add("Seasons" to "${seasons.size} (${totalEpisodes} Episodes)")
        }
        if (durationMin > 0) add("Episode Duration" to "$durationMin min")
        if (!detail.imdbRating.isNullOrBlank() && detail.imdbRating != "0") {
            add("Rating" to "★ ${detail.imdbRating} / 10")
        }
        if (richExtras.creators.isNotEmpty()) {
            add("Studios / Creators" to richExtras.creators.joinToString(", "))
        }
        if (richExtras.sourceMaterial.isNotBlank()) add("Source" to richExtras.sourceMaterial)
        if (!detail.country.isNullOrBlank()) add("Country" to detail.country)
        if (richExtras.romajiTitle.isNotBlank() && !richExtras.romajiTitle.equals(detail.title, ignoreCase = true)) {
            add("Romaji Title" to richExtras.romajiTitle)
        }
        if (richExtras.nativeTitle.isNotBlank() && !richExtras.nativeTitle.equals(detail.title, ignoreCase = true)) {
            add("Original Title" to richExtras.nativeTitle)
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Surface(
            color = ObsidianSurface,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, ObsidianCardBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(
                    text = "Information",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = TextPrimary
                )
                Spacer(modifier = Modifier.height(10.dp))
                rows.forEachIndexed { idx, (label, value) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 7.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextMuted,
                            modifier = Modifier.weight(0.42f)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = value,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = TextPrimary,
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(0.58f)
                        )
                    }
                    if (idx < rows.lastIndex) {
                        HorizontalDivider(thickness = 0.5.dp, color = ObsidianCardBorder)
                    }
                }
            }
        }

        val genres = detail.genre.orEmpty()
            .split(",", "•")
            .map { it.trim() }
            .filter { it.isNotBlank() }
        if (genres.isNotEmpty()) {
            Surface(
                color = ObsidianSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, ObsidianCardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = "Genres",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = TextPrimary
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        genres.forEach { g ->
                            Surface(
                                color = ObsidianElevated,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, ObsidianCardBorder)
                            ) {
                                Text(
                                    text = g,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TextPrimary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
