package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.ErrorStatePanel
import com.example.ui.components.PosterCard
import com.example.ui.components.SortChipRow
import com.example.ui.components.cineShimmer
import com.example.ui.theme.CinemaRed
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.CatalogState
import com.example.ui.viewmodel.MovieBoxViewModel

@Composable
fun MoviesScreen(
    viewModel: MovieBoxViewModel,
    onOpenDetail: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.moviesState.collectAsStateWithLifecycle()
    CatalogListingScreen(
        title = "Movies",
        subtitle = "Browse films powered by CineStream",
        isSeries = false,
        state = state,
        onSelectSort = { sort -> viewModel.loadMoviesInitial(sort) },
        onRetry = { viewModel.loadMoviesInitial() },
        onLoadMore = { viewModel.loadMoreMovies() },
        onOpenDetail = onOpenDetail,
        modifier = modifier.testTag("movies_screen")
    )
}

@Composable
fun SeriesScreen(
    viewModel: MovieBoxViewModel,
    onOpenDetail: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.seriesState.collectAsStateWithLifecycle()
    CatalogListingScreen(
        title = "Series & Anime",
        subtitle = "Shows, anime & multi-season dramas",
        isSeries = true,
        state = state,
        onSelectSort = { sort -> viewModel.loadSeriesInitial(sort) },
        onRetry = { viewModel.loadSeriesInitial() },
        onLoadMore = { viewModel.loadMoreSeries() },
        onOpenDetail = onOpenDetail,
        modifier = modifier.testTag("series_screen")
    )
}

@Composable
private fun CatalogListingScreen(
    title: String,
    subtitle: String,
    isSeries: Boolean,
    state: CatalogState,
    onSelectSort: (String) -> Unit,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
    onOpenDetail: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val gridState = rememberLazyGridState()

    val shouldLoadMore by remember(state.items.size, state.hasMore, state.isLoadingMore) {
        derivedStateOf {
            val lastVisible = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            state.hasMore && !state.isLoadingMore && state.items.isNotEmpty() && lastVisible >= state.items.size - 6
        }
    }

    LaunchedEffect(shouldLoadMore) {
        if (shouldLoadMore) {
            onLoadMore()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .statusBarsPadding()
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(text = title, style = MaterialTheme.typography.headlineLarge, color = TextPrimary)
            Spacer(modifier = Modifier.height(2.dp))
            Text(text = subtitle, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        }

        SortChipRow(
            selectedSort = state.sort,
            onSelectSort = onSelectSort
        )

        Spacer(modifier = Modifier.height(10.dp))

        when {
            state.isLoadingInitial -> {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 112.dp),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 112.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(12) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(2f / 3f)
                                .clip(RoundedCornerShape(12.dp))
                                .cineShimmer()
                        )
                    }
                }
            }
            state.error != null && state.items.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    ErrorStatePanel(error = state.error, onRetry = onRetry)
                }
            }
            state.items.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    EmptyStatePanel(
                        title = if (isSeries) "No Series Found" else "No Movies Found",
                        subtitle = "Try another sort filter or pull again later.",
                        icon = if (isSeries) Icons.Filled.Tv else Icons.Filled.Movie
                    )
                }
            }
            else -> {
                LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Adaptive(minSize = 112.dp),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 112.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    itemsIndexed(
                        items = state.items,
                        key = { idx, item -> "${item.subjectId}_$idx" }
                    ) { _, item ->
                        PosterCard(
                            item = item,
                            onClick = { onOpenDetail(item.subjectId) }
                        )
                    }

                    if (state.isLoadingMore) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(18.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(
                                    color = CinemaRed,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }
                    } else if (state.error != null) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                TextButton(onClick = onLoadMore) {
                                    Text("Failed to load more. Tap to retry", color = CinemaRed)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
