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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.LocalOffer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.model.GenreCardItem
import com.example.data.model.MediaSummary
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.PosterCard
import com.example.ui.theme.CinemaRed
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.MovieBoxViewModel

/**
 * Full-screen Zangetsu-style Genres picker:
 * Clean top bar ("<- Genres") + 2-column grid of rounded widescreen backdrop cards
 * with centered bold white genre titles.
 */
@Composable
fun GenresScreen(
    viewModel: MovieBoxViewModel,
    onBack: () -> Unit,
    onSelectGenre: (String) -> Unit
) {
    BackHandler(onBack = onBack)

    val catalogMode by viewModel.catalogSourceMode.collectAsStateWithLifecycle()
    val state by viewModel.genresGridState.collectAsStateWithLifecycle()

    LaunchedEffect(catalogMode) {
        viewModel.loadGenresGrid()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("genres_screen")
    ) {
        // Zangetsu Top Bar: Back arrow + bold "Genres"
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("genres_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = TextPrimary,
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = "Genres",
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = TextPrimary
            )
        }

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val columns = if (maxWidth >= 600.dp) 3 else 2
            LazyVerticalGrid(
                columns = GridCells.Fixed(columns),
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 28.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(state.genres, key = { it.name }) { genreItem ->
                    GenreBackdropTile(
                        item = genreItem,
                        onClick = { onSelectGenre(genreItem.name) }
                    )
                }
            }
        }
    }
}

@Composable
private fun GenreBackdropTile(
    item: GenreCardItem,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(16.dp)
    val fallbackColors = remember(item.name) {
        val hash = item.name.hashCode()
        val palette = listOf(
            listOf(Color(0xFF1D2B4A), Color(0xFF0E1320)),
            listOf(Color(0xFF3E1C2E), Color(0xFF140D15)),
            listOf(Color(0xFF1A3A3A), Color(0xFF0C1718)),
            listOf(Color(0xFF3A2918), Color(0xFF16110C)),
            listOf(Color(0xFF2B2145), Color(0xFF120F1F)),
            listOf(Color(0xFF3B1A1E), Color(0xFF150C0D))
        )
        palette[kotlin.math.abs(hash) % palette.size]
    }

    Surface(
        shape = shape,
        color = ObsidianSurface,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.09f)),
        modifier = Modifier
            .fillMaxWidth()
            .height(76.dp)
            .clip(shape)
            .clickable(onClick = onClick)
            .testTag("genre_tile_${item.name.lowercase().replace(" ", "_")}")
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.linearGradient(fallbackColors))
        ) {
            if (item.backdropUrl.isNotBlank()) {
                AsyncImage(
                    model = ImageRequest.Builder(LocalContext.current)
                        .data(item.backdropUrl)
                        .crossfade(true)
                        .build(),
                    contentDescription = item.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Smooth cinematic vignette so centered white genre label stays crystal-clear
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.36f),
                                Color.Black.copy(alpha = 0.50f),
                                Color.Black.copy(alpha = 0.44f)
                            )
                        )
                    )
            )

            Text(
                text = item.name,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    shadow = Shadow(
                        color = Color.Black.copy(alpha = 0.90f),
                        offset = Offset(0f, 2f),
                        blurRadius = 10f
                    )
                ),
                color = Color.White,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 10.dp)
            )
        }
    }
}

/**
 * Full-screen Genre Results Catalog opened when tapping any tile in GenresScreen.
 * Supports smooth infinite pagination and direct navigation to DetailScreen.
 */
@Composable
fun GenreCatalogScreen(
    genre: String,
    viewModel: MovieBoxViewModel,
    onBack: () -> Unit,
    onOpenDetail: (String) -> Unit
) {
    BackHandler(onBack = onBack)

    val state by viewModel.genreCatalogState.collectAsStateWithLifecycle()
    val gridState = rememberLazyGridState()

    LaunchedEffect(genre) {
        viewModel.openGenreCatalog(genre)
    }

    val shouldLoadMore by remember {
        derivedStateOf {
            val total = gridState.layoutInfo.totalItemsCount
            val lastVisible = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            total > 0 && lastVisible >= total - 6
        }
    }

    LaunchedEffect(shouldLoadMore, state.hasMore, state.isLoading, state.isLoadingMore) {
        if (shouldLoadMore && state.hasMore && !state.isLoading && !state.isLoadingMore) {
            viewModel.loadMoreGenreCatalog()
        }
    }

    val handleOpen: (MediaSummary) -> Unit = { summary ->
        viewModel.cacheSummary(summary)
        onOpenDetail(summary.subjectId)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("genre_catalog_screen")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("genre_catalog_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = TextPrimary,
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = genre,
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (state.items.isNotEmpty()) {
                Surface(
                    color = ObsidianElevated,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.padding(end = 12.dp)
                ) {
                    Text(
                        text = "${state.items.size} titles",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
        }

        when {
            state.isLoading && state.items.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = CinemaRed)
                }
            }
            state.items.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        EmptyStatePanel(
                            title = "No $genre Titles",
                            subtitle = state.errorMessage ?: "Could not load titles for $genre right now.",
                            icon = Icons.Outlined.LocalOffer
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = { viewModel.openGenreCatalog(genre, forceRefresh = true) },
                            colors = ButtonDefaults.buttonColors(containerColor = CinemaRed)
                        ) {
                            Text("Retry")
                        }
                    }
                }
            }
            else -> {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val columns = if (maxWidth >= 600.dp) 5 else 3
                    LazyVerticalGrid(
                        state = gridState,
                        columns = GridCells.Fixed(columns),
                        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 28.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(state.items, key = { it.subjectId }) { item ->
                            PosterCard(
                                item = item,
                                onClick = { handleOpen(item) }
                            )
                        }
                        if (state.isLoadingMore) {
                            item(span = { GridItemSpan(columns) }) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 18.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(
                                        color = CinemaRed,
                                        strokeWidth = 2.5.dp,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
