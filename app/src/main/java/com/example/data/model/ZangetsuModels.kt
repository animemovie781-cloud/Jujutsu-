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

data class GenreCardItem(
    val name: String,
    val backdropUrl: String = ""
)

data class GenresGridState(
    val isLoading: Boolean = false,
    val mode: CatalogSourceMode = CatalogSourceMode.ANIME,
    val genres: List<GenreCardItem> = emptyList()
)

data class GenreCatalogState(
    val genre: String = "",
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val page: Int = 1,
    val hasMore: Boolean = true,
    val items: List<MediaSummary> = emptyList(),
    val errorMessage: String? = null
)

enum class LanguageCatalogCategory(val label: String, val channelId: Int) {
    MOVIE("Movie", 1),
    TV_SERIES("TV/Series", 2),
    ANIME("Anime", 1006)
}

enum class LanguageCatalogSort(val label: String, val apiValue: String) {
    HOTTEST("Popular", "Popular"),
    LATEST("Latest", "Latest"),
    RATING("Top Rated", "Rating")
}

data class LanguageCatalogState(
    val language: String = "Hindi",
    val category: LanguageCatalogCategory = LanguageCatalogCategory.ANIME,
    val genre: String = "All",
    val country: String = "All",
    val year: String = "All",
    val sort: LanguageCatalogSort = LanguageCatalogSort.HOTTEST,
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val page: Int = 1,
    val hasMore: Boolean = true,
    val items: List<MediaSummary> = emptyList(),
    val errorMessage: String? = null
)

enum class DetailTab(val label: String) {
    EPISODES("Episodes"),
    CAST("Cast"),
    RELATIONS("Relations"),
    DETAILS("Details")
}

data class EpisodeMetadata(
    val season: Int,
    val episode: Int,
    val title: String = "",
    val thumbnailUrl: String? = null,
    val rating: String? = null,
    val runtimeMin: Int? = null,
    val airDate: String? = null,
    val overview: String? = null
)

data class CastMember(
    val id: String,
    val name: String,
    val role: String = "",
    val imageUrl: String = "",
    val voiceActorName: String? = null,
    val voiceActorImageUrl: String? = null
)

data class RelatedMediaItem(
    val subjectId: String,
    val title: String,
    val posterUrl: String,
    val relationLabel: String,
    val format: String = "",
    val year: String = "",
    val rating: String = "",
    val isSeries: Boolean = true
)

data class RichMediaExtras(
    val status: String = "",
    val creators: List<String> = emptyList(),
    val cast: List<CastMember> = emptyList(),
    val relations: List<RelatedMediaItem> = emptyList(),
    val externalWebUrl: String = "",
    val formatLabel: String = "",
    val nativeTitle: String = "",
    val romajiTitle: String = "",
    val seasonAirLabel: String = "",
    val sourceMaterial: String = "",
    val popularity: Int = 0,
    val tmdbId: Int? = null,
    val anilistId: Int? = null,
    val bannerUrl: String? = null,
    val streamingEpisodeThumbnails: Map<Int, EpisodeMetadata> = emptyMap()
)
