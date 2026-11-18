package com.example.data.model

enum class CatalogSourceMode(val displayName: String, val badge: String) {
    ANIME("Anime", "Anime"),
    MOVIE_TV("Movie/TV", "Movie/TV"),
    MOVIEBOX("CineStream", "CineStream")
}

data class StreamingServiceItem(
    val providerId: Int,
    val name: String,
    val logoUrl: String,
    val priority: Int,
    val brandColorHex: Long
)

enum class ProviderMediaFilter(val label: String) {
    ALL("All"),
    MOVIES("Movies"),
    TV("TV Shows")
}

enum class ProviderSortOption(
    val label: String,
    val tmdbMovieSort: String,
    val tmdbTvSort: String
) {
    POPULARITY("Popularity", "popularity.desc", "popularity.desc"),
    TOP_RATED("Top Rated", "vote_average.desc", "vote_average.desc"),
    NEWEST("Newest", "primary_release_date.desc", "first_air_date.desc")
}

data class ProviderCatalogState(
    val service: StreamingServiceItem? = null,
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val items: List<MediaSummary> = emptyList(),
    val currentPage: Int = 1,
    val hasMore: Boolean = true,
    val mediaFilter: ProviderMediaFilter = ProviderMediaFilter.ALL,
    val sortOption: ProviderSortOption = ProviderSortOption.POPULARITY,
    val errorMessage: String? = null
)

data class AiringScheduleItem(
    val media: MediaSummary,
    val episode: Int,
    val airingAtEpochSec: Long
)

data class ScheduleSheetState(
    val isOpen: Boolean = false,
    val isLoading: Boolean = false,
    val items: List<AiringScheduleItem> = emptyList(),
    val errorMessage: String? = null
)

data class GenreSheetState(
    val isOpen: Boolean = false,
    val selectedGenre: String? = null,
    val isLoading: Boolean = false,
    val items: List<MediaSummary> = emptyList(),
    val errorMessage: String? = null
)
