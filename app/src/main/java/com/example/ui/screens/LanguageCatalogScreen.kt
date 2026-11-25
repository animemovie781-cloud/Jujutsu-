package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.outlined.FilterAlt
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.data.model.LanguageCatalogCategory
import com.example.data.model.LanguageCatalogSort
import com.example.data.model.MediaSummary
import com.example.ui.components.EmptyStatePanel
import com.example.ui.theme.CinemaGold
import com.example.ui.theme.CinemaRed
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.MovieBoxViewModel

private enum class ActiveFilterSheet {
    NONE, GENRE, COUNTRY, YEAR, LANGUAGE_SORT
}

private val catalogGenreOptions = listOf(
    "All", "Action", "Adventure", "Animation", "Comedy", "Crime",
    "Drama", "Fantasy", "Horror", "Mystery", "Romance", "Sci-Fi",
    "Slice of Life", "Sports", "Supernatural", "Thriller"
)

private val catalogCountryOptions = listOf(
    "All", "Japan", "China", "United States", "India",
    "South Korea", "United Kingdom", "France", "Spain", "Germany"
)

private val catalogYearOptions = listOf(
    "All", "2026", "2025", "2024", "2023", "2022", "2021",
    "2020", "2019", "2018", "2015–2017", "Older"
)

private val catalogLanguageOptions = listOf(
    "Hindi", "English", "Japanese", "Tamil", "Telugu",
    "Malayalam", "Bengali", "Kannada", "Spanish", "French"
)

private val RatingAmber = Color(0xFFE5A93C)
private val MutedTabColor = Color(0xFF9196A1)
private val FilterPillBorder = Color(0xFF454954)
private val SubtitleMutedColor = Color(0xFF8C919C)

/**
 * MovieBox-style Language Catalog Screen opened when tapping Hindi (or any language card)
 * in the "Stream in your language" rail on Home.
 * Features:
 * - Top category bar: Back + Movie / TV/Series / Anime tabs (defaults to Anime)
 * - Outlined filter pills: Genre, Country, Year + right-side Funnel (Language & Sort) button
 * - 3-column poster grid with top-right language pill badge, bottom-right amber rating,
 *   2-line white title, and 1-line muted metadata subtitle
 */
@Composable
fun LanguageCatalogScreen(
    language: String,
    viewModel: MovieBoxViewModel,
    onBack: () -> Unit,
    onOpenDetail: (String) -> Unit
) {
    BackHandler(onBack = onBack)

    val state by viewModel.languageCatalogState.collectAsStateWithLifecycle()
    val gridState = rememberLazyGridState()
    var activeSheet by remember { mutableStateOf(ActiveFilterSheet.NONE) }

    LaunchedEffect(language) {
        viewModel.openLanguageCatalog(
            language = language,
            initialCategory = LanguageCatalogCategory.ANIME
        )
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
            viewModel.loadMoreLanguageCatalog()
        }
    }

    val handleOpen: (MediaSummary) -> Unit = { summary ->
        viewModel.cacheSummary(summary)
        onOpenDetail(summary.subjectId)
    }

    val hasActiveSecondaryFilter = state.genre != "All" ||
        state.country != "All" ||
        state.year != "All" ||
        state.sort != LanguageCatalogSort.HOTTEST

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("language_catalog_screen")
    ) {
        // 1. Top Category Bar: Back + Movie | TV/Series | Anime
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 2.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("language_catalog_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(22.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 2.dp)
            ) {
                LanguageCatalogCategory.entries.forEach { tab ->
                    val selected = state.category == tab
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                if (!selected) {
                                    viewModel.updateLanguageCatalogFilter(category = tab)
                                }
                            }
                            .padding(horizontal = 4.dp, vertical = 10.dp)
                            .testTag("language_tab_${tab.name.lowercase()}")
                    ) {
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = 16.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                letterSpacing = (-0.1).sp
                            ),
                            color = if (selected) Color.White else MutedTabColor,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        HorizontalDivider(
            thickness = 0.7.dp,
            color = Color.White.copy(alpha = 0.09f)
        )

        // 2. Outlined Filter Pills Row (Genre ⌄  Country ⌄  Year ⌄) + Right Funnel Button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                item(key = "filter_genre") {
                    LanguageFilterCapsulePill(
                        label = if (state.genre == "All") stringResource(R.string.filter_genre) else state.genre,
                        isActive = state.genre != "All",
                        onClick = { activeSheet = ActiveFilterSheet.GENRE },
                        testTag = "filter_pill_genre"
                    )
                }
                item(key = "filter_country") {
                    LanguageFilterCapsulePill(
                        label = if (state.country == "All") stringResource(R.string.filter_country) else state.country,
                        isActive = state.country != "All",
                        onClick = { activeSheet = ActiveFilterSheet.COUNTRY },
                        testTag = "filter_pill_country"
                    )
                }
                item(key = "filter_year") {
                    LanguageFilterCapsulePill(
                        label = if (state.year == "All") stringResource(R.string.filter_year) else state.year,
                        isActive = state.year != "All",
                        onClick = { activeSheet = ActiveFilterSheet.YEAR },
                        testTag = "filter_pill_year"
                    )
                }
            }

            IconButton(
                onClick = { activeSheet = ActiveFilterSheet.LANGUAGE_SORT },
                modifier = Modifier.testTag("filter_funnel_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.FilterAlt,
                    contentDescription = stringResource(R.string.filter_language_and_sort),
                    tint = if (hasActiveSecondaryFilter) CinemaGold else Color.White,
                    modifier = Modifier.size(23.dp)
                )
            }
        }

        // 3. Content Area: Loading / Empty / 3-Column Poster Grid
        when {
            state.isLoading && state.items.isEmpty() -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(
                            color = CinemaRed,
                            strokeWidth = 2.5.dp
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "Loading ${state.language} ${state.category.label}…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                }
            }

            state.items.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        EmptyStatePanel(
                            title = "No ${state.language} ${state.category.label} Found",
                            subtitle = state.errorMessage
                                ?: "Try resetting filters or switching categories to explore more ${state.language} titles.",
                            icon = Icons.Outlined.Translate
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (hasActiveSecondaryFilter) {
                                OutlinedButton(
                                    onClick = {
                                        viewModel.updateLanguageCatalogFilter(
                                            genre = "All",
                                            country = "All",
                                            year = "All",
                                            sort = LanguageCatalogSort.HOTTEST
                                        )
                                    },
                                    border = BorderStroke(1.dp, FilterPillBorder),
                                    modifier = Modifier.testTag("language_reset_filters_button")
                                ) {
                                    Text(
                                        text = stringResource(R.string.action_reset_filters),
                                        color = Color.White
                                    )
                                }
                            }
                            Button(
                                onClick = {
                                    viewModel.openLanguageCatalog(
                                        language = state.language,
                                        initialCategory = state.category,
                                        forceRefresh = true
                                    )
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = CinemaRed),
                                modifier = Modifier.testTag("language_retry_button")
                            ) {
                                Text(text = stringResource(R.string.action_retry))
                            }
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
                        contentPadding = PaddingValues(
                            start = 12.dp,
                            end = 12.dp,
                            top = 4.dp,
                            bottom = 28.dp
                        ),
                        horizontalArrangement = Arrangement.spacedBy(9.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("language_catalog_grid")
                    ) {
                        items(state.items, key = { it.subjectId }) { item ->
                            LanguageCatalogPosterCard(
                                item = item,
                                activeLanguage = state.language,
                                activeCategory = state.category,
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

    // Filter Bottom Sheets
    when (activeSheet) {
        ActiveFilterSheet.GENRE -> {
            SingleChoiceFilterSheet(
                title = stringResource(R.string.filter_genre),
                options = catalogGenreOptions,
                selectedOption = state.genre,
                onSelect = { chosen ->
                    activeSheet = ActiveFilterSheet.NONE
                    viewModel.updateLanguageCatalogFilter(genre = chosen)
                },
                onDismiss = { activeSheet = ActiveFilterSheet.NONE }
            )
        }
        ActiveFilterSheet.COUNTRY -> {
            SingleChoiceFilterSheet(
                title = stringResource(R.string.filter_country),
                options = catalogCountryOptions,
                selectedOption = state.country,
                onSelect = { chosen ->
                    activeSheet = ActiveFilterSheet.NONE
                    viewModel.updateLanguageCatalogFilter(country = chosen)
                },
                onDismiss = { activeSheet = ActiveFilterSheet.NONE }
            )
        }
        ActiveFilterSheet.YEAR -> {
            SingleChoiceFilterSheet(
                title = stringResource(R.string.filter_year),
                options = catalogYearOptions,
                selectedOption = state.year,
                onSelect = { chosen ->
                    activeSheet = ActiveFilterSheet.NONE
                    viewModel.updateLanguageCatalogFilter(year = chosen)
                },
                onDismiss = { activeSheet = ActiveFilterSheet.NONE }
            )
        }
        ActiveFilterSheet.LANGUAGE_SORT -> {
            LanguageAndSortSheet(
                selectedLanguage = state.language,
                selectedSort = state.sort,
                hasFilters = hasActiveSecondaryFilter,
                onSelectLanguage = { chosenLang ->
                    activeSheet = ActiveFilterSheet.NONE
                    viewModel.updateLanguageCatalogFilter(language = chosenLang)
                },
                onSelectSort = { chosenSort ->
                    activeSheet = ActiveFilterSheet.NONE
                    viewModel.updateLanguageCatalogFilter(sort = chosenSort)
                },
                onResetFilters = {
                    activeSheet = ActiveFilterSheet.NONE
                    viewModel.updateLanguageCatalogFilter(
                        genre = "All",
                        country = "All",
                        year = "All",
                        sort = LanguageCatalogSort.HOTTEST
                    )
                },
                onDismiss = { activeSheet = ActiveFilterSheet.NONE }
            )
        }
        ActiveFilterSheet.NONE -> Unit
    }
}

@Composable
private fun LanguageFilterCapsulePill(
    label: String,
    isActive: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = if (isActive) CinemaRed.copy(alpha = 0.18f) else Color.Transparent,
        border = BorderStroke(
            width = 1.dp,
            color = if (isActive) CinemaRed else FilterPillBorder
        ),
        modifier = Modifier
            .height(34.dp)
            .testTag(testTag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(start = 13.dp, end = 9.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                ),
                color = if (isActive) Color.White else Color(0xFFE7EAF0),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.width(3.dp))
            Icon(
                imageVector = Icons.Filled.KeyboardArrowDown,
                contentDescription = null,
                tint = if (isActive) Color.White else Color(0xFFD2D6DF),
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun LanguageCatalogPosterCard(
    item: MediaSummary,
    activeLanguage: String,
    activeCategory: LanguageCatalogCategory,
    onClick: () -> Unit
) {
    val badgeLabel = item.languageBadge.ifBlank { activeLanguage }
    val hasValidRating = item.rating.isNotBlank() && item.rating != "0" && item.rating != "0.0"

    val metadataSubtitle = remember(item.genre, item.country, activeCategory) {
        val genres = item.genre.split(",")
            .map { it.trim() }
            .filter { it.isNotBlank() }
        val cleanCountry = item.country.trim()
        when {
            genres.size >= 2 -> genres.joinToString(", ")
            genres.size == 1 && cleanCountry.isNotBlank() -> "${genres.first()} • $cleanCountry"
            genres.size == 1 -> genres.first()
            cleanCountry.isNotBlank() -> "${activeCategory.label} • $cleanCountry"
            item.year.isNotBlank() -> "${activeCategory.label} • ${item.year}"
            else -> activeCategory.label
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .testTag("language_poster_card_${item.subjectId}")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(RoundedCornerShape(8.dp))
                .background(ObsidianElevated)
        ) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(item.posterUrl.ifBlank { item.backdropUrl })
                    .crossfade(true)
                    .build(),
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )

            // Bottom gradient scrim for crisp golden rating legibility
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.72f)
                            )
                        )
                    )
            )

            // Top-right dark translucent language badge (e.g., "Hindi")
            if (badgeLabel.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .clip(RoundedCornerShape(bottomStart = 6.dp))
                        .background(Color.Black.copy(alpha = 0.66f))
                        .padding(horizontal = 6.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = badgeLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = Color.White,
                        maxLines = 1
                    )
                }
            }

            // Bottom-right golden-amber rating score (e.g., "8.0", "7.4")
            if (hasValidRating) {
                Text(
                    text = item.rating,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        shadow = Shadow(
                            color = Color.Black.copy(alpha = 0.90f),
                            offset = Offset(0f, 1.5f),
                            blurRadius = 6f
                        )
                    ),
                    color = RatingAmber,
                    maxLines = 1,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = item.title,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 13.5.sp,
                lineHeight = 17.sp,
                fontWeight = FontWeight.SemiBold
            ),
            color = Color.White,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(2.dp))

        Text(
            text = metadataSubtitle,
            style = MaterialTheme.typography.bodySmall.copy(
                fontSize = 11.5.sp,
                lineHeight = 14.sp
            ),
            color = SubtitleMutedColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun SingleChoiceFilterSheet(
    title: String,
    options: List<String>,
    selectedOption: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ObsidianSurface,
        contentColor = TextPrimary,
        shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 24.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = Color.White
            )
            Spacer(modifier = Modifier.height(14.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                options.forEach { option ->
                    val selected = option.equals(selectedOption, ignoreCase = true)
                    Surface(
                        onClick = { onSelect(option) },
                        shape = RoundedCornerShape(50),
                        color = if (selected) CinemaRed else ObsidianElevated,
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (selected) CinemaRed else Color.White.copy(alpha = 0.12f)
                        ),
                        modifier = Modifier.testTag("sheet_option_${option.lowercase().replace(" ", "_")}")
                    ) {
                        Text(
                            text = option,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun LanguageAndSortSheet(
    selectedLanguage: String,
    selectedSort: LanguageCatalogSort,
    hasFilters: Boolean,
    onSelectLanguage: (String) -> Unit,
    onSelectSort: (LanguageCatalogSort) -> Unit,
    onResetFilters: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ObsidianSurface,
        contentColor = TextPrimary,
        shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 24.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.filter_language_and_sort),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = Color.White
                )
                if (hasFilters) {
                    TextButton(
                        onClick = onResetFilters,
                        modifier = Modifier.testTag("sheet_reset_filters")
                    ) {
                        Text(
                            text = stringResource(R.string.action_reset_filters),
                            color = CinemaRed,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "Sort By",
                style = MaterialTheme.typography.labelLarge,
                color = TextSecondary
            )
            Spacer(modifier = Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LanguageCatalogSort.entries.forEach { sortOpt ->
                    val selected = sortOpt == selectedSort
                    Surface(
                        onClick = { onSelectSort(sortOpt) },
                        shape = RoundedCornerShape(50),
                        color = if (selected) CinemaRed else ObsidianElevated,
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (selected) CinemaRed else Color.White.copy(alpha = 0.12f)
                        ),
                        modifier = Modifier.testTag("sort_option_${sortOpt.name.lowercase()}")
                    ) {
                        Text(
                            text = sortOpt.label,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))
            Text(
                text = "Audio / Dub Language",
                style = MaterialTheme.typography.labelLarge,
                color = TextSecondary
            )
            Spacer(modifier = Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                catalogLanguageOptions.forEach { lang ->
                    val selected = lang.equals(selectedLanguage, ignoreCase = true)
                    Surface(
                        onClick = { onSelectLanguage(lang) },
                        shape = RoundedCornerShape(50),
                        color = if (selected) CinemaRed else ObsidianElevated,
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (selected) CinemaRed else Color.White.copy(alpha = 0.12f)
                        ),
                        modifier = Modifier.testTag("language_option_${lang.lowercase()}")
                    ) {
                        Text(
                            text = lang,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp)
                        )
                    }
                }
            }
        }
    }
}
