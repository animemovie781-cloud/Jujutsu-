package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.CatalogSourceMode
import com.example.ui.theme.CinemaRed
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianCardBorder
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.ZangetsuAccentSoft

/**
 * Exact Zangetsu floating Top Bar matching the reference screenshots:
 * - Left: Zangetsu-style crescent & crimson slash emblem (tappable for source selector)
 * - Right: Three circular frosted-dark buttons (Library/Downloads, Schedule/Notifications, Search)
 */
@Composable
fun ZangetsuTopBar(
    isHeroVisible: Boolean,
    onOpenSourcePicker: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenSchedule: () -> Unit,
    onOpenSearch: () -> Unit,
    modifier: Modifier = Modifier
) {
    val topScrim = if (isHeroVisible) {
        Brush.verticalGradient(
            colors = listOf(
                ObsidianBg.copy(alpha = 0.56f),
                ObsidianBg.copy(alpha = 0.18f),
                Color.Transparent
            )
        )
    } else {
        Brush.verticalGradient(colors = listOf(ObsidianBg, ObsidianBg))
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(topScrim)
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left: Minimal Zangetsu crescent & slash logo mark
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onOpenSourcePicker)
                    .testTag("home_brand_button")
            ) {
                ZangetsuCrescentLogo(modifier = Modifier.size(30.dp))
            }

            // Right: Circular frosted action trio matching Zangetsu screenshots
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                HeaderCircleButton(
                    icon = Icons.Outlined.FileDownload,
                    contentDescription = "Downloads",
                    onClick = onOpenDownloads,
                    testTag = "home_downloads_action"
                )
                HeaderCircleButton(
                    icon = Icons.Outlined.Notifications,
                    contentDescription = "Schedule & Releases",
                    onClick = onOpenSchedule,
                    testTag = "home_schedule_action"
                )
                HeaderCircleButton(
                    icon = Icons.Outlined.Search,
                    contentDescription = "Search",
                    onClick = onOpenSearch,
                    testTag = "home_search_action"
                )
            }
        }
    }
}

@Composable
private fun ZangetsuCrescentLogo(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        // Outer crescent arc (white brush stroke)
        val crescent = Path().apply {
            addArc(
                oval = androidx.compose.ui.geometry.Rect(w * 0.12f, h * 0.12f, w * 0.88f, h * 0.88f),
                startAngleDegrees = 125f,
                sweepAngleDegrees = 235f
            )
        }
        drawPath(
            path = crescent,
            color = Color.White,
            style = Stroke(width = w * 0.11f, cap = StrokeCap.Round)
        )

        // Inner crescent echo arc
        drawArc(
            color = Color.White.copy(alpha = 0.72f),
            startAngle = 148f,
            sweepAngle = 190f,
            useCenter = false,
            topLeft = Offset(w * 0.24f, h * 0.24f),
            size = Size(w * 0.56f, h * 0.56f),
            style = Stroke(width = w * 0.06f, cap = StrokeCap.Round)
        )

        // Diagonal crimson sword slash
        drawLine(
            color = CinemaRed,
            start = Offset(w * 0.18f, h * 0.78f),
            end = Offset(w * 0.86f, h * 0.18f),
            strokeWidth = w * 0.085f,
            cap = StrokeCap.Round
        )
    }
}

@Composable
private fun HeaderCircleButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    testTag: String
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(48.dp)
            .testTag(testTag)
    ) {
        Surface(
            color = Color.Black.copy(alpha = 0.44f),
            shape = CircleShape,
            border = BorderStroke(0.6.dp, Color.White.copy(alpha = 0.12f)),
            modifier = Modifier.size(40.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ZangetsuSourcePickerSheet(
    activeMode: CatalogSourceMode,
    onSelectMode: (CatalogSourceMode) -> Unit,
    onDismiss: () -> Unit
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
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            Text(
                text = "Catalogue Mode",
                style = MaterialTheme.typography.headlineMedium,
                color = TextPrimary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Metadata follows Zangetsu (AniList / TMDB) and streams via CineStream.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
            Spacer(modifier = Modifier.height(16.dp))

            val options = listOf(
                Triple(
                    CatalogSourceMode.ANIME,
                    Icons.Outlined.PlayCircle,
                    "AniList GraphQL anime discovery matched to CineStream streams."
                ),
                Triple(
                    CatalogSourceMode.MOVIE_TV,
                    Icons.Outlined.Movie,
                    "TMDB trending movies, TV shows & streaming platforms."
                ),
                Triple(
                    CatalogSourceMode.MOVIEBOX,
                    Icons.Outlined.Hub,
                    "Direct sections and streams from your CineStream backend."
                )
            )

            options.forEach { (mode, icon, subtitle) ->
                val selected = mode == activeMode
                Surface(
                    onClick = {
                        onSelectMode(mode)
                        onDismiss()
                    },
                    shape = RoundedCornerShape(16.dp),
                    color = if (selected) ZangetsuAccentSoft else ObsidianElevated,
                    border = BorderStroke(
                        1.dp,
                        if (selected) CinemaRed.copy(alpha = 0.65f) else ObsidianCardBorder
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 5.dp)
                        .testTag("source_mode_${mode.name}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (selected) CinemaRed else ObsidianSurface)
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = mode.displayName,
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                        }
                        if (selected) {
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
}
