package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.data.model.MediaSummary
import com.example.data.model.ProviderMediaFilter
import com.example.data.model.ProviderSortOption
import com.example.data.repository.ApiResult
import com.example.data.repository.ErrorKind
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.ErrorStatePanel
import com.example.ui.components.cineShimmer
import com.example.ui.theme.CinemaGold
import com.example.ui.theme.CinemaRed
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianCardBorder
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.MovieBoxViewModel

/**
 * Zangetsu Streaming Service browse screen:
 * Top bar (Back, service title, inline Search toggle, FilterList sheet)
 * + 3-column poster grid with top-right gold star rating badges & bottom titles.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StreamingProviderScreen(
    providerId: Int,
    viewModel: MovieBoxViewModel,
    onBack: () -> Unit,
    onOpenDetail: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.providerCatalogState.collectAsStateWithLifecycle()
    val gridState = rememberLazyGridState()

    var searchExpanded by remember { mutableStateOf(true) }
    var searchQuery by remember { mutableStateOf("") }
    var focusOnSearchTap by remember { mutableStateOf(false) }
    var filterSheetOpen by remember { mutableStateOf(false) }

    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current

    LaunchedEffect(providerId) {
        viewModel.ensureStreamingProviderLoaded(providerId)
    }

    LaunchedEffect(searchExpanded, focusOnSearchTap) {
        if (searchExpanded && focusOnSearchTap) {
            focusRequester.requestFocus()
            focusOnSearchTap = false
        }
    }

    BackHandler {
        if (searchQuery.isNotEmpty()) {
            searchQuery = ""
            focusManager.clearFocus()
        } else {
            onBack()
        }
    }

    val displayedItems = remember(state.items, searchQuery) {
        val q = searchQuery.trim()
        if (q.isBlank()) state.items
        else state.items.filter { it.title.contains(q, ignoreCase = true) }
    }

    val hasActiveFilter = state.mediaFilter != ProviderMediaFilter.ALL ||
        state.sortOption != ProviderSortOption.POPULARITY

    val shouldLoadMore by remember {
        derivedStateOf {
            val layout = gridState.layoutInfo
            val total = layout.totalItemsCount
            val lastVisible = layout.visibleItemsInfo.lastOrNull()?.index ?: 0
            total > 0 && lastVisible >= total - 6 && searchQuery.isBlank()
        }
    }

    LaunchedEffect(shouldLoadMore) {
        if (shouldLoadMore && state.hasMore && !state.isLoading && !state.isLoadingMore) {
            viewModel.loadMoreStreamingProvider()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("streaming_provider_screen")
    ) {
        // Zangetsu Streaming Service Header:
        // Search mode (default): Back + borderless "Search..." input + Close (X) + FilterList
        // Title mode (when X pressed with empty query): Back + Service Name + Search + FilterList
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
                .padding(horizontal = 4.dp)
        ) {
            IconButton(
                onClick = {
                    if (searchQuery.isNotEmpty()) {
                        searchQuery = ""
                        focusManager.clearFocus()
                    } else {
                        onBack()
                    }
                },
                modifier = Modifier
                    .size(48.dp)
                    .testTag("provider_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = TextPrimary
                )
            }

            Spacer(modifier = Modifier.width(6.dp))

            if (searchExpanded) {
                Box(
                    contentAlignment = Alignment.CenterStart,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    if (searchQuery.isEmpty()) {
                        Text(
                            text = "Search...",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Normal,
                                fontSize = 18.sp
                            ),
                            color = TextSecondary
                        )
                    }
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.titleMedium.copy(
                            color = TextPrimary,
                            fontWeight = FontWeight.Normal,
                            fontSize = 18.sp
                        ),
                        cursorBrush = SolidColor(Color.White),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(
                            onSearch = { focusManager.clearFocus() }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focusRequester)
                            .testTag("provider_search_input")
                    )
                }

                IconButton(
                    onClick = {
                        if (searchQuery.isNotEmpty()) {
                            searchQuery = ""
                        } else {
                            searchExpanded = false
                            focusManager.clearFocus()
                        }
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("provider_search_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = if (searchQuery.isNotEmpty()) "Clear Search" else "Close Search",
                        tint = TextPrimary
                    )
                }
            } else {
                Text(
                    text = state.service?.name ?: "Streaming Service",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 20.sp
                    ),
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                IconButton(
                    onClick = {
                        searchExpanded = true
                        focusOnSearchTap = true
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("provider_search_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = "Search",
                        tint = TextPrimary
                    )
                }
            }

            IconButton(
                onClick = { filterSheetOpen = true },
                modifier = Modifier
                    .size(48.dp)
                    .testTag("provider_filter_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.FilterList,
                    contentDescription = "Filter and Sort",
                    tint = if (hasActiveFilter) CinemaRed else TextPrimary
                )
            }
        }

        if (hasActiveFilter) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp)
                    .padding(bottom = 6.dp)
            ) {
                Text(
                    text = "${state.mediaFilter.label} • ${state.sortOption.label}",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary
                )
                TextButton(
                    onClick = {
                        viewModel.updateStreamingProviderFilter(
                            ProviderMediaFilter.ALL,
                            ProviderSortOption.POPULARITY
                        )
                    }
                ) {
                    Text("Reset", color = CinemaRed)
                }
            }
        }

        when {
            state.isLoading && state.items.isEmpty() -> {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val cols = if (maxWidth >= 600.dp) GridCells.Adaptive(118.dp) else GridCells.Fixed(3)
                    LazyVerticalGrid(
                        columns = cols,
                        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 28.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(12) {
                            Column {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(0.67f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .cineShimmer()
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(0.75f)
                                        .height(12.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .cineShimmer()
                                )
                            }
                        }
                    }
                }
            }

            state.errorMessage != null && state.items.isEmpty() -> {
                ErrorStatePanel(
                    error = ApiResult.Error(
                        kind = ErrorKind.UNKNOWN,
                        message = state.errorMessage ?: "Unable to load titles."
                    ),
                    onRetry = {
                        val svc = state.service
                        if (svc != null) {
                            viewModel.updateStreamingProviderFilter(state.mediaFilter, state.sortOption)
                        } else {
                            viewModel.ensureStreamingProviderLoaded(providerId)
                        }
                    }
                )
            }

            displayedItems.isEmpty() -> {
                EmptyStatePanel(
                    icon = Icons.Filled.Movie,
                    title = if (searchQuery.isNotBlank()) "No matches found" else "No titles available",
                    subtitle = if (searchQuery.isNotBlank()) {
                        "Try a different title keyword."
                    } else {
                        "Try switching filter or sort options."
                    }
                )
            }

            else -> {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val cols = if (maxWidth >= 600.dp) GridCells.Adaptive(118.dp) else GridCells.Fixed(3)
                    LazyVerticalGrid(
                        state = gridState,
                        columns = cols,
                        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 28.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("provider_grid")
                    ) {
                        items(displayedItems, key = { it.subjectId }) { item ->
                            ProviderPosterTile(
                                item = item,
                                onClick = {
                                    viewModel.cacheSummary(item)
                                    onOpenDetail(item.subjectId)
                                }
                            )
                        }

                        if (state.isLoadingMore) {
                            item(span = { GridItemSpan(maxLineSpan) }) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 18.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(
                                        color = CinemaRed,
                                        strokeWidth = 2.5.dp,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (filterSheetOpen) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var pendingMedia by remember(state.mediaFilter) { mutableStateOf(state.mediaFilter) }
        var pendingSort by remember(state.sortOption) { mutableStateOf(state.sortOption) }

        ModalBottomSheet(
            onDismissRequest = { filterSheetOpen = false },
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Filter & Sort",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary
                    )
                    TextButton(
                        onClick = {
                            pendingMedia = ProviderMediaFilter.ALL
                            pendingSort = ProviderSortOption.POPULARITY
                        }
                    ) {
                        Text("Reset", color = TextSecondary)
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = "Content Type",
                    style = MaterialTheme.typography.labelLarge,
                    color = TextSecondary
                )
                Spacer(modifier = Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(ProviderMediaFilter.entries) { option ->
                        val selected = option == pendingMedia
                        FilterChip(
                            selected = selected,
                            onClick = { pendingMedia = option },
                            label = { Text(option.label) },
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
                            ),
                            modifier = Modifier.testTag("provider_filter_type_${option.name}")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))
                Text(
                    text = "Sort By",
                    style = MaterialTheme.typography.labelLarge,
                    color = TextSecondary
                )
                Spacer(modifier = Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(ProviderSortOption.entries) { option ->
                        val selected = option == pendingSort
                        FilterChip(
                            selected = selected,
                            onClick = { pendingSort = option },
                            label = { Text(option.label) },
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
                            ),
                            modifier = Modifier.testTag("provider_sort_${option.name}")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(22.dp))
                Button(
                    onClick = {
                        filterSheetOpen = false
                        viewModel.updateStreamingProviderFilter(pendingMedia, pendingSort)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CinemaRed),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("provider_apply_filter_button")
                ) {
                    Text(
                        text = "Apply",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White
                    )
                }
            }
        }
    }
}

@Composable
private fun ProviderPosterTile(
    item: MediaSummary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("provider_poster_${item.subjectId}")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.67f)
                .clip(RoundedCornerShape(10.dp))
                .background(ObsidianSurface)
        ) {
            AsyncImage(
                model = item.posterUrl,
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )

            if (item.rating.isNotBlank()) {
                Surface(
                    color = Color.Black.copy(alpha = 0.72f),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.12f)),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Star,
                            contentDescription = null,
                            tint = CinemaGold,
                            modifier = Modifier.size(11.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = item.rating,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp
                            ),
                            color = Color.White
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = item.title,
            style = MaterialTheme.typography.bodySmall.copy(
                fontWeight = FontWeight.Medium,
                fontSize = 12.5.sp,
                lineHeight = 16.sp
            ),
            color = TextPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Start
        )
    }
}
