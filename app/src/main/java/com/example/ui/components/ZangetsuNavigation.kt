package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.CatalogSourceMode
import com.example.ui.theme.CinemaRed
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.ZangetsuAccentSoft

data class ZangetsuDockTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val ZangetsuEase = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)

/**
 * Exact Zangetsu floating bottom dock matching the reference screenshots:
 * - Left frosted glass capsule holding 4 tabs (Home, My List, Sources, Profile) with pill highlight
 * - Right detached circular frosted menu button
 * - Floating vertical Mode Popover anchored directly above the circular menu button
 */
@Composable
fun ZangetsuFloatingDockOverlay(
    tabs: List<ZangetsuDockTab>,
    currentRoute: String?,
    activeMode: CatalogSourceMode,
    collapsed: Boolean,
    modeBarOpen: Boolean,
    onToggleModeBar: () -> Unit,
    onDismissModeBar: () -> Unit,
    onSelectTab: (String) -> Unit,
    onSelectMode: (CatalogSourceMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val pillVertPad by animateDpAsState(
        targetValue = if (collapsed && !modeBarOpen) 4.dp else 6.dp,
        animationSpec = tween(durationMillis = 280, easing = ZangetsuEase),
        label = "dockVertPad"
    )
    val labelVisible = !(collapsed && !modeBarOpen)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp)
            .padding(bottom = 12.dp),
        horizontalAlignment = Alignment.End
    ) {
        // Floating vertical Mode Popover directly above the right circular menu button (Screenshot 2)
        AnimatedVisibility(
            visible = modeBarOpen,
            enter = slideInVertically(
                initialOffsetY = { it / 3 },
                animationSpec = tween(220, easing = ZangetsuEase)
            ) + scaleIn(
                initialScale = 0.92f,
                transformOrigin = TransformOrigin(0.9f, 1f),
                animationSpec = tween(220, easing = ZangetsuEase)
            ) + fadeIn(animationSpec = tween(180)),
            exit = slideOutVertically(
                targetOffsetY = { it / 3 },
                animationSpec = tween(180, easing = ZangetsuEase)
            ) + scaleOut(
                targetScale = 0.92f,
                transformOrigin = TransformOrigin(0.9f, 1f),
                animationSpec = tween(160)
            ) + fadeOut(animationSpec = tween(150))
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = Color.Transparent,
                border = BorderStroke(0.7.dp, Color.White.copy(alpha = 0.16f)),
                modifier = Modifier
                    .width(204.dp)
                    .padding(bottom = 12.dp)
                    .shadow(
                        elevation = 22.dp,
                        shape = RoundedCornerShape(22.dp),
                        ambientColor = Color.Black,
                        spotColor = Color.Black
                    )
                    .testTag("zangetsu_mode_bar")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color(0xFF282830).copy(alpha = 0.94f),
                                    Color(0xFF15151B).copy(alpha = 0.96f)
                                )
                            )
                        )
                        .padding(vertical = 8.dp)
                ) {
                    val modeRows = listOf(
                        Triple(CatalogSourceMode.ANIME, "Anime", Icons.Outlined.PlayCircle),
                        Triple(CatalogSourceMode.MOVIE_TV, "Movie/TV", Icons.Outlined.Movie),
                        Triple(CatalogSourceMode.MOVIEBOX, "CineStream", Icons.Outlined.Hub)
                    )
                    modeRows.forEach { (mode, label, icon) ->
                        val selected = mode == activeMode
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 50.dp)
                                .clickable {
                                    onSelectMode(mode)
                                    onDismissModeBar()
                                }
                                .padding(horizontal = 18.dp, vertical = 10.dp)
                                .testTag("mode_bar_${mode.name}")
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Text(
                                text = label,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontSize = 15.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                ),
                                color = Color.White,
                                modifier = Modifier.weight(1f)
                            )
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = "Selected",
                                    tint = CinemaRed,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Bottom Floating Row: Left 4-Tab Frosted Capsule + Right Detached Frosted Circular Menu Button
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(32.dp),
                color = Color.Transparent,
                border = BorderStroke(0.7.dp, Color.White.copy(alpha = 0.14f)),
                modifier = Modifier
                    .weight(1f)
                    .shadow(
                        elevation = 20.dp,
                        shape = RoundedCornerShape(32.dp),
                        ambientColor = Color.Black,
                        spotColor = Color.Black
                    )
                    .testTag("zangetsu_bottom_dock")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color(0xFF2B2B34).copy(alpha = 0.80f),
                                    Color(0xFF141419).copy(alpha = 0.90f)
                                )
                            )
                        )
                        .padding(horizontal = 6.dp, vertical = pillVertPad),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    tabs.forEach { tab ->
                        DockTabItem(
                            tab = tab,
                            selected = currentRoute == tab.route,
                            showLabel = labelVisible,
                            onClick = {
                                onDismissModeBar()
                                onSelectTab(tab.route)
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Detached frosted-glass circular Mode button (Screenshot 1 & 2)
            Surface(
                onClick = onToggleModeBar,
                shape = CircleShape,
                color = Color.Transparent,
                border = BorderStroke(0.7.dp, Color.White.copy(alpha = 0.16f)),
                modifier = Modifier
                    .size(if (collapsed && !modeBarOpen) 48.dp else 56.dp)
                    .shadow(
                        elevation = 20.dp,
                        shape = CircleShape,
                        ambientColor = Color.Black,
                        spotColor = Color.Black
                    )
                    .testTag("zangetsu_mode_fab")
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color(0xFF2E2E37).copy(alpha = 0.82f),
                                    Color(0xFF16161C).copy(alpha = 0.92f)
                                )
                            )
                        )
                ) {
                    Icon(
                        imageVector = Icons.Filled.Menu,
                        contentDescription = if (modeBarOpen) "Close mode menu" else "Open mode menu",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun DockTabItem(
    tab: ZangetsuDockTab,
    selected: Boolean,
    showLabel: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val iconColor = if (selected) CinemaRed else Color.White.copy(alpha = 0.78f)
    val textColor = if (selected) Color.White else Color.White.copy(alpha = 0.74f)
    val iconScale by animateFloatAsState(
        targetValue = if (selected) 1.06f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "dockIconPop"
    )
    val labelHeightFactor by animateFloatAsState(
        targetValue = if (showLabel) 1f else 0f,
        animationSpec = tween(durationMillis = 240, easing = ZangetsuEase),
        label = "dockLabelFactor"
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(26.dp))
            .background(
                if (selected) Color.White.copy(alpha = 0.11f) else Color.Transparent
            )
            .clickable(
                role = Role.Tab,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(vertical = 4.dp)
            .testTag("nav_tab_${tab.route}")
    ) {
        Icon(
            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
            contentDescription = tab.label,
            tint = iconColor,
            modifier = Modifier
                .size(21.dp)
                .scale(iconScale)
        )
        if (labelHeightFactor > 0.05f) {
            Spacer(modifier = Modifier.height((2 * labelHeightFactor).dp))
            Text(
                text = tab.label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    letterSpacing = 0.1.sp
                ),
                color = textColor.copy(alpha = labelHeightFactor),
                maxLines = 1,
                overflow = TextOverflow.Clip
            )
        }
    }
}

@Composable
fun ZangetsuNavigationRail(
    tabs: List<ZangetsuDockTab>,
    currentRoute: String?,
    onSelectTab: (String) -> Unit,
    onOpenSearch: () -> Unit
) {
    NavigationRail(
        containerColor = ObsidianSurface,
        contentColor = TextPrimary
    ) {
        Spacer(modifier = Modifier.height(16.dp))
        tabs.forEach { tab ->
            val selected = currentRoute == tab.route
            NavigationRailItem(
                selected = selected,
                onClick = { onSelectTab(tab.route) },
                icon = {
                    Icon(
                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                        contentDescription = tab.label
                    )
                },
                label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                colors = NavigationRailItemDefaults.colors(
                    selectedIconColor = CinemaRed,
                    selectedTextColor = CinemaRed,
                    indicatorColor = ZangetsuAccentSoft,
                    unselectedIconColor = TextSecondary,
                    unselectedTextColor = TextSecondary
                )
            )
        }
        NavigationRailItem(
            selected = currentRoute == "search",
            onClick = onOpenSearch,
            icon = {
                Icon(
                    imageVector = if (currentRoute == "search") Icons.Outlined.Search else Icons.Outlined.Search,
                    contentDescription = "Search"
                )
            },
            label = { Text("Search", style = MaterialTheme.typography.labelSmall) },
            colors = NavigationRailItemDefaults.colors(
                selectedIconColor = CinemaRed,
                selectedTextColor = CinemaRed,
                indicatorColor = ZangetsuAccentSoft,
                unselectedIconColor = TextSecondary,
                unselectedTextColor = TextSecondary
            )
        )
    }
}
