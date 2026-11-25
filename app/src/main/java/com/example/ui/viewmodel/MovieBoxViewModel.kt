package com.example.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.CineStreamDatabase
import com.example.data.local.DownloadItemEntity
import com.example.data.local.SearchHistoryEntity
import com.example.data.local.UserPreferenceEntity
import com.example.data.local.WatchHistoryEntity
import com.example.data.local.WatchlistEntity
import com.example.download.DownloadEngine
import com.example.data.model.CaptionTrack
import com.example.data.model.CatalogSourceMode
import com.example.data.model.DetailResponse
import com.example.data.model.DiagnosticsResponse
import com.example.data.model.DubOption
import com.example.data.model.EpisodeMetadata
import com.example.data.model.EpisodesResponse
import com.example.data.model.GenreCardItem
import com.example.data.model.GenreCatalogState
import com.example.data.model.GenreSheetState
import com.example.data.model.GenresGridState
import com.example.data.model.HealthResponse
import com.example.data.model.HomeFeed
import com.example.data.model.LanguageCatalogCategory
import com.example.data.model.LanguageCatalogSort
import com.example.data.model.LanguageCatalogState
import com.example.data.model.MediaSummary
import com.example.data.model.NormalizedStreamSource
import com.example.data.model.ProviderCatalogState
import com.example.data.model.ProviderMediaFilter
import com.example.data.model.ProviderSortOption
import com.example.data.model.RichMediaExtras
import com.example.data.model.ScheduleSheetState
import com.example.data.model.SeasonInfo
import com.example.data.model.StreamSource
import com.example.data.model.StreamingServiceItem
import com.example.data.model.SuggestItem
import com.example.data.network.MovieBoxApiClient
import com.example.data.preferences.AppSettings
import com.example.data.preferences.SettingsDataStore
import com.example.data.repository.ApiResult
import com.example.data.repository.ErrorKind
import com.example.data.repository.MovieBoxRepository
import com.example.BuildConfig
import com.example.player.SubtitleDelayProcessor
import com.example.player.VideoCacheManager
import com.example.update.AppUpdateDownloadState
import com.example.update.AppUpdateManager
import com.example.update.AppUpdateUiState
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CatalogState(
    val items: List<MediaSummary> = emptyList(),
    val page: Int = 1,
    val sort: String = "RECOMMEND",
    val isLoadingInitial: Boolean = false,
    val isLoadingMore: Boolean = false,
    val hasMore: Boolean = true,
    val error: ApiResult.Error? = null
)

data class SearchUiState(
    val query: String = "",
    val suggestions: List<SuggestItem> = emptyList(),
    val isSuggestLoading: Boolean = false,
    val results: List<MediaSummary> = emptyList(),
    val page: Int = 1,
    val isSearching: Boolean = false,
    val isLoadingMore: Boolean = false,
    val hasMore: Boolean = false,
    val hasSearched: Boolean = false,
    val error: ApiResult.Error? = null
)

data class DetailUiState(
    val subjectId: String = "",
    val playableSubjectId: String? = null,
    val isResolvingStreamSource: Boolean = false,
    val streamMatchNotFound: Boolean = false,
    val detailState: ApiResult<DetailResponse> = ApiResult.Loading,
    val episodesState: ApiResult<EpisodesResponse>? = null,
    val selectedSeason: Int = 1,
    val selectedDubSubjectId: String? = null,
    val resumeHistory: WatchHistoryEntity? = null,
    val richExtras: RichMediaExtras = RichMediaExtras(),
    val isLoadingRichExtras: Boolean = false,
    val episodeMetadataBySeason: Map<Int, Map<Int, EpisodeMetadata>> = emptyMap(),
    val isNotified: Boolean = false
)

data class PlayerUiState(
    val rootSubjectId: String = "",
    val activeStreamSubjectId: String = "",
    val title: String = "",
    val posterUrl: String = "",
    val isSeries: Boolean = false,
    val season: Int = 0,
    val episode: Int = 0,
    val detailPath: String? = null,
    val totalEpisodesInSeason: Int = 0,
    val availableSeasons: List<Int> = emptyList(),
    val seasonEpisodeCounts: Map<Int, Int> = emptyMap(),
    val availableDubs: List<DubOption> = emptyList(),
    val isLoadingStreams: Boolean = false,
    val streamError: ApiResult.Error? = null,
    val streams: List<StreamSource> = emptyList(),
    val selectedStream: StreamSource? = null,
    val captions: List<CaptionTrack> = emptyList(),
    val selectedCaption: CaptionTrack? = null,
    val preparedSubtitleUri: Uri? = null,
    val preparedSubtitleIsVtt: Boolean = false,
    val subtitleErrorMessage: String? = null,
    val subtitleDelayMs: Long = 0L,
    val playbackSpeed: Float = 1.0f,
    val resumePositionMs: Long = 0L,
    val diagnosticsState: ApiResult<DiagnosticsResponse>? = null,
    val vlcSources: List<NormalizedStreamSource> = emptyList(),
    val vlcError: String? = null
)

@OptIn(FlowPreview::class)
class MovieBoxViewModel(application: Application) : AndroidViewModel(application) {

    private val database = CineStreamDatabase.getInstance(application)
    val settingsStore = SettingsDataStore(application)
    val repository = MovieBoxRepository(
        api = MovieBoxApiClient.service,
        dao = database.cineStreamDao(),
        appContext = application
    )

    val appSettings: StateFlow<AppSettings> = settingsStore.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = AppSettings()
    )

    val watchlist: StateFlow<List<WatchlistEntity>> = repository.observeWatchlist().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val watchHistory: StateFlow<List<WatchHistoryEntity>> = repository.observeWatchHistory().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val searchHistory: StateFlow<List<SearchHistoryEntity>> = repository.observeSearchHistory().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    private val downloadEngine = DownloadEngine(
        appContext = application,
        dao = database.cineStreamDao(),
        repository = repository,
        settingsStore = settingsStore
    )

    val downloads: StateFlow<List<DownloadItemEntity>> = repository.observeDownloads().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    private val _homeState = MutableStateFlow<ApiResult<HomeFeed>>(ApiResult.Loading)
    val homeState: StateFlow<ApiResult<HomeFeed>> = _homeState.asStateFlow()

    private val _catalogSourceMode = MutableStateFlow(CatalogSourceMode.ANIME)
    val catalogSourceMode: StateFlow<CatalogSourceMode> = _catalogSourceMode.asStateFlow()

    private val _streamingServices = MutableStateFlow<List<StreamingServiceItem>>(emptyList())
    val streamingServices: StateFlow<List<StreamingServiceItem>> = _streamingServices.asStateFlow()

    private val _providerCatalogState = MutableStateFlow(ProviderCatalogState())
    val providerCatalogState: StateFlow<ProviderCatalogState> = _providerCatalogState.asStateFlow()

    private val _scheduleSheetState = MutableStateFlow(ScheduleSheetState())
    val scheduleSheetState: StateFlow<ScheduleSheetState> = _scheduleSheetState.asStateFlow()

    private val _genreSheetState = MutableStateFlow(GenreSheetState())
    val genreSheetState: StateFlow<GenreSheetState> = _genreSheetState.asStateFlow()

    private val _genresGridState = MutableStateFlow(GenresGridState())
    val genresGridState: StateFlow<GenresGridState> = _genresGridState.asStateFlow()

    private val _genreCatalogState = MutableStateFlow(GenreCatalogState())
    val genreCatalogState: StateFlow<GenreCatalogState> = _genreCatalogState.asStateFlow()

    private val _languageCatalogState = MutableStateFlow(LanguageCatalogState())
    val languageCatalogState: StateFlow<LanguageCatalogState> = _languageCatalogState.asStateFlow()

    private var genresGridJob: Job? = null
    private var genreCatalogJob: Job? = null
    private var languageCatalogJob: Job? = null

    private val _resolvingTitle = MutableStateFlow<String?>(null)
    val resolvingTitle: StateFlow<String?> = _resolvingTitle.asStateFlow()

    private val _moviesState = MutableStateFlow(CatalogState())
    val moviesState: StateFlow<CatalogState> = _moviesState.asStateFlow()

    private val _seriesState = MutableStateFlow(CatalogState())
    val seriesState: StateFlow<CatalogState> = _seriesState.asStateFlow()

    private val _searchState = MutableStateFlow(SearchUiState())
    val searchState: StateFlow<SearchUiState> = _searchState.asStateFlow()

    private val _detailState = MutableStateFlow(DetailUiState())
    val detailState: StateFlow<DetailUiState> = _detailState.asStateFlow()

    private val _playerState = MutableStateFlow(PlayerUiState())
    val playerState: StateFlow<PlayerUiState> = _playerState.asStateFlow()

    private val _healthState = MutableStateFlow<ApiResult<HealthResponse>?>(null)
    val healthState: StateFlow<ApiResult<HealthResponse>?> = _healthState.asStateFlow()

    private val suggestQueryFlow = MutableStateFlow("")
    private var detailJob: Job? = null
    private var streamJob: Job? = null
    private var subtitleJob: Job? = null
    private val failedStreamUrlsInSession = mutableSetOf<String>()
    private val failedHostsInSession = mutableSetOf<String>()

    init {
        loadHome()
        loadStreamingServices()
        loadMoviesInitial()
        loadSeriesInitial()
        observeDebouncedSuggestions()
    }

    private fun observeDebouncedSuggestions() {
        viewModelScope.launch {
            suggestQueryFlow
                .debounce(320)
                .distinctUntilChanged()
                .collectLatest { q ->
                    if (q.trim().length < 2) {
                        _searchState.update { it.copy(suggestions = emptyList(), isSuggestLoading = false) }
                        return@collectLatest
                    }
                    _searchState.update { it.copy(isSuggestLoading = true) }
                    when (val res = repository.searchSuggest(q.trim())) {
                        is ApiResult.Success -> _searchState.update {
                            it.copy(suggestions = res.data, isSuggestLoading = false)
                        }
                        else -> _searchState.update { it.copy(isSuggestLoading = false) }
                    }
                }
        }
    }

    // ---------- Home & Zangetsu Discovery ----------
    fun loadHome(forceRefresh: Boolean = false) {
        viewModelScope.launch {
            _homeState.value = ApiResult.Loading
            _homeState.value = repository.getHomeFeedByMode(_catalogSourceMode.value, forceRefresh)
        }
    }

    fun setCatalogSourceMode(mode: CatalogSourceMode) {
        if (_catalogSourceMode.value == mode) return
        _catalogSourceMode.value = mode
        loadHome(forceRefresh = true)
    }

    fun loadStreamingServices(region: String = "IN") {
        viewModelScope.launch {
            val services = repository.getStreamingServices(region)
            if (services.isNotEmpty()) {
                _streamingServices.value = services
            }
        }
    }

    fun openStreamingProvider(service: StreamingServiceItem, region: String = "IN") {
        viewModelScope.launch {
            _providerCatalogState.value = ProviderCatalogState(
                service = service,
                isLoading = true,
                currentPage = 1,
                hasMore = true,
                mediaFilter = ProviderMediaFilter.ALL,
                sortOption = ProviderSortOption.POPULARITY
            )
            when (
                val res = repository.discoverByStreamingProvider(
                    providerId = service.providerId,
                    region = region,
                    page = 1,
                    mediaFilter = ProviderMediaFilter.ALL,
                    sortOption = ProviderSortOption.POPULARITY
                )
            ) {
                is ApiResult.Success -> _providerCatalogState.update {
                    it.copy(
                        isLoading = false,
                        items = res.data,
                        currentPage = 1,
                        hasMore = res.data.isNotEmpty(),
                        errorMessage = if (res.data.isEmpty()) "No titles returned for ${service.name}." else null
                    )
                }
                is ApiResult.Error -> _providerCatalogState.update {
                    it.copy(
                        isLoading = false,
                        hasMore = false,
                        errorMessage = res.message
                    )
                }
                ApiResult.Loading -> Unit
            }
        }
    }

    fun ensureStreamingProviderLoaded(providerId: Int, region: String = "IN") {
        val current = _providerCatalogState.value
        if (current.service?.providerId == providerId && (current.items.isNotEmpty() || current.isLoading)) {
            return
        }
        viewModelScope.launch {
            var services = _streamingServices.value
            if (services.isEmpty()) {
                services = repository.getStreamingServices(region)
                if (services.isNotEmpty()) _streamingServices.value = services
            }
            val service = services.firstOrNull { it.providerId == providerId }
                ?: StreamingServiceItem(
                    providerId = providerId,
                    name = "Streaming Service",
                    logoUrl = "",
                    priority = 999,
                    brandColorHex = 0xFF1A1A22
                )
            openStreamingProvider(service, region)
        }
    }

    fun updateStreamingProviderFilter(
        mediaFilter: ProviderMediaFilter,
        sortOption: ProviderSortOption,
        region: String = "IN"
    ) {
        val service = _providerCatalogState.value.service ?: return
        viewModelScope.launch {
            _providerCatalogState.update {
                it.copy(
                    isLoading = true,
                    isLoadingMore = false,
                    items = emptyList(),
                    currentPage = 1,
                    hasMore = true,
                    mediaFilter = mediaFilter,
                    sortOption = sortOption,
                    errorMessage = null
                )
            }
            when (
                val res = repository.discoverByStreamingProvider(
                    providerId = service.providerId,
                    region = region,
                    page = 1,
                    mediaFilter = mediaFilter,
                    sortOption = sortOption
                )
            ) {
                is ApiResult.Success -> _providerCatalogState.update {
                    it.copy(
                        isLoading = false,
                        items = res.data,
                        currentPage = 1,
                        hasMore = res.data.isNotEmpty(),
                        errorMessage = if (res.data.isEmpty()) "No matching titles for ${service.name}." else null
                    )
                }
                is ApiResult.Error -> _providerCatalogState.update {
                    it.copy(
                        isLoading = false,
                        hasMore = false,
                        errorMessage = res.message
                    )
                }
                ApiResult.Loading -> Unit
            }
        }
    }

    fun loadMoreStreamingProvider(region: String = "IN") {
        val current = _providerCatalogState.value
        val service = current.service ?: return
        if (current.isLoading || current.isLoadingMore || !current.hasMore) return

        val nextPage = current.currentPage + 1
        viewModelScope.launch {
            _providerCatalogState.update { it.copy(isLoadingMore = true) }
            when (
                val res = repository.discoverByStreamingProvider(
                    providerId = service.providerId,
                    region = region,
                    page = nextPage,
                    mediaFilter = current.mediaFilter,
                    sortOption = current.sortOption
                )
            ) {
                is ApiResult.Success -> _providerCatalogState.update { state ->
                    val merged = (state.items + res.data).distinctBy { it.subjectId }
                    state.copy(
                        isLoadingMore = false,
                        items = merged,
                        currentPage = nextPage,
                        hasMore = res.data.isNotEmpty()
                    )
                }
                is ApiResult.Error -> _providerCatalogState.update {
                    it.copy(isLoadingMore = false, hasMore = false)
                }
                ApiResult.Loading -> Unit
            }
        }
    }

    fun dismissStreamingProvider() {
        _providerCatalogState.value = ProviderCatalogState()
    }

    fun openScheduleSheet() {
        viewModelScope.launch {
            _scheduleSheetState.value = ScheduleSheetState(isOpen = true, isLoading = true)
            when (val res = repository.getAiringSchedule()) {
                is ApiResult.Success -> _scheduleSheetState.value = ScheduleSheetState(
                    isOpen = true,
                    isLoading = false,
                    items = res.data,
                    errorMessage = if (res.data.isEmpty()) "No upcoming schedule items right now." else null
                )
                is ApiResult.Error -> _scheduleSheetState.value = ScheduleSheetState(
                    isOpen = true,
                    isLoading = false,
                    errorMessage = res.message
                )
                ApiResult.Loading -> Unit
            }
        }
    }

    fun dismissScheduleSheet() {
        _scheduleSheetState.value = ScheduleSheetState()
    }

    fun openGenreSheet(initialGenre: String = "Action") {
        _genreSheetState.value = GenreSheetState(isOpen = true, selectedGenre = initialGenre, isLoading = true)
        selectGenre(initialGenre)
    }

    fun selectGenre(genre: String) {
        viewModelScope.launch {
            _genreSheetState.update { it.copy(isOpen = true, selectedGenre = genre, isLoading = true, errorMessage = null) }
            when (val res = repository.discoverByGenre(genre, _catalogSourceMode.value)) {
                is ApiResult.Success -> _genreSheetState.value = GenreSheetState(
                    isOpen = true,
                    selectedGenre = genre,
                    isLoading = false,
                    items = res.data,
                    errorMessage = if (res.data.isEmpty()) "No titles found for $genre." else null
                )
                is ApiResult.Error -> _genreSheetState.value = GenreSheetState(
                    isOpen = true,
                    selectedGenre = genre,
                    isLoading = false,
                    errorMessage = res.message
                )
                ApiResult.Loading -> Unit
            }
        }
    }

    fun dismissGenreSheet() {
        _genreSheetState.value = GenreSheetState()
    }

    fun loadGenresGrid(forceRefresh: Boolean = false) {
        val mode = _catalogSourceMode.value
        val existing = _genresGridState.value
        if (!forceRefresh && existing.mode == mode && existing.genres.any { it.backdropUrl.isNotBlank() }) {
            return
        }
        // Immediately render all 18 genre tiles so the screen opens with zero blank delay
        val initialCards = repository.getGenreNamesForMode(mode).map { GenreCardItem(name = it) }
        _genresGridState.value = GenresGridState(
            isLoading = true,
            mode = mode,
            genres = if (existing.mode == mode && existing.genres.isNotEmpty()) existing.genres else initialCards
        )
        genresGridJob?.cancel()
        genresGridJob = viewModelScope.launch {
            val loaded = repository.getGenreCards(mode, forceRefresh)
            _genresGridState.value = GenresGridState(
                isLoading = false,
                mode = mode,
                genres = loaded.ifEmpty { initialCards }
            )
        }
    }

    fun openGenreCatalog(genre: String, forceRefresh: Boolean = false) {
        val existing = _genreCatalogState.value
        if (!forceRefresh && existing.genre == genre && existing.items.isNotEmpty()) {
            return
        }
        genreCatalogJob?.cancel()
        _genreCatalogState.value = GenreCatalogState(
            genre = genre,
            isLoading = true,
            page = 1,
            hasMore = true
        )
        genreCatalogJob = viewModelScope.launch {
            when (val res = repository.discoverByGenre(genre, _catalogSourceMode.value, page = 1)) {
                is ApiResult.Success -> _genreCatalogState.value = GenreCatalogState(
                    genre = genre,
                    isLoading = false,
                    page = 1,
                    hasMore = res.data.size >= 16,
                    items = res.data,
                    errorMessage = if (res.data.isEmpty()) "No titles found for $genre." else null
                )
                is ApiResult.Error -> _genreCatalogState.value = GenreCatalogState(
                    genre = genre,
                    isLoading = false,
                    page = 1,
                    hasMore = false,
                    errorMessage = res.message
                )
                ApiResult.Loading -> Unit
            }
        }
    }

    fun loadMoreGenreCatalog() {
        val cur = _genreCatalogState.value
        if (cur.genre.isBlank() || cur.isLoading || cur.isLoadingMore || !cur.hasMore) return
        val nextPage = cur.page + 1
        _genreCatalogState.update { it.copy(isLoadingMore = true) }
        viewModelScope.launch {
            when (val res = repository.discoverByGenre(cur.genre, _catalogSourceMode.value, page = nextPage)) {
                is ApiResult.Success -> {
                    val merged = (cur.items + res.data).distinctBy { it.subjectId }
                    _genreCatalogState.update {
                        it.copy(
                            isLoadingMore = false,
                            page = nextPage,
                            hasMore = res.data.size >= 12 && merged.size > cur.items.size,
                            items = merged
                        )
                    }
                }
                is ApiResult.Error -> _genreCatalogState.update {
                    it.copy(isLoadingMore = false, hasMore = false)
                }
                ApiResult.Loading -> Unit
            }
        }
    }

    fun openLanguageCatalog(
        language: String,
        initialCategory: LanguageCatalogCategory = LanguageCatalogCategory.ANIME,
        forceRefresh: Boolean = false
    ) {
        val cleanLang = language.trim().ifBlank { "Hindi" }
        val existing = _languageCatalogState.value
        if (!forceRefresh &&
            existing.language.equals(cleanLang, ignoreCase = true) &&
            existing.category == initialCategory &&
            existing.genre == "All" &&
            existing.country == "All" &&
            existing.year == "All" &&
            existing.items.isNotEmpty()
        ) {
            return
        }
        fetchLanguageCatalogPage1(
            LanguageCatalogState(
                language = cleanLang,
                category = initialCategory,
                genre = "All",
                country = "All",
                year = "All",
                sort = LanguageCatalogSort.HOTTEST,
                isLoading = true,
                page = 1,
                hasMore = true
            )
        )
    }

    fun updateLanguageCatalogFilter(
        language: String? = null,
        category: LanguageCatalogCategory? = null,
        genre: String? = null,
        country: String? = null,
        year: String? = null,
        sort: LanguageCatalogSort? = null
    ) {
        val cur = _languageCatalogState.value
        val next = cur.copy(
            language = language?.trim()?.ifBlank { cur.language } ?: cur.language,
            category = category ?: cur.category,
            genre = genre ?: cur.genre,
            country = country ?: cur.country,
            year = year ?: cur.year,
            sort = sort ?: cur.sort,
            isLoading = true,
            isLoadingMore = false,
            page = 1,
            hasMore = true,
            items = emptyList(),
            errorMessage = null
        )
        fetchLanguageCatalogPage1(next)
    }

    private fun fetchLanguageCatalogPage1(targetState: LanguageCatalogState) {
        languageCatalogJob?.cancel()
        _languageCatalogState.value = targetState
        languageCatalogJob = viewModelScope.launch {
            when (
                val res = repository.discoverByLanguage(
                    language = targetState.language,
                    category = targetState.category,
                    genre = targetState.genre,
                    country = targetState.country,
                    year = targetState.year,
                    sort = targetState.sort,
                    page = 1,
                    perPage = 24
                )
            ) {
                is ApiResult.Success -> _languageCatalogState.value = targetState.copy(
                    isLoading = false,
                    page = 1,
                    hasMore = res.data.size >= 8,
                    items = res.data,
                    errorMessage = if (res.data.isEmpty()) {
                        "No ${targetState.language} ${targetState.category.label.lowercase()} titles matched your filters."
                    } else null
                )
                is ApiResult.Error -> _languageCatalogState.value = targetState.copy(
                    isLoading = false,
                    page = 1,
                    hasMore = false,
                    errorMessage = res.message
                )
                ApiResult.Loading -> Unit
            }
        }
    }

    fun loadMoreLanguageCatalog() {
        val cur = _languageCatalogState.value
        if (cur.isLoading || cur.isLoadingMore || !cur.hasMore) return
        val nextPage = cur.page + 1
        _languageCatalogState.update { it.copy(isLoadingMore = true) }
        viewModelScope.launch {
            when (
                val res = repository.discoverByLanguage(
                    language = cur.language,
                    category = cur.category,
                    genre = cur.genre,
                    country = cur.country,
                    year = cur.year,
                    sort = cur.sort,
                    page = nextPage,
                    perPage = 24
                )
            ) {
                is ApiResult.Success -> {
                    val merged = (cur.items + res.data).distinctBy { it.subjectId }
                    val addedNew = merged.size > cur.items.size
                    _languageCatalogState.update {
                        it.copy(
                            isLoadingMore = false,
                            page = nextPage,
                            hasMore = addedNew && res.data.isNotEmpty() && nextPage < 10,
                            items = merged
                        )
                    }
                }
                is ApiResult.Error -> _languageCatalogState.update {
                    it.copy(isLoadingMore = false, hasMore = false)
                }
                ApiResult.Loading -> Unit
            }
        }
    }

    fun cacheSummary(item: MediaSummary) {
        repository.cacheSummary(item)
    }

    fun resolveMediaItem(
        item: MediaSummary,
        onResolved: (String) -> Unit,
        onFallbackSearch: (String) -> Unit
    ) {
        if (!item.subjectId.startsWith("tmdb:") && !item.subjectId.startsWith("anilist:")) {
            onResolved(item.subjectId)
            return
        }
        viewModelScope.launch {
            _resolvingTitle.value = item.title
            val resolvedId = repository.resolvePlayableSubjectId(item)
            _resolvingTitle.value = null
            if (!resolvedId.isNullOrBlank()) {
                onResolved(resolvedId)
            } else {
                onSearchQueryChanged(item.title)
                submitSearch(item.title)
                onFallbackSearch(item.title)
            }
        }
    }

    // ---------- Movies Listing ----------
    fun loadMoviesInitial(sort: String = _moviesState.value.sort) {
        viewModelScope.launch {
            _moviesState.update {
                it.copy(isLoadingInitial = true, error = null, sort = sort, page = 1, items = emptyList(), hasMore = true)
            }
            when (val res = repository.getMoviesPage(page = 1, perPage = 24, sort = sort)) {
                is ApiResult.Success -> _moviesState.update {
                    it.copy(
                        items = res.data,
                        page = 1,
                        isLoadingInitial = false,
                        hasMore = res.data.size >= 24,
                        error = null
                    )
                }
                is ApiResult.Error -> _moviesState.update {
                    it.copy(isLoadingInitial = false, error = res)
                }
                ApiResult.Loading -> Unit
            }
        }
    }

    fun loadMoreMovies() {
        val current = _moviesState.value
        if (current.isLoadingInitial || current.isLoadingMore || !current.hasMore) return
        val nextPage = current.page + 1
        viewModelScope.launch {
            _moviesState.update { it.copy(isLoadingMore = true, error = null) }
            when (val res = repository.getMoviesPage(page = nextPage, perPage = 24, sort = current.sort)) {
                is ApiResult.Success -> _moviesState.update {
                    val combined = (it.items + res.data).distinctBy { m -> m.subjectId }
                    it.copy(
                        items = combined,
                        page = nextPage,
                        isLoadingMore = false,
                        hasMore = res.data.size >= 24
                    )
                }
                is ApiResult.Error -> _moviesState.update {
                    it.copy(isLoadingMore = false, error = res)
                }
                ApiResult.Loading -> Unit
            }
        }
    }

    // ---------- Series Listing ----------
    fun loadSeriesInitial(sort: String = _seriesState.value.sort) {
        viewModelScope.launch {
            _seriesState.update {
                it.copy(isLoadingInitial = true, error = null, sort = sort, page = 1, items = emptyList(), hasMore = true)
            }
            when (val res = repository.getSeriesPage(page = 1, perPage = 24, sort = sort)) {
                is ApiResult.Success -> _seriesState.update {
                    it.copy(
                        items = res.data,
                        page = 1,
                        isLoadingInitial = false,
                        hasMore = res.data.size >= 24,
                        error = null
                    )
                }
                is ApiResult.Error -> _seriesState.update {
                    it.copy(isLoadingInitial = false, error = res)
                }
                ApiResult.Loading -> Unit
            }
        }
    }

    fun loadMoreSeries() {
        val current = _seriesState.value
        if (current.isLoadingInitial || current.isLoadingMore || !current.hasMore) return
        val nextPage = current.page + 1
        viewModelScope.launch {
            _seriesState.update { it.copy(isLoadingMore = true, error = null) }
            when (val res = repository.getSeriesPage(page = nextPage, perPage = 24, sort = current.sort)) {
                is ApiResult.Success -> _seriesState.update {
                    val combined = (it.items + res.data).distinctBy { m -> m.subjectId }
                    it.copy(
                        items = combined,
                        page = nextPage,
                        isLoadingMore = false,
                        hasMore = res.data.size >= 24
                    )
                }
                is ApiResult.Error -> _seriesState.update {
                    it.copy(isLoadingMore = false, error = res)
                }
                ApiResult.Loading -> Unit
            }
        }
    }

    // ---------- Search ----------
    fun onSearchQueryChanged(query: String) {
        _searchState.update { it.copy(query = query) }
        suggestQueryFlow.value = query
        if (query.isBlank()) {
            _searchState.update {
                it.copy(suggestions = emptyList(), results = emptyList(), hasSearched = false, error = null)
            }
        }
    }

    fun submitSearch(queryOverride: String? = null) {
        val q = (queryOverride ?: _searchState.value.query).trim()
        if (q.isEmpty()) return
        viewModelScope.launch {
            repository.saveSearchQuery(q)
            _searchState.update {
                it.copy(
                    query = q,
                    suggestions = emptyList(),
                    isSearching = true,
                    hasSearched = true,
                    page = 1,
                    error = null
                )
            }
            when (val res = repository.search(q, page = 1, perPage = 20)) {
                is ApiResult.Success -> _searchState.update {
                    it.copy(
                        results = res.data,
                        page = 1,
                        isSearching = false,
                        hasMore = res.data.size >= 20,
                        error = null
                    )
                }
                is ApiResult.Error -> _searchState.update {
                    it.copy(isSearching = false, results = emptyList(), error = res)
                }
                ApiResult.Loading -> Unit
            }
        }
    }

    fun loadMoreSearchResults() {
        val current = _searchState.value
        if (current.isSearching || current.isLoadingMore || !current.hasMore || current.query.isBlank()) return
        val nextPage = current.page + 1
        viewModelScope.launch {
            _searchState.update { it.copy(isLoadingMore = true, error = null) }
            when (val res = repository.search(current.query.trim(), page = nextPage, perPage = 20)) {
                is ApiResult.Success -> _searchState.update {
                    val combined = (it.results + res.data).distinctBy { m -> m.subjectId }
                    it.copy(
                        results = combined,
                        page = nextPage,
                        isLoadingMore = false,
                        hasMore = res.data.size >= 20
                    )
                }
                is ApiResult.Error -> _searchState.update {
                    it.copy(isLoadingMore = false, error = res)
                }
                ApiResult.Loading -> Unit
            }
        }
    }

    fun deleteSearchQuery(query: String) {
        viewModelScope.launch { repository.deleteSearchQuery(query) }
    }

    fun clearSearchHistory() {
        viewModelScope.launch { repository.clearSearchHistory() }
    }

    // ---------- Details & Episodes ----------
    private val notifyPrefs by lazy {
        getApplication<Application>().getSharedPreferences("cinestream_notify_prefs", android.content.Context.MODE_PRIVATE)
    }
    private var richExtrasJob: Job? = null
    private var seasonMetaJob: Job? = null

    fun loadDetail(subjectId: String, forceRefresh: Boolean = false) {
        detailJob?.cancel()
        richExtrasJob?.cancel()
        seasonMetaJob?.cancel()
        detailJob = viewModelScope.launch {
            val isExternal = subjectId.startsWith("anilist:") || subjectId.startsWith("tmdb:")
            val savedNotify = notifyPrefs.getBoolean("notify_$subjectId", false)
            _detailState.value = DetailUiState(
                subjectId = subjectId,
                playableSubjectId = if (isExternal) null else subjectId,
                isResolvingStreamSource = isExternal,
                streamMatchNotFound = false,
                detailState = ApiResult.Loading,
                episodesState = null,
                isLoadingRichExtras = true,
                isNotified = savedNotify
            )

            val detailRes = repository.getDetail(subjectId, forceRefresh)
            val cachedSummary = repository.getCachedSummary(subjectId)

            if (detailRes !is ApiResult.Success) {
                _detailState.update {
                    it.copy(detailState = detailRes, isResolvingStreamSource = false, isLoadingRichExtras = false)
                }
                return@launch
            }

            // Ensure series status is preserved if opened from a Series card or embedded seasons exist
            val rawDetail = detailRes.data
            val effectiveDetail = if ((cachedSummary?.isSeries == true || !rawDetail.seasons.isNullOrEmpty()) && !rawDetail.isSeries) {
                rawDetail.copy(subjectType = 2, type = "Series")
            } else {
                rawDetail
            }

            // Immediately populate episodesState from DetailResponse.seasons if present, or fetch right away
            val embeddedSeasons = effectiveDetail.seasons.orEmpty()
            val initialEpisodesState: ApiResult<EpisodesResponse>? = when {
                !effectiveDetail.isSeries -> null
                embeddedSeasons.isNotEmpty() -> ApiResult.Success(
                    EpisodesResponse(subjectId = subjectId, seasons = embeddedSeasons)
                )
                else -> ApiResult.Loading
            }
            val initialSeasonNum = embeddedSeasons.firstOrNull()?.season ?: 1

            _detailState.update {
                it.copy(
                    detailState = ApiResult.Success(effectiveDetail),
                    episodesState = initialEpisodesState,
                    selectedSeason = initialSeasonNum
                )
            }

            // Fetch rich Zangetsu extras (Cast, Creators, Relations, Status, Episode Thumbnails/Titles) in parallel
            richExtrasJob = viewModelScope.launch {
                val extras = repository.getRichMediaExtras(subjectId, effectiveDetail, forceRefresh)
                if (_detailState.value.subjectId != subjectId) return@launch
                _detailState.update {
                    it.copy(richExtras = extras, isLoadingRichExtras = false)
                }
                if (effectiveDetail.isSeries) {
                    val activeSe = _detailState.value.selectedSeason.coerceAtLeast(1)
                    val curSeasons = (_detailState.value.episodesState as? ApiResult.Success)?.data?.seasons
                        ?: effectiveDetail.seasons.orEmpty()
                    loadSeasonEpisodeMetadata(
                        subjectId = subjectId,
                        title = effectiveDetail.title.orEmpty(),
                        season = activeSe,
                        tmdbId = extras.tmdbId,
                        seasons = curSeasons,
                        year = effectiveDetail.releaseDate?.take(4),
                        forceRefresh = forceRefresh
                    )
                }
            }

            // Fetch or enrich metadata seasons & episodes immediately if not already multi-season
            if (effectiveDetail.isSeries && embeddedSeasons.size <= 1) {
                val metaEpRes = repository.getEpisodes(subjectId, forceRefresh)
                if (metaEpRes is ApiResult.Success && metaEpRes.data.seasons.isNotEmpty()) {
                    val firstMetaSeason = metaEpRes.data.seasons.first().season
                    _detailState.update {
                        it.copy(episodesState = metaEpRes, selectedSeason = firstMetaSeason)
                    }
                } else if (!isExternal && embeddedSeasons.isEmpty()) {
                    _detailState.update { it.copy(episodesState = metaEpRes) }
                }
            }

            val targetSubjectId = if (isExternal) {
                val matcherSummary = cachedSummary ?: MediaSummary(
                    subjectId = subjectId,
                    title = effectiveDetail.title.orEmpty(),
                    posterUrl = effectiveDetail.cover.orEmpty(),
                    year = effectiveDetail.releaseDate?.take(4).orEmpty(),
                    isSeries = effectiveDetail.isSeries
                )
                val resolved = repository.resolvePlayableSubjectId(matcherSummary)
                _detailState.update {
                    it.copy(
                        playableSubjectId = resolved,
                        isResolvingStreamSource = false,
                        streamMatchNotFound = resolved == null
                    )
                }
                resolved
            } else {
                subjectId
            }

            val historyId = targetSubjectId ?: subjectId
            val history = repository.getLatestHistoryForSubject(historyId)
                ?: if (historyId != subjectId) repository.getLatestHistoryForSubject(subjectId) else null
            val pref = repository.getUserPreference(historyId)
            _detailState.update {
                val currentSeasons = (it.episodesState as? ApiResult.Success)?.data?.seasons.orEmpty()
                val validHistorySeason = history?.season?.takeIf { s ->
                    s > 0 && (currentSeasons.isEmpty() || currentSeasons.any { info -> info.season == s })
                }
                it.copy(
                    resumeHistory = history,
                    selectedSeason = validHistorySeason ?: it.selectedSeason,
                    selectedDubSubjectId = pref?.preferredAudioSubjectId ?: historyId
                )
            }

            if (targetSubjectId.isNullOrBlank()) {
                // Ensure external series still has seasons displayed even when stream match wasn't automatic
                if (effectiveDetail.isSeries && _detailState.value.episodesState !is ApiResult.Success) {
                    val fallbackEp = repository.getEpisodes(subjectId, forceRefresh)
                    val firstSeason = (fallbackEp as? ApiResult.Success)?.data?.seasons?.firstOrNull()?.season ?: 1
                    _detailState.update {
                        it.copy(episodesState = fallbackEp, selectedSeason = firstSeason)
                    }
                }
                return@launch
            }

            if (isExternal) {
                val mbDetail = repository.getDetail(targetSubjectId, forceRefresh)
                if (mbDetail is ApiResult.Success) {
                    val dubList = mbDetail.data.dubs.orEmpty()
                    val preferredDub = pref?.preferredAudioSubjectId
                        ?.takeIf { prefId -> dubList.any { it.subjectId == prefId } }
                    _detailState.update { current ->
                        val curData = (current.detailState as? ApiResult.Success)?.data
                        val mbSeasons = mbDetail.data.seasons.orEmpty()
                        val curSeasons = curData?.seasons.orEmpty()
                        val bestSeasons = if (mbSeasons.size > curSeasons.size) mbSeasons else curSeasons
                        val merged = curData?.copy(
                            dubs = dubList.ifEmpty { curData.dubs },
                            seasons = bestSeasons.ifEmpty { null }
                        )
                        val resolvedDub = preferredDub ?: current.selectedDubSubjectId ?: targetSubjectId
                        if (merged != null) {
                            current.copy(
                                detailState = ApiResult.Success(merged),
                                selectedDubSubjectId = resolvedDub,
                                playableSubjectId = resolvedDub
                            )
                        } else current
                    }
                }
            }

            if (effectiveDetail.isSeries) {
                val epRes = repository.getEpisodes(targetSubjectId, forceRefresh)
                val mbSeasons = (epRes as? ApiResult.Success)?.data?.seasons.orEmpty()
                val existingSeasons = (_detailState.value.episodesState as? ApiResult.Success)?.data?.seasons.orEmpty()
                val maxTotalEpisodes = maxOf(
                    mbSeasons.sumOf { it.episodeCount },
                    existingSeasons.sumOf { it.episodeCount },
                    effectiveDetail.seasons.orEmpty().sumOf { it.episodeCount }
                )
                val isLikelyAnime = subjectId.startsWith("anilist:") ||
                    effectiveDetail.genre.orEmpty().contains("Animation", ignoreCase = true) ||
                    effectiveDetail.genre.orEmpty().contains("Anime", ignoreCase = true)

                val chosenSeasons = when {
                    existingSeasons.size > mbSeasons.size -> existingSeasons
                    mbSeasons.isNotEmpty() -> mbSeasons
                    else -> existingSeasons
                }
                if (chosenSeasons.isNotEmpty()) {
                    val rawEnriched = if (chosenSeasons.size <= 1) {
                        repository.enrichFlattenedSeasonsIfNeeded(
                            subjectId = targetSubjectId,
                            rawEp = EpisodesResponse(
                                subjectId = targetSubjectId,
                                seasons = listOf(
                                    chosenSeasons.first().copy(
                                        episodeCount = maxOf(chosenSeasons.first().episodeCount, maxTotalEpisodes)
                                    )
                                )
                            ),
                            titleHint = effectiveDetail.title,
                            genreHint = effectiveDetail.genre,
                            yearHint = effectiveDetail.releaseDate
                        ).seasons
                    } else chosenSeasons

                    val enriched = repository.reconcileSeasonsWithTotalEpisodes(
                        seasons = rawEnriched,
                        totalAvailableEpisodes = maxTotalEpisodes,
                        isLikelyAnime = isLikelyAnime
                    )

                    val firstSeason = enriched.first().season
                    val targetSeason = history?.season?.takeIf { hSe -> enriched.any { it.season == hSe } }
                        ?: _detailState.value.selectedSeason.takeIf { curSe -> enriched.any { it.season == curSe } }
                        ?: firstSeason
                    repository.cacheSeasonsForSubject(subjectId, enriched)
                    repository.cacheSeasonsForSubject(targetSubjectId, enriched)
                    _detailState.value.selectedDubSubjectId?.takeIf { it.isNotBlank() }?.let { dubId ->
                        repository.cacheSeasonsForSubject(dubId, enriched)
                    }
                    _detailState.update {
                        val updatedDetail = (it.detailState as? ApiResult.Success)?.data?.copy(seasons = enriched)
                        it.copy(
                            detailState = if (updatedDetail != null) ApiResult.Success(updatedDetail) else it.detailState,
                            episodesState = ApiResult.Success(
                                EpisodesResponse(subjectId = targetSubjectId, seasons = enriched)
                            ),
                            selectedSeason = targetSeason
                        )
                    }
                    val curState = _detailState.value
                    if (!curState.isLoadingRichExtras && curState.episodeMetadataBySeason[targetSeason].isNullOrEmpty()) {
                        loadSeasonEpisodeMetadata(
                            subjectId = subjectId,
                            title = effectiveDetail.title.orEmpty(),
                            season = targetSeason,
                            tmdbId = curState.richExtras.tmdbId,
                            seasons = enriched,
                            year = effectiveDetail.releaseDate?.take(4),
                            forceRefresh = forceRefresh
                        )
                    }
                } else if (_detailState.value.episodesState !is ApiResult.Success) {
                    val fallbackEp = repository.getEpisodes(subjectId, forceRefresh)
                    val firstFallback = (fallbackEp as? ApiResult.Success)?.data?.seasons?.firstOrNull()?.season ?: 1
                    _detailState.update {
                        it.copy(episodesState = fallbackEp, selectedSeason = firstFallback)
                    }
                }
            }
        }
    }

    fun selectSeason(season: Int) {
        _detailState.update { it.copy(selectedSeason = season) }
        val state = _detailState.value
        val detail = (state.detailState as? ApiResult.Success)?.data ?: return
        val curSeasons = (state.episodesState as? ApiResult.Success)?.data?.seasons
            ?: detail.seasons.orEmpty()
        if (state.episodeMetadataBySeason[season].isNullOrEmpty()) {
            loadSeasonEpisodeMetadata(
                subjectId = state.subjectId,
                title = detail.title.orEmpty(),
                season = season,
                tmdbId = state.richExtras.tmdbId,
                seasons = curSeasons,
                year = detail.releaseDate?.take(4)
            )
        }
    }

    private fun loadSeasonEpisodeMetadata(
        subjectId: String,
        title: String,
        season: Int,
        tmdbId: Int?,
        seasons: List<SeasonInfo> = emptyList(),
        year: String? = null,
        forceRefresh: Boolean = false
    ) {
        seasonMetaJob?.cancel()
        seasonMetaJob = viewModelScope.launch {
            val meta = repository.getSeasonEpisodesMetadata(
                subjectId = subjectId,
                title = title,
                season = season,
                tmdbId = tmdbId,
                seasons = seasons,
                year = year,
                forceRefresh = forceRefresh
            )
            if (_detailState.value.subjectId != subjectId || meta.isEmpty()) return@launch
            _detailState.update { current ->
                current.copy(
                    episodeMetadataBySeason = current.episodeMetadataBySeason + (season to meta)
                )
            }
        }
    }

    fun toggleNotifyForDetail(subjectId: String) {
        val next = !_detailState.value.isNotified
        notifyPrefs.edit().putBoolean("notify_$subjectId", next).apply()
        _detailState.update { it.copy(isNotified = next) }
    }

    fun selectDubOption(dubSubjectId: String) {
        val targetId = _detailState.value.playableSubjectId ?: _detailState.value.subjectId
        val activeSeasons = (_detailState.value.episodesState as? ApiResult.Success)?.data?.seasons.orEmpty()
        if (activeSeasons.isNotEmpty()) {
            repository.cacheSeasonsForSubject(dubSubjectId, activeSeasons)
        }
        _detailState.update { it.copy(selectedDubSubjectId = dubSubjectId, playableSubjectId = dubSubjectId) }
        viewModelScope.launch {
            val existing = repository.getUserPreference(targetId)
            repository.saveUserPreference(
                UserPreferenceEntity(
                    subjectId = targetId,
                    preferredQuality = existing?.preferredQuality,
                    preferredAudioSubjectId = dubSubjectId,
                    preferredSubtitleCode = existing?.preferredSubtitleCode
                )
            )
        }
    }

    fun observeIsInWatchlist(subjectId: String): Flow<Boolean> = repository.observeIsInWatchlist(subjectId)

    fun observeSubjectHistory(subjectId: String): Flow<List<WatchHistoryEntity>> =
        repository.observeSubjectHistory(subjectId)

    fun toggleWatchlist(summary: MediaSummary, currentlyInWatchlist: Boolean) {
        viewModelScope.launch { repository.toggleWatchlist(summary, currentlyInWatchlist) }
    }

    fun removeFromWatchlist(subjectId: String) {
        viewModelScope.launch { repository.removeFromWatchlist(subjectId) }
    }

    fun deleteHistoryItem(historyId: String) {
        viewModelScope.launch { repository.deleteHistoryItem(historyId) }
    }

    fun clearWatchHistory() {
        viewModelScope.launch { repository.clearWatchHistory() }
    }

    // ---------- Video Player & Streaming ----------
    fun openPlayer(
        subjectId: String,
        season: Int = 0,
        episode: Int = 0,
        startPositionOverrideMs: Long? = null
    ) {
        streamJob?.cancel()
        subtitleJob?.cancel()

        // Synchronously reset stream/subtitle/position state before any suspend calls so
        // PlayerScreen can never briefly reload or carry over the previous episode's position.
        val prev = _playerState.value
        val sameRoot = prev.rootSubjectId == subjectId
        val initialIsSeries = if (sameRoot) prev.isSeries else (season > 0 || episode > 0)
        val initialSe = if (initialIsSeries) season.coerceAtLeast(1) else 0
        val initialEp = if (initialIsSeries) episode.coerceAtLeast(1) else 0
        _playerState.value = PlayerUiState(
            rootSubjectId = subjectId,
            activeStreamSubjectId = if (sameRoot) prev.activeStreamSubjectId else subjectId,
            title = if (sameRoot) prev.title else "",
            posterUrl = if (sameRoot) prev.posterUrl else "",
            isSeries = initialIsSeries,
            season = initialSe,
            episode = initialEp,
            detailPath = if (sameRoot) prev.detailPath else null,
            totalEpisodesInSeason = if (sameRoot) prev.seasonEpisodeCounts[initialSe] ?: prev.totalEpisodesInSeason else 0,
            availableSeasons = if (sameRoot) prev.availableSeasons else emptyList(),
            seasonEpisodeCounts = if (sameRoot) prev.seasonEpisodeCounts else emptyMap(),
            availableDubs = if (sameRoot) prev.availableDubs else emptyList(),
            isLoadingStreams = true,
            streamError = null,
            streams = emptyList(),
            selectedStream = null,
            captions = emptyList(),
            selectedCaption = null,
            preparedSubtitleUri = null,
            preparedSubtitleIsVtt = false,
            subtitleErrorMessage = null,
            subtitleDelayMs = appSettings.value.subtitleDelayMs,
            playbackSpeed = prev.playbackSpeed,
            resumePositionMs = startPositionOverrideMs ?: 0L
        )

        streamJob = viewModelScope.launch {
            val settings = appSettings.value
            val currentDetailState = _detailState.value
            val activeDetailData = (currentDetailState.detailState as? ApiResult.Success)?.data
                ?.takeIf { detailData ->
                    detailData.subjectId == subjectId ||
                        currentDetailState.subjectId == subjectId ||
                        currentDetailState.playableSubjectId == subjectId ||
                        currentDetailState.selectedDubSubjectId == subjectId ||
                        detailData.dubs?.any { it.subjectId == subjectId } == true
                }
            val cachedDetail = activeDetailData
                ?: (repository.getDetail(subjectId) as? ApiResult.Success)?.data

            val isSeries = cachedDetail?.isSeries ?: (season > 0 || episode > 0)
            val resolvedSe = if (isSeries) season.coerceAtLeast(1) else 0
            val resolvedEp = if (isSeries) episode.coerceAtLeast(1) else 0

            val detailScreenSeasons = if (activeDetailData != null) {
                (currentDetailState.episodesState as? ApiResult.Success)?.data?.seasons.orEmpty()
            } else {
                emptyList()
            }
            val repoSeasons = if (isSeries) {
                (repository.getEpisodes(subjectId) as? ApiResult.Success)?.data?.seasons.orEmpty()
            } else {
                emptyList()
            }
            val effectiveSeasons = if (detailScreenSeasons.size >= repoSeasons.size && detailScreenSeasons.isNotEmpty()) {
                detailScreenSeasons
            } else {
                repoSeasons
            }

            val pref = repository.getUserPreference(subjectId)
            val activeDubSubjectId = pref?.preferredAudioSubjectId
                ?.takeIf { dubId -> cachedDetail?.dubs?.any { it.subjectId == dubId } == true }
                ?: currentDetailState.selectedDubSubjectId?.takeIf { it.isNotBlank() && activeDetailData != null }
                ?: subjectId

            if (effectiveSeasons.size > 1) {
                repository.cacheSeasonsForSubject(subjectId, effectiveSeasons)
                repository.cacheSeasonsForSubject(activeDubSubjectId, effectiveSeasons)
            }

            val seasonMap = effectiveSeasons.associate { it.season to it.episodeCount }
            val availableSeasons = effectiveSeasons.map { it.season }
            val epCount = seasonMap[resolvedSe] ?: 0

            val history = repository.getHistoryForEpisode(subjectId, resolvedSe, resolvedEp, isSeries)
            val isAlreadyFinished = history != null &&
                history.durationMs > 0L &&
                (history.positionMs >= (history.durationMs * 0.95).toLong() ||
                    (history.durationMs - history.positionMs) <= 10_000L)
            val startPos = startPositionOverrideMs
                ?: if (isAlreadyFinished) 0L else (history?.positionMs ?: 0L)

            _playerState.value = PlayerUiState(
                rootSubjectId = subjectId,
                activeStreamSubjectId = activeDubSubjectId,
                title = cachedDetail?.title ?: "Streaming",
                posterUrl = cachedDetail?.cover.orEmpty(),
                isSeries = isSeries,
                season = resolvedSe,
                episode = resolvedEp,
                detailPath = cachedDetail?.detailPath,
                totalEpisodesInSeason = epCount,
                availableSeasons = availableSeasons,
                seasonEpisodeCounts = seasonMap,
                availableDubs = cachedDetail?.dubs.orEmpty(),
                isLoadingStreams = true,
                subtitleDelayMs = settings.subtitleDelayMs,
                playbackSpeed = settings.defaultPlaybackSpeed,
                resumePositionMs = startPos
            )

            fetchStreamsAndCaptions(
                streamSubjectId = activeDubSubjectId,
                season = resolvedSe,
                episode = resolvedEp,
                detailPath = cachedDetail?.detailPath,
                preferredQuality = pref?.preferredQuality ?: settings.defaultQuality,
                preferredSubCode = pref?.preferredSubtitleCode ?: settings.preferredSubtitleCode
            )
        }
    }

    private suspend fun fetchStreamsAndCaptions(
        streamSubjectId: String,
        season: Int,
        episode: Int,
        detailPath: String?,
        preferredQuality: String,
        preferredSubCode: String,
        keepPositionMs: Long? = null
    ) {
        failedStreamUrlsInSession.clear()
        failedHostsInSession.clear()
        _playerState.update {
            it.copy(
                isLoadingStreams = true,
                streamError = null,
                diagnosticsState = null
            )
        }

        // Offline-first playback check when downloaded file exists locally
        val localDownload = repository.getCompletedDownload(streamSubjectId, season, episode)
        if (localDownload != null && downloadEngine.isLocalTargetValid(localDownload.localPath)) {
            val localUri = if (
                localDownload.localPath.startsWith("content://") ||
                localDownload.localPath.startsWith("file://")
            ) {
                localDownload.localPath
            } else {
                Uri.fromFile(java.io.File(localDownload.localPath)).toString()
            }
            val offlineSource = StreamSource(
                source = "Offline Download",
                format = "LOCAL",
                quality = localDownload.qualityLabel,
                qualityValue = localDownload.qualityLabel.filter { it.isDigit() }.toIntOrNull() ?: 1080,
                url = localUri
            )
            _playerState.update {
                it.copy(
                    isLoadingStreams = false,
                    streams = listOf(offlineSource),
                    selectedStream = offlineSource,
                    resumePositionMs = keepPositionMs ?: it.resumePositionMs,
                    streamError = null
                )
            }
            return
        }

        when (val streamsRes = repository.getStreams(streamSubjectId, season, episode, detailPath)) {
            is ApiResult.Success -> {
                val validStreams = filterManualQualityStreams(streamsRes.data)
                if (validStreams.isEmpty()) {
                    _playerState.update {
                        it.copy(
                            isLoadingStreams = false,
                            streams = emptyList(),
                            selectedStream = null,
                            streamError = ApiResult.Error(
                                kind = ErrorKind.NOT_FOUND,
                                message = "No streaming sources returned by CineStream for this title/episode."
                            )
                        )
                    }
                    return
                }

                val matched = pickPreferredStream(validStreams, preferredQuality)
                _playerState.update {
                    it.copy(
                        isLoadingStreams = false,
                        streams = validStreams,
                        selectedStream = matched,
                        resumePositionMs = keepPositionMs ?: it.resumePositionMs,
                        streamError = null
                    )
                }
            }
            is ApiResult.Error -> {
                _playerState.update {
                    it.copy(
                        isLoadingStreams = false,
                        streams = emptyList(),
                        selectedStream = null,
                        streamError = streamsRes
                    )
                }
                return
            }
            ApiResult.Loading -> Unit
        }

        // Load captions independently
        when (val captionsRes = repository.getCaptions(streamSubjectId, season, episode)) {
            is ApiResult.Success -> {
                val list = captionsRes.data
                val initialCaption = if (preferredSubCode.equals("off", ignoreCase = true)) {
                    null
                } else {
                    list.firstOrNull { it.code.equals(preferredSubCode, ignoreCase = true) }
                        ?: list.firstOrNull { it.code.equals("en", ignoreCase = true) }
                }
                _playerState.update { it.copy(captions = list) }
                selectExternalCaption(initialCaption)
            }
            is ApiResult.Error -> {
                _playerState.update {
                    it.copy(captions = emptyList(), subtitleErrorMessage = captionsRes.message)
                }
            }
            ApiResult.Loading -> Unit
        }
    }

    /**
     * Manual quality selection strictly uses API-returned sources.
     * Filters out 23-second update-app stub streams unless nothing else was returned,
     * and sorts cleanly by resolution + non-DASH priority.
     */
    private fun filterManualQualityStreams(raw: List<StreamSource>): List<StreamSource> {
        val nonBlank = raw.filter { !it.url.isNullOrBlank() }
        val nonStubs = nonBlank.filter { !it.isStubStream }
        val pool = if (nonStubs.isNotEmpty()) nonStubs else nonBlank
        return pool.sortedWith(compareByDescending<StreamSource> { it.qualityValue }.thenBy { it.isDash })
    }

    private fun pickPreferredStream(streams: List<StreamSource>, preferredQuality: String): StreamSource {
        val targetQ = preferredQuality.filter { it.isDigit() }.toIntOrNull()
        if (targetQ != null) {
            streams.firstOrNull { it.qualityValue == targetQ && !it.isDash }?.let { return it }
            streams.firstOrNull { it.qualityValue == targetQ }?.let { return it }
        }
        // Prefer direct H264 MP4/HLS at highest available quality up to 1080p for broadest MediaCodec compatibility
        return streams.firstOrNull { !it.isDash && it.qualityValue in 360..1080 }
            ?: streams.first()
    }

    fun selectManualQuality(stream: StreamSource, currentPositionMs: Long) {
        val rootId = _playerState.value.rootSubjectId
        failedStreamUrlsInSession.clear()
        failedHostsInSession.clear()
        _playerState.update {
            it.copy(
                selectedStream = stream,
                resumePositionMs = currentPositionMs,
                streamError = null
            )
        }
        viewModelScope.launch {
            val prev = repository.getUserPreference(rootId)
            repository.saveUserPreference(
                UserPreferenceEntity(
                    subjectId = rootId,
                    preferredQuality = stream.normalizedQualityLabel,
                    preferredAudioSubjectId = prev?.preferredAudioSubjectId,
                    preferredSubtitleCode = prev?.preferredSubtitleCode
                )
            )
        }
    }

    /**
     * Attempts automatic fallback when the current stream fails with a CDN block/expiry
     * (HTTP 403/426/404), prioritizing CloudFront macdn.hakunaymatata.com -> HLS -> UGC bcdn.hakunaymatata.com
     * -> any other untried distinct CDN host or format.
     */
    fun tryFallbackStreamOnError(failedUrl: String?, currentPositionMs: Long): Boolean {
        val state = _playerState.value
        val failed = state.selectedStream ?: return false
        val urlKey = failedUrl ?: failed.url ?: return false
        failedStreamUrlsInSession.add(urlKey)
        if (failed.cdnHost.isNotBlank()) {
            failedHostsInSession.add(failed.cdnHost)
        }

        val candidates = state.streams.filter { candidate ->
            val u = candidate.url ?: return@filter false
            u !in failedStreamUrlsInSession &&
                !candidate.isStubStream &&
                (candidate.cdnHost.isBlank() || candidate.cdnHost !in failedHostsInSession)
        }
        val next = candidates.firstOrNull { it.cdnHost.contains("macdn.hakunaymatata.com") }
            ?: candidates.firstOrNull { it.isHls }
            ?: candidates.firstOrNull { it.cdnHost == "bcdn.hakunaymatata.com" }
            ?: candidates.firstOrNull { it.cdnHost != failed.cdnHost && it.cdnHost.isNotBlank() }
            ?: state.streams.firstOrNull { candidate ->
                val u = candidate.url ?: return@firstOrNull false
                u !in failedStreamUrlsInSession && !candidate.isStubStream && candidate.format != failed.format
            }
            ?: return false

        _playerState.update {
            it.copy(
                selectedStream = next,
                resumePositionMs = currentPositionMs.coerceAtLeast(it.resumePositionMs),
                streamError = null
            )
        }
        return true
    }

    fun switchDubTrack(dub: DubOption, currentPositionMs: Long) {
        val dubId = dub.subjectId ?: return
        val state = _playerState.value
        if (dubId == state.activeStreamSubjectId) return

        streamJob?.cancel()
        streamJob = viewModelScope.launch {
            _playerState.update {
                it.copy(
                    activeStreamSubjectId = dubId,
                    resumePositionMs = currentPositionMs
                )
            }
            if (_detailState.value.playableSubjectId == state.activeStreamSubjectId ||
                _detailState.value.selectedDubSubjectId == state.activeStreamSubjectId
            ) {
                _detailState.update {
                    it.copy(selectedDubSubjectId = dubId, playableSubjectId = dubId)
                }
            }
            val prev = repository.getUserPreference(state.rootSubjectId)
            repository.saveUserPreference(
                UserPreferenceEntity(
                    subjectId = state.rootSubjectId,
                    preferredQuality = prev?.preferredQuality,
                    preferredAudioSubjectId = dubId,
                    preferredSubtitleCode = prev?.preferredSubtitleCode
                )
            )
            fetchStreamsAndCaptions(
                streamSubjectId = dubId,
                season = state.season,
                episode = state.episode,
                detailPath = state.detailPath,
                preferredQuality = state.selectedStream?.normalizedQualityLabel ?: appSettings.value.defaultQuality,
                preferredSubCode = state.selectedCaption?.code ?: appSettings.value.preferredSubtitleCode,
                keepPositionMs = currentPositionMs
            )
        }
    }

    fun switchEpisode(season: Int, episode: Int) {
        val state = _playerState.value
        if (state.rootSubjectId.isBlank()) return
        openPlayer(subjectId = state.rootSubjectId, season = season, episode = episode)
    }

    fun selectExternalCaption(caption: CaptionTrack?) {
        val state = _playerState.value
        subtitleJob?.cancel()
        if (caption == null || caption.url.isNullOrBlank()) {
            _playerState.update {
                it.copy(
                    selectedCaption = null,
                    preparedSubtitleUri = null,
                    subtitleErrorMessage = null
                )
            }
            saveSubtitlePref("off")
            return
        }
        subtitleJob = viewModelScope.launch {
            _playerState.update { it.copy(selectedCaption = caption, subtitleErrorMessage = null) }
            val result = SubtitleDelayProcessor.prepareSubtitleUri(
                context = getApplication(),
                remoteUrl = caption.url,
                delayMs = _playerState.value.subtitleDelayMs
            )
            result.onSuccess { (uri, isVtt) ->
                _playerState.update {
                    it.copy(
                        preparedSubtitleUri = uri,
                        preparedSubtitleIsVtt = isVtt,
                        subtitleErrorMessage = null
                    )
                }
            }.onFailure { err ->
                // Never pass a failing remote subtitle URI into ExoPlayer's MergingMediaSource
                _playerState.update {
                    it.copy(
                        preparedSubtitleUri = null,
                        preparedSubtitleIsVtt = false,
                        subtitleErrorMessage = "Subtitle track unavailable (${err.localizedMessage}); playing without external subtitles."
                    )
                }
            }
            saveSubtitlePref(caption.code ?: "en")
        }
    }

    fun setSubtitleDelayMs(delayMs: Long) {
        val clamped = delayMs.coerceIn(-5000L, 5000L)
        _playerState.update { it.copy(subtitleDelayMs = clamped) }
        val activeCaption = _playerState.value.selectedCaption
        if (activeCaption != null) {
            selectExternalCaption(activeCaption)
        }
        viewModelScope.launch { settingsStore.setSubtitleDelayMs(clamped) }
    }

    private fun saveSubtitlePref(code: String) {
        val rootId = _playerState.value.rootSubjectId
        if (rootId.isBlank()) return
        viewModelScope.launch {
            val prev = repository.getUserPreference(rootId)
            repository.saveUserPreference(
                UserPreferenceEntity(
                    subjectId = rootId,
                    preferredQuality = prev?.preferredQuality,
                    preferredAudioSubjectId = prev?.preferredAudioSubjectId,
                    preferredSubtitleCode = code
                )
            )
        }
    }

    fun setPlaybackSpeed(speed: Float) {
        _playerState.update { it.copy(playbackSpeed = speed) }
    }

    fun persistPlaybackProgress(
        positionMs: Long,
        durationMs: Long,
        expectedEpisodeKey: String? = null
    ) {
        val state = _playerState.value
        if (state.rootSubjectId.isBlank()) return
        if (state.isLoadingStreams || state.selectedStream == null) return
        val stateKey = "${state.rootSubjectId}_S${state.season}_E${state.episode}"
        if (expectedEpisodeKey != null && expectedEpisodeKey != stateKey) return
        viewModelScope.launch {
            repository.savePlaybackProgress(
                subjectId = state.rootSubjectId,
                title = state.title,
                posterUrl = state.posterUrl,
                isSeries = state.isSeries,
                season = state.season,
                episode = state.episode,
                positionMs = positionMs,
                durationMs = durationMs
            )
        }
    }

    fun runStreamDiagnostics() {
        val state = _playerState.value
        if (state.activeStreamSubjectId.isBlank()) return
        viewModelScope.launch {
            _playerState.update { it.copy(diagnosticsState = ApiResult.Loading) }
            val res = repository.getStreamDiagnostics(
                subjectId = state.activeStreamSubjectId,
                season = state.season,
                episode = state.episode
            )
            _playerState.update { it.copy(diagnosticsState = res) }
        }
    }

    fun loadVlcSources() {
        val state = _playerState.value
        if (state.activeStreamSubjectId.isBlank()) return
        viewModelScope.launch {
            when (val res = repository.getVlcSources(state.activeStreamSubjectId, state.season, state.episode)) {
                is ApiResult.Success -> _playerState.update {
                    it.copy(vlcSources = res.data.sources, vlcError = if (res.data.sources.isEmpty()) "No direct MP4 VLC sources available." else null)
                }
                is ApiResult.Error -> _playerState.update { it.copy(vlcError = res.message) }
                ApiResult.Loading -> Unit
            }
        }
    }

    fun retryPlayerStreams() {
        val state = _playerState.value
        if (state.rootSubjectId.isBlank()) return
        streamJob?.cancel()
        streamJob = viewModelScope.launch {
            fetchStreamsAndCaptions(
                streamSubjectId = state.activeStreamSubjectId.ifBlank { state.rootSubjectId },
                season = state.season,
                episode = state.episode,
                detailPath = state.detailPath,
                preferredQuality = state.selectedStream?.normalizedQualityLabel ?: appSettings.value.defaultQuality,
                preferredSubCode = state.selectedCaption?.code ?: appSettings.value.preferredSubtitleCode,
                keepPositionMs = state.resumePositionMs
            )
        }
    }

    // ---------- Settings & Health ----------
    fun checkApiHealth() {
        viewModelScope.launch {
            _healthState.value = ApiResult.Loading
            _healthState.value = repository.getHealth()
        }
    }

    fun clearAppCaches(): String {
        repository.clearMemoryCaches()
        VideoCacheManager.clearVideoCache(getApplication())
        return "Cleared video and metadata caches"
    }

    // ---------- Offline Downloads ----------
    fun enqueueDownload(
        rootSubjectId: String,
        streamSubjectId: String,
        title: String,
        posterUrl: String,
        isSeries: Boolean,
        season: Int,
        episode: Int
    ) {
        downloadEngine.enqueue(
            rootSubjectId = rootSubjectId,
            streamSubjectId = streamSubjectId,
            title = title,
            posterUrl = posterUrl,
            isSeries = isSeries,
            season = season,
            episode = episode,
            preferredQuality = appSettings.value.defaultQuality
        )
    }

    fun enqueueSeasonDownloads(
        rootSubjectId: String,
        streamSubjectId: String,
        title: String,
        posterUrl: String,
        season: Int,
        episodeCount: Int
    ) {
        for (ep in 1..episodeCount.coerceAtLeast(0)) {
            downloadEngine.enqueue(
                rootSubjectId = rootSubjectId,
                streamSubjectId = streamSubjectId,
                title = title,
                posterUrl = posterUrl,
                isSeries = true,
                season = season,
                episode = ep,
                preferredQuality = appSettings.value.defaultQuality
            )
        }
    }

    fun pauseDownload(downloadId: String) = downloadEngine.pause(downloadId)
    fun resumeOrRetryDownload(downloadId: String) = downloadEngine.resumeOrRetry(downloadId)
    fun pauseShowDownloads(rootSubjectId: String) = downloadEngine.pauseAllForSubject(rootSubjectId)
    fun resumeShowDownloads(rootSubjectId: String) = downloadEngine.resumeAllForSubject(rootSubjectId)
    fun deleteDownload(downloadId: String) = downloadEngine.deleteDownload(downloadId)
    fun deleteShowDownloads(rootSubjectId: String) = downloadEngine.deleteDownloadsForSubject(rootSubjectId)

    fun setCustomDownloadFolder(uriString: String, displayLabel: String) {
        viewModelScope.launch {
            settingsStore.setDownloadFolder(uriString, displayLabel)
        }
    }

    fun resetDownloadFolder() {
        viewModelScope.launch {
            settingsStore.setDownloadFolder("", "Downloads › CineStream")
        }
    }

    // ---------- GitHub Releases App Updates ----------
    private val _updateState = MutableStateFlow(
        AppUpdateUiState(
            configuredRepo = AppUpdateManager.resolveEffectiveRepo("")
        )
    )
    val updateState: StateFlow<AppUpdateUiState> = _updateState.asStateFlow()

    private var hasAutoCheckedUpdate = false
    private var updateCheckJob: Job? = null
    private var updateDownloadJob: Job? = null

    fun saveGitHubUpdateRepo(rawInput: String): String? {
        val trimmed = rawInput.trim()
        if (trimmed.isBlank()) {
            viewModelScope.launch { settingsStore.setGithubUpdateRepo("") }
            val fallback = AppUpdateManager.resolveEffectiveRepo("")
            _updateState.update {
                it.copy(
                    configuredRepo = fallback,
                    statusMessage = if (fallback.isNotBlank()) "Using build repository: $fallback" else "Repository cleared."
                )
            }
            return null
        }
        val normalized = AppUpdateManager.normalizeGitHubRepo(trimmed)
            ?: return "Enter a valid GitHub repo like owner/repo or https://github.com/owner/repo"
        viewModelScope.launch {
            settingsStore.setGithubUpdateRepo(normalized)
        }
        _updateState.update {
            it.copy(
                configuredRepo = normalized,
                statusMessage = "Saved $normalized"
            )
        }
        return null
    }

    fun checkForAppUpdates(manual: Boolean = false) {
        if (!manual && hasAutoCheckedUpdate) return
        updateCheckJob?.cancel()
        updateCheckJob = viewModelScope.launch {
            val prefs = settingsStore.settingsFlow.first()
            val repo = AppUpdateManager.resolveEffectiveRepo(prefs.githubUpdateRepo)
            _updateState.update { it.copy(configuredRepo = repo) }

            if (!manual) {
                hasAutoCheckedUpdate = true
                if (!prefs.autoCheckUpdates || repo.isBlank()) return@launch
            } else if (repo.isBlank()) {
                _updateState.update {
                    it.copy(
                        isChecking = false,
                        statusMessage = "Add your GitHub repository (owner/repo) above to check for releases."
                    )
                }
                return@launch
            }

            _updateState.update {
                it.copy(
                    isChecking = true,
                    statusMessage = if (manual) "Checking GitHub Releases ($repo)…" else it.statusMessage
                )
            }

            val result = AppUpdateManager.fetchLatestRelease(repo)
            result.onSuccess { release ->
                val currentVersion = BuildConfig.VERSION_NAME
                val newer = AppUpdateManager.isNewerVersion(release.versionName, currentVersion)
                val isSkipped = !manual &&
                    prefs.skippedUpdateVersion.isNotBlank() &&
                    AppUpdateManager.normalizeVersion(prefs.skippedUpdateVersion) ==
                    AppUpdateManager.normalizeVersion(release.versionName)

                if (newer && !isSkipped) {
                    _updateState.update {
                        it.copy(
                            isChecking = false,
                            availableRelease = release,
                            showDialog = true,
                            downloadState = AppUpdateDownloadState.Idle,
                            statusMessage = "Update available: v${release.versionName}"
                        )
                    }
                } else {
                    _updateState.update {
                        it.copy(
                            isChecking = false,
                            availableRelease = if (newer) release else null,
                            showDialog = false,
                            statusMessage = if (manual) {
                                "You're up to date (v$currentVersion • Latest: v${release.versionName})"
                            } else it.statusMessage
                        )
                    }
                }
            }.onFailure { err ->
                _updateState.update {
                    it.copy(
                        isChecking = false,
                        statusMessage = if (manual) {
                            err.message ?: "Unable to check GitHub Releases."
                        } else it.statusMessage
                    )
                }
            }
        }
    }

    fun startAppUpdateDownload() {
        val release = _updateState.value.availableRelease ?: return
        if (_updateState.value.downloadState is AppUpdateDownloadState.Downloading) return
        updateDownloadJob?.cancel()
        updateDownloadJob = viewModelScope.launch {
            _updateState.update {
                it.copy(
                    downloadState = AppUpdateDownloadState.Downloading(
                        progressPercent = 0,
                        downloadedBytes = 0L,
                        totalBytes = release.apkSizeBytes
                    )
                )
            }
            val result = AppUpdateManager.downloadReleaseApk(
                context = getApplication(),
                release = release,
                onProgress = { pct, downloaded, total ->
                    _updateState.update {
                        it.copy(
                            downloadState = AppUpdateDownloadState.Downloading(
                                progressPercent = pct,
                                downloadedBytes = downloaded,
                                totalBytes = total
                            )
                        )
                    }
                }
            )
            result.onSuccess { completed ->
                _updateState.update { it.copy(downloadState = completed) }
            }.onFailure { err ->
                _updateState.update {
                    it.copy(
                        downloadState = AppUpdateDownloadState.Error(
                            err.message ?: "Download failed. Please try again."
                        )
                    )
                }
            }
        }
    }

    fun skipCurrentUpdate() {
        val ver = _updateState.value.availableRelease?.versionName.orEmpty()
        updateDownloadJob?.cancel()
        if (ver.isNotBlank()) {
            viewModelScope.launch {
                settingsStore.setSkippedUpdateVersion(ver)
            }
        }
        _updateState.update {
            it.copy(
                showDialog = false,
                downloadState = AppUpdateDownloadState.Idle
            )
        }
    }

    fun dismissUpdateDialog() {
        if (_updateState.value.downloadState is AppUpdateDownloadState.Downloading) return
        _updateState.update {
            it.copy(
                showDialog = false,
                downloadState = AppUpdateDownloadState.Idle
            )
        }
    }
}
