package com.example.data.repository

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.example.data.local.CineStreamDao
import com.example.data.local.SearchHistoryEntity
import com.example.data.local.UserPreferenceEntity
import com.example.data.local.WatchHistoryEntity
import com.example.data.local.WatchlistEntity
import com.example.data.model.AiringScheduleItem
import com.example.data.model.CaptionTrack
import com.example.data.model.CatalogSourceMode
import com.example.data.model.DetailResponse
import com.example.data.model.DiagnosticsResponse
import com.example.data.model.EpisodeMetadata
import com.example.data.model.EpisodesResponse
import com.example.data.model.GenreCardItem
import com.example.data.model.HealthResponse
import com.example.data.model.HomeFeed
import com.example.data.model.LanguageCatalogCategory
import com.example.data.model.LanguageCatalogSort
import com.example.data.model.MediaSummary
import com.example.data.model.ProviderMediaFilter
import com.example.data.model.ProviderSortOption
import com.example.data.model.RichMediaExtras
import com.example.data.model.SeasonInfo
import com.example.data.model.StreamSource
import com.example.data.model.StreamingServiceItem
import com.example.data.model.SuggestItem
import com.example.data.model.VlcSourcesResponse
import com.example.data.network.MovieBoxApiService
import com.example.data.network.MovieBoxNativeResolver
import com.example.data.network.ZangetsuAniListService
import com.example.data.network.ZangetsuTmdbService
import com.google.gson.JsonParseException
import com.google.gson.JsonSyntaxException
import com.google.gson.stream.MalformedJsonException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import retrofit2.HttpException
import java.io.EOFException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap

enum class ErrorKind {
    NO_INTERNET,
    TIMEOUT,
    UNAUTHORIZED,
    FORBIDDEN,
    NOT_FOUND,
    RATE_LIMITED,
    SERVER_ERROR,
    INVALID_JSON,
    UNKNOWN
}

sealed interface ApiResult<out T> {
    data object Loading : ApiResult<Nothing>
    data class Success<T>(val data: T) : ApiResult<T>
    data class Error(
        val kind: ErrorKind,
        val message: String,
        val httpCode: Int? = null
    ) : ApiResult<Nothing>
}

class MovieBoxRepository(
    private val api: MovieBoxApiService,
    private val dao: CineStreamDao,
    private val appContext: Context
) {
    private data class CacheEntry<T>(val data: T, val cachedAtMs: Long)

    private var homeCache: CacheEntry<HomeFeed>? = null
    private val homeCacheByMode = ConcurrentHashMap<CatalogSourceMode, CacheEntry<HomeFeed>>()
    private val detailCache = ConcurrentHashMap<String, CacheEntry<DetailResponse>>()
    private val episodesCache = ConcurrentHashMap<String, CacheEntry<EpisodesResponse>>()
    private val richExtrasCache = ConcurrentHashMap<String, CacheEntry<RichMediaExtras>>()
    private val seasonEpMetaCache = ConcurrentHashMap<String, CacheEntry<Map<Int, EpisodeMetadata>>>()
    private val tmdbSeasonsSummaryCache = ConcurrentHashMap<Int, CacheEntry<List<SeasonInfo>>>()
    private val tmdbRawSeasonCache = ConcurrentHashMap<String, CacheEntry<Map<Int, EpisodeMetadata>>>()
    private val genreCardsCache = ConcurrentHashMap<CatalogSourceMode, CacheEntry<List<GenreCardItem>>>()
    private val summaryCache = ConcurrentHashMap<String, MediaSummary>()

    private val nativeResolver by lazy { MovieBoxNativeResolver(appContext) }

    private val homeTtlMs = 5 * 60 * 1000L
    private val metadataTtlMs = 10 * 60 * 1000L

    fun cacheSummary(summary: MediaSummary) {
        if (summary.subjectId.isNotBlank()) {
            summaryCache[summary.subjectId] = summary
        }
    }

    fun cacheSummaries(list: List<MediaSummary>) {
        list.forEach { cacheSummary(it) }
    }

    fun getCachedSummary(subjectId: String): MediaSummary? = summaryCache[subjectId]

    private fun hasNetworkConnection(): Boolean {
        return try {
            val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return true
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (_: Throwable) {
            true
        }
    }

    private fun mapException(t: Throwable): ApiResult.Error {
        if (!hasNetworkConnection()) {
            return ApiResult.Error(
                kind = ErrorKind.NO_INTERNET,
                message = "No internet connection. Check Wi-Fi or mobile data and retry."
            )
        }
        return when (t) {
            is SocketTimeoutException -> ApiResult.Error(
                kind = ErrorKind.TIMEOUT,
                message = "Request timed out. The server may be waking up — please retry."
            )
            is UnknownHostException, is ConnectException -> ApiResult.Error(
                kind = ErrorKind.NO_INTERNET,
                message = "Unable to reach CineStream server. Check your internet connection."
            )
            is HttpException -> {
                val code = t.code()
                when (code) {
                    401 -> ApiResult.Error(ErrorKind.UNAUTHORIZED, "Authentication required (HTTP 401).", code)
                    403 -> ApiResult.Error(ErrorKind.FORBIDDEN, "Access denied by server or region (HTTP 403).", code)
                    404 -> ApiResult.Error(ErrorKind.NOT_FOUND, "Requested title or stream was not found (HTTP 404).", code)
                    429 -> ApiResult.Error(ErrorKind.RATE_LIMITED, "Too many requests. Please wait a moment and retry (HTTP 429).", code)
                    in 500..599 -> ApiResult.Error(ErrorKind.SERVER_ERROR, "Server error (HTTP $code). Please try again shortly.", code)
                    else -> ApiResult.Error(ErrorKind.UNKNOWN, "HTTP error $code occurred.", code)
                }
            }
            is JsonSyntaxException, is MalformedJsonException, is JsonParseException, is EOFException -> ApiResult.Error(
                kind = ErrorKind.INVALID_JSON,
                message = "Received malformed JSON from server. Please retry."
            )
            else -> ApiResult.Error(
                kind = ErrorKind.UNKNOWN,
                message = t.localizedMessage ?: "Unexpected network error occurred."
            )
        }
    }

    suspend fun getHomeFeed(forceRefresh: Boolean = false): ApiResult<HomeFeed> {
        val now = System.currentTimeMillis()
        val cached = homeCache
        if (!forceRefresh && cached != null && (now - cached.cachedAtMs) < homeTtlMs) {
            return ApiResult.Success(cached.data)
        }
        return try {
            val feed = nativeResolver.getHomeFeedNative()
                ?: return ApiResult.Error(
                    ErrorKind.SERVER_ERROR,
                    "Unable to load CineStream home feed right now. Please retry."
                )
            homeCache = CacheEntry(feed, now)
            ApiResult.Success(feed)
        } catch (t: Throwable) {
            mapException(t)
        }
    }

    /**
     * Zangetsu-style Home loader supporting:
     * - ANIME: AniList GraphQL catalogue (Hero, Recently released, Trending, Popular, Top Rated)
     * - MOVIE_TV: Zangetsu TMDB discovery catalogue (Hero, Recently released, Now Playing, Popular)
     * - MOVIEBOX: Direct MovieBox /home backend
     */
    suspend fun getHomeFeedByMode(
        mode: CatalogSourceMode,
        forceRefresh: Boolean = false
    ): ApiResult<HomeFeed> {
        val now = System.currentTimeMillis()
        if (!forceRefresh && mode != CatalogSourceMode.MOVIEBOX) {
            val cached = homeCacheByMode[mode]
            if (cached != null && (now - cached.cachedAtMs) < homeTtlMs && cached.data.sections.isNotEmpty()) {
                return ApiResult.Success(cached.data)
            }
        }
        val result = when (mode) {
            CatalogSourceMode.ANIME -> {
                val aniFeed = runCatching { ZangetsuAniListService.fetchAnimeHome() }.getOrNull()
                if (aniFeed != null && aniFeed.sections.isNotEmpty()) {
                    ApiResult.Success(aniFeed)
                } else {
                    ApiResult.Error(
                        ErrorKind.NO_INTERNET,
                        "Unable to reach AniList catalogue. Check connection and retry."
                    )
                }
            }
            CatalogSourceMode.MOVIE_TV -> {
                val tmdbFeed = runCatching { ZangetsuTmdbService.fetchZangetsuHome() }.getOrNull()
                if (tmdbFeed != null && tmdbFeed.sections.isNotEmpty()) {
                    ApiResult.Success(tmdbFeed)
                } else {
                    getHomeFeed(forceRefresh)
                }
            }
            CatalogSourceMode.MOVIEBOX -> getHomeFeed(forceRefresh)
        }
        if (result is ApiResult.Success) {
            if (mode != CatalogSourceMode.MOVIEBOX) {
                homeCacheByMode[mode] = CacheEntry(result.data, now)
            }
            cacheSummaries(result.data.heroItems)
            result.data.sections.forEach { cacheSummaries(it.items) }
        }
        return result
    }

    suspend fun getAiringSchedule(): ApiResult<List<AiringScheduleItem>> {
        return try {
            val list = ZangetsuAniListService.fetchAiringSchedule()
            cacheSummaries(list.map { it.media })
            ApiResult.Success(list)
        } catch (t: Throwable) {
            mapException(t)
        }
    }

    fun getGenreNamesForMode(mode: CatalogSourceMode): List<String> {
        return when (mode) {
            CatalogSourceMode.ANIME -> ZangetsuAniListService.ANIME_GENRES
            CatalogSourceMode.MOVIE_TV, CatalogSourceMode.MOVIEBOX -> ZangetsuTmdbService.TMDB_GENRES
        }
    }

    suspend fun getGenreCards(
        mode: CatalogSourceMode,
        forceRefresh: Boolean = false
    ): List<GenreCardItem> {
        val now = System.currentTimeMillis()
        val cached = genreCardsCache[mode]
        if (!forceRefresh && cached != null && (now - cached.cachedAtMs) < metadataTtlMs &&
            cached.data.any { it.backdropUrl.isNotBlank() }
        ) {
            return cached.data
        }
        val names = getGenreNamesForMode(mode)
        val backdrops = runCatching {
            when (mode) {
                CatalogSourceMode.ANIME -> ZangetsuAniListService.fetchGenreBackdrops(names)
                CatalogSourceMode.MOVIE_TV, CatalogSourceMode.MOVIEBOX -> ZangetsuTmdbService.fetchGenreBackdrops(names)
            }
        }.getOrDefault(emptyMap())
        val cards = names.map { name ->
            GenreCardItem(name = name, backdropUrl = backdrops[name].orEmpty())
        }
        if (backdrops.isNotEmpty()) {
            genreCardsCache[mode] = CacheEntry(cards, now)
        }
        return cards
    }

    suspend fun discoverByGenre(
        genre: String,
        mode: CatalogSourceMode,
        page: Int = 1
    ): ApiResult<List<MediaSummary>> {
        return try {
            val list = when (mode) {
                CatalogSourceMode.ANIME -> ZangetsuAniListService.fetchAnimeByGenre(genre, page)
                CatalogSourceMode.MOVIE_TV -> ZangetsuTmdbService.discoverByGenre(genre, page)
                CatalogSourceMode.MOVIEBOX -> {
                    val tmdb = ZangetsuTmdbService.discoverByGenre(genre, page)
                    tmdb.ifEmpty { ZangetsuAniListService.fetchAnimeByGenre(genre, page) }
                }
            }
            cacheSummaries(list)
            ApiResult.Success(list)
        } catch (t: Throwable) {
            mapException(t)
        }
    }

    suspend fun discoverByLanguage(
        language: String,
        category: LanguageCatalogCategory,
        genre: String = "All",
        country: String = "All",
        year: String = "All",
        sort: LanguageCatalogSort = LanguageCatalogSort.HOTTEST,
        page: Int = 1,
        perPage: Int = 24
    ): ApiResult<List<MediaSummary>> {
        return try {
            val list = nativeResolver.filterByLanguageNative(
                language = language,
                category = category,
                genre = genre,
                country = country,
                year = year,
                sort = sort,
                page = page,
                perPage = perPage
            )
            cacheSummaries(list)
            ApiResult.Success(list)
        } catch (t: Throwable) {
            mapException(t)
        }
    }

    suspend fun getStreamingServices(region: String = "IN"): List<StreamingServiceItem> {
        return runCatching { ZangetsuTmdbService.getStreamingServices(region) }.getOrDefault(emptyList())
    }

    suspend fun discoverByStreamingProvider(
        providerId: Int,
        region: String = "IN",
        page: Int = 1,
        mediaFilter: ProviderMediaFilter = ProviderMediaFilter.ALL,
        sortOption: ProviderSortOption = ProviderSortOption.POPULARITY
    ): ApiResult<List<MediaSummary>> {
        return try {
            val list = ZangetsuTmdbService.discoverByProvider(
                providerId = providerId,
                region = region,
                page = page,
                mediaFilter = mediaFilter,
                sortOption = sortOption
            )
            cacheSummaries(list)
            ApiResult.Success(list)
        } catch (t: Throwable) {
            mapException(t)
        }
    }

    /**
     * Port of Zangetsu's SourceMatcher: pairs an AniList (`anilist:123`) or TMDB (`tmdb:movie:123` / `tmdb:tv:456`)
     * metadata entry to a real MovieBox subject_id via /search?q=... so video links always play
     * real MovieBox streams without fabricating IDs.
     */
    suspend fun resolvePlayableSubjectId(item: MediaSummary): String? {
        if (!item.subjectId.startsWith("tmdb:") && !item.subjectId.startsWith("anilist:")) {
            return item.subjectId
        }
        val queries = buildList {
            add(item.title)
            item.alternateTitle?.takeIf { it.isNotBlank() }?.let { add(it) }
            val strippedSeason = item.title
                .replace(Regex("""(?i)\s*(?:season|part|cour|stage)\s*\d+.*$"""), "")
                .replace(Regex("""(?i)\s*\d+(?:st|nd|rd|th)\s+season.*$"""), "")
                .trim()
            if (strippedSeason.length >= 3 && strippedSeason != item.title) add(strippedSeason)
            val strippedColon = item.title.substringBefore(":").trim()
            if (strippedColon.length >= 3 && strippedColon != item.title) add(strippedColon)
            item.alternateTitle
                ?.replace(Regex("""(?i)\s*(?:season|part|cour|stage)\s*\d+.*$"""), "")
                ?.trim()
                ?.takeIf { it.length >= 3 }
                ?.let { add(it) }
        }.distinct()

        val allCandidates = mutableListOf<MediaSummary>()
        for (q in queries) {
            val res = search(query = q, page = 1, perPage = 16)
            val list = (res as? ApiResult.Success)?.data.orEmpty()
            allCandidates.addAll(list)
            if (list.isNotEmpty() && scoreCandidateMatch(item, list.first()) >= 120) break
        }
        val distinct = allCandidates.distinctBy { it.subjectId }
        if (distinct.isEmpty()) return null

        val best = distinct.maxByOrNull { scoreCandidateMatch(item, it) }
        return if (best != null && scoreCandidateMatch(item, best) >= 45) best.subjectId else null
    }

    private fun scoreCandidateMatch(target: MediaSummary, candidate: MediaSummary): Int {
        var score = 0
        val targetNorm = target.title.lowercase().replace(Regex("[^a-z0-9]"), "")
        val strippedNorm = target.title
            .replace(Regex("""(?i)\s*(?:season|part|cour|stage)\s*\d+.*$"""), "")
            .replace(Regex("""(?i)\s*\d+(?:st|nd|rd|th)\s+season.*$"""), "")
            .lowercase()
            .replace(Regex("[^a-z0-9]"), "")
        val altNorm = target.alternateTitle.orEmpty().lowercase().replace(Regex("[^a-z0-9]"), "")
        val candNorm = candidate.title.lowercase().replace(Regex("[^a-z0-9]"), "")

        if (candNorm.isNotBlank() && candNorm == targetNorm) score += 100
        else if (altNorm.isNotBlank() && candNorm == altNorm) score += 95
        else if (strippedNorm.isNotBlank() && candNorm == strippedNorm) score += 85
        else if (targetNorm.isNotBlank() && (candNorm.contains(targetNorm) || targetNorm.contains(candNorm))) score += 55
        else if (altNorm.isNotBlank() && (candNorm.contains(altNorm) || altNorm.contains(candNorm))) score += 50
        else if (strippedNorm.isNotBlank() && (candNorm.contains(strippedNorm) || strippedNorm.contains(candNorm))) score += 45

        if (candidate.isSeries == target.isSeries) score += 25
        val targetYr = target.year.toIntOrNull()
        val candYr = candidate.year.toIntOrNull()
        if (targetYr != null && candYr != null) {
            score += when {
                targetYr == candYr -> 30
                kotlin.math.abs(targetYr - candYr) <= 1 -> 15
                else -> -15
            }
        }
        return score
    }

    suspend fun getMoviesPage(page: Int, perPage: Int = 24, sort: String = "RECOMMEND"): ApiResult<List<MediaSummary>> {
        return try {
            val list = nativeResolver.getCatalogPageNative(isSeries = false, page = page, perPage = perPage)
            cacheSummaries(list)
            ApiResult.Success(list)
        } catch (t: Throwable) {
            mapException(t)
        }
    }

    suspend fun getSeriesPage(page: Int, perPage: Int = 24, sort: String = "RECOMMEND"): ApiResult<List<MediaSummary>> {
        return try {
            val list = nativeResolver.getCatalogPageNative(isSeries = true, page = page, perPage = perPage)
            cacheSummaries(list)
            ApiResult.Success(list)
        } catch (t: Throwable) {
            mapException(t)
        }
    }

    suspend fun search(query: String, page: Int = 1, perPage: Int = 20): ApiResult<List<MediaSummary>> {
        return try {
            val nativeResults = nativeResolver.searchNative(query, page, perPage)
            cacheSummaries(nativeResults)
            ApiResult.Success(nativeResults)
        } catch (t: Throwable) {
            mapException(t)
        }
    }

    suspend fun searchSuggest(query: String): ApiResult<List<SuggestItem>> {
        return try {
            val suggestions = nativeResolver.searchNative(query, page = 1, perPage = 6)
                .map { SuggestItem(title = it.title, slug = null, subjectId = it.subjectId) }
            ApiResult.Success(suggestions)
        } catch (t: Throwable) {
            mapException(t)
        }
    }

    suspend fun getDetail(subjectId: String, forceRefresh: Boolean = false): ApiResult<DetailResponse> {
        val now = System.currentTimeMillis()
        val cached = detailCache[subjectId]
        if (!forceRefresh && cached != null && (now - cached.cachedAtMs) < metadataTtlMs) {
            return ApiResult.Success(cached.data)
        }
        val summary = summaryCache[subjectId]

        if (subjectId.startsWith("anilist:")) {
            val aniId = subjectId.removePrefix("anilist:").toIntOrNull()
            val detail = aniId?.let { runCatching { ZangetsuAniListService.fetchAnimeDetail(it) }.getOrNull() }
                ?: summary?.toFallbackDetail()
            return if (detail != null) {
                val merged = if (summary?.isSeries == true && !detail.isSeries) {
                    detail.copy(
                        subjectType = 2,
                        type = "Series",
                        seasons = detail.seasons ?: listOf(SeasonInfo(season = 1, episodeCount = (summary.episodeCount ?: 12).coerceAtLeast(1)))
                    )
                } else detail
                detailCache[subjectId] = CacheEntry(merged, now)
                if (!merged.seasons.isNullOrEmpty()) {
                    episodesCache[subjectId] = CacheEntry(EpisodesResponse(subjectId, merged.seasons), now)
                }
                ApiResult.Success(merged)
            } else {
                ApiResult.Error(ErrorKind.NOT_FOUND, "Anime metadata unavailable.")
            }
        }

        if (subjectId.startsWith("tmdb:")) {
            val parts = subjectId.split(":")
            val isTv = parts.getOrNull(1) == "tv" || summary?.isSeries == true
            val tmdbId = parts.getOrNull(2)?.toIntOrNull()
            val detail = tmdbId?.let { runCatching { ZangetsuTmdbService.fetchTmdbDetail(isTv, it) }.getOrNull() }
                ?: summary?.toFallbackDetail()
            return if (detail != null) {
                val merged = if (isTv && !detail.isSeries) {
                    detail.copy(
                        subjectType = 2,
                        type = "Series",
                        seasons = detail.seasons ?: listOf(SeasonInfo(season = 1, episodeCount = (summary?.episodeCount ?: 12).coerceAtLeast(1)))
                    )
                } else detail
                detailCache[subjectId] = CacheEntry(merged, now)
                if (!merged.seasons.isNullOrEmpty()) {
                    episodesCache[subjectId] = CacheEntry(EpisodesResponse(subjectId, merged.seasons), now)
                }
                ApiResult.Success(merged)
            } else {
                ApiResult.Error(ErrorKind.NOT_FOUND, "Movie/Series metadata unavailable.")
            }
        }

        return try {
            val rawDetail = nativeResolver.getDetailNative(subjectId)
                ?: runCatching { api.getDetail(subjectId) }.getOrNull()
                ?: summary?.toFallbackDetail()
                ?: return ApiResult.Error(ErrorKind.NOT_FOUND, "Title details not found.")
            val existingEnrichedSeasons = episodesCache[subjectId]?.data?.seasons?.takeIf { it.size > 1 }
                ?: detailCache[subjectId]?.data?.seasons?.takeIf { it.size > 1 }
                ?: detailCache.values.firstOrNull { entry ->
                    entry.data.dubs?.any { it.subjectId == subjectId } == true &&
                        (entry.data.seasons?.size ?: 0) > 1
                }?.data?.seasons
            val nativeDetail = when {
                summary?.isSeries == true && !rawDetail.isSeries -> rawDetail.copy(
                    subjectType = 2,
                    type = "Series",
                    seasons = existingEnrichedSeasons ?: rawDetail.seasons
                )
                existingEnrichedSeasons != null && existingEnrichedSeasons.size > (rawDetail.seasons?.size ?: 0) ->
                    rawDetail.copy(seasons = existingEnrichedSeasons)
                else -> rawDetail
            }
            detailCache[subjectId] = CacheEntry(nativeDetail, now)
            if ((nativeDetail.seasons?.size ?: 0) > 1) {
                cacheSeasonsForSubject(subjectId, nativeDetail.seasons!!)
            }
            ApiResult.Success(nativeDetail)
        } catch (t: Throwable) {
            mapException(t)
        }
    }

    suspend fun getEpisodes(subjectId: String, forceRefresh: Boolean = false): ApiResult<EpisodesResponse> {
        val now = System.currentTimeMillis()
        val cached = episodesCache[subjectId]
        if (!forceRefresh && cached != null && cached.data.seasons.size > 1 && (now - cached.cachedAtMs) < metadataTtlMs) {
            return ApiResult.Success(cached.data)
        }

        val cachedDetailSeasons = detailCache[subjectId]?.data?.seasons?.takeIf { it.isNotEmpty() }
        val summary = summaryCache[subjectId]

        if (subjectId.startsWith("anilist:")) {
            val aniId = subjectId.removePrefix("anilist:").toIntOrNull()
            val rawAniEp = aniId?.let { runCatching { ZangetsuAniListService.fetchAnimeEpisodes(it) }.getOrNull() }
                ?.takeIf { it.seasons.isNotEmpty() }
                ?: cachedDetailSeasons?.let { EpisodesResponse(subjectId = subjectId, seasons = it) }
                ?: EpisodesResponse(
                    subjectId = subjectId,
                    seasons = listOf(SeasonInfo(season = 1, episodeCount = (summary?.episodeCount ?: 12).coerceAtLeast(1)))
                )
            val aniEp = enrichFlattenedSeasonsIfNeeded(subjectId, rawAniEp)
            cacheSeasonsForSubject(subjectId, aniEp.seasons)
            return ApiResult.Success(aniEp)
        }

        if (subjectId.startsWith("tmdb:tv:") || (subjectId.startsWith("tmdb:") && summary?.isSeries == true)) {
            val tmdbId = subjectId.substringAfterLast(":").toIntOrNull()
            val rawTmdbEp = tmdbId?.let { runCatching { ZangetsuTmdbService.fetchTmdbEpisodes(it) }.getOrNull() }
                ?.takeIf { it.seasons.isNotEmpty() }
                ?: cachedDetailSeasons?.let { EpisodesResponse(subjectId = subjectId, seasons = it) }
                ?: EpisodesResponse(
                    subjectId = subjectId,
                    seasons = listOf(SeasonInfo(season = 1, episodeCount = (summary?.episodeCount ?: 12).coerceAtLeast(1)))
                )
            val tmdbEp = enrichFlattenedSeasonsIfNeeded(subjectId, rawTmdbEp)
            cacheSeasonsForSubject(subjectId, tmdbEp.seasons)
            return ApiResult.Success(tmdbEp)
        }

        return try {
            val rawNativeEp = nativeResolver.getEpisodesNative(subjectId)
                ?.takeIf { it.seasons.isNotEmpty() }
                ?: cachedDetailSeasons?.let { EpisodesResponse(subjectId = subjectId, seasons = it) }
                ?: runCatching { api.getEpisodes(subjectId) }.getOrNull()?.takeIf { it.seasons.isNotEmpty() }
                ?: if (detailCache[subjectId]?.data?.isSeries == true || summary?.isSeries == true) {
                    EpisodesResponse(
                        subjectId = subjectId,
                        seasons = listOf(SeasonInfo(season = 1, episodeCount = (summary?.episodeCount ?: 12).coerceAtLeast(1)))
                    )
                } else {
                    EpisodesResponse(subjectId = subjectId, seasons = emptyList())
                }
            val nativeEp = enrichFlattenedSeasonsIfNeeded(subjectId, rawNativeEp)
            if (nativeEp.seasons.isNotEmpty()) {
                cacheSeasonsForSubject(subjectId, nativeEp.seasons)
            }
            ApiResult.Success(nativeEp)
        } catch (t: Throwable) {
            val fallbackSeasons = cachedDetailSeasons
                ?: if (detailCache[subjectId]?.data?.isSeries == true || summary?.isSeries == true) {
                    listOf(SeasonInfo(season = 1, episodeCount = (summary?.episodeCount ?: 12).coerceAtLeast(1)))
                } else null
            if (!fallbackSeasons.isNullOrEmpty()) {
                val enrichedFallback = enrichFlattenedSeasonsIfNeeded(
                    subjectId,
                    EpisodesResponse(subjectId = subjectId, seasons = fallbackSeasons)
                )
                cacheSeasonsForSubject(subjectId, enrichedFallback.seasons)
                ApiResult.Success(enrichedFallback)
            } else {
                mapException(t)
            }
        }
    }

    fun cacheSeasonsForSubject(subjectId: String, seasons: List<SeasonInfo>) {
        if (seasons.isEmpty()) return
        val now = System.currentTimeMillis()
        episodesCache[subjectId] = CacheEntry(EpisodesResponse(subjectId = subjectId, seasons = seasons), now)
        detailCache[subjectId]?.let { existing ->
            detailCache[subjectId] = existing.copy(
                data = existing.data.copy(seasons = seasons),
                cachedAtMs = now
            )
            existing.data.dubs.orEmpty().forEach { dub ->
                val dubId = dub.subjectId
                if (!dubId.isNullOrBlank()) {
                    episodesCache[dubId] = CacheEntry(
                        EpisodesResponse(subjectId = dubId, seasons = seasons),
                        now
                    )
                }
            }
        }
    }

    /**
     * Reconciles a multi-season list against a larger total available episode count (e.g. when TMDB/AniList
     * lists Season 1 (24 ep) + Season 2 (24 ep) = 48 episodes, while MovieBox has 78 episodes available,
     * adding Season 3 with 30 episodes).
     */
    fun reconcileSeasonsWithTotalEpisodes(
        seasons: List<SeasonInfo>,
        totalAvailableEpisodes: Int,
        isLikelyAnime: Boolean = true
    ): List<SeasonInfo> {
        if (seasons.isEmpty()) {
            return if (totalAvailableEpisodes > 26 && (isLikelyAnime || totalAvailableEpisodes >= 48)) {
                partitionFlattenedEpisodes(totalAvailableEpisodes)
            } else if (totalAvailableEpisodes > 0) {
                listOf(SeasonInfo(season = 1, episodeCount = totalAvailableEpisodes, seasonName = "Season 1"))
            } else emptyList()
        }
        if (seasons.size == 1) {
            val count = maxOf(seasons.first().episodeCount, totalAvailableEpisodes)
            if (count > 26 && (isLikelyAnime || count >= 48)) {
                return partitionFlattenedEpisodes(count)
            }
            return listOf(seasons.first().copy(episodeCount = count.coerceAtLeast(1)))
        }
        val reconciled = seasons.toMutableList()
        val metaTotal = reconciled.sumOf { it.episodeCount }
        if (totalAvailableEpisodes > metaTotal) {
            var leftover = totalAvailableEpisodes - metaTotal
            val lastIdx = reconciled.lastIndex
            val lastSeason = reconciled[lastIdx]
            if (lastSeason.episodeCount <= 13) {
                val addToLast = minOf(leftover, 30 - lastSeason.episodeCount).coerceAtLeast(0)
                if (addToLast > 0) {
                    reconciled[lastIdx] = lastSeason.copy(episodeCount = lastSeason.episodeCount + addToLast)
                    leftover -= addToLast
                }
            }
            while (leftover > 0) {
                val nextSeasonNum = (reconciled.maxOfOrNull { it.season } ?: reconciled.size) + 1
                val chunk = if (leftover <= 32) leftover else 24
                reconciled.add(
                    SeasonInfo(
                        season = nextSeasonNum,
                        episodeCount = chunk,
                        seasonName = "Season $nextSeasonNum"
                    )
                )
                leftover -= chunk
            }
        }
        return reconciled
    }

    /**
     * When MovieBox or a single metadata provider flattens a multi-season anime/series into a single
     * Season 1 (e.g. "The Apothecary Diaries" returned as Season 1 with 78 episodes), look up the true
     * multi-season breakdown via AniList franchise relations and TMDB TV seasons, and reconcile any
     * remaining episodes into subsequent seasons.
     */
    internal suspend fun enrichFlattenedSeasonsIfNeeded(
        subjectId: String,
        rawEp: EpisodesResponse,
        titleHint: String? = null,
        genreHint: String? = null,
        yearHint: String? = null
    ): EpisodesResponse {
        val detail = detailCache[subjectId]?.data
        val summary = summaryCache[subjectId]
        val isSeries = detail?.isSeries == true || summary?.isSeries == true || rawEp.seasons.isNotEmpty()
        if (!isSeries) return rawEp

        val title = titleHint?.takeIf { it.isNotBlank() }
            ?: detail?.title?.takeIf { it.isNotBlank() }
            ?: summary?.title?.takeIf { it.isNotBlank() }
        val genre = genreHint?.takeIf { it.isNotBlank() }
            ?: detail?.genre
            ?: summary?.genre.orEmpty()
        val releaseYear = (yearHint ?: detail?.releaseDate ?: summary?.year)?.take(4)
        val isLikelyAnime = subjectId.startsWith("anilist:") ||
            genre.contains("Animation", ignoreCase = true) ||
            genre.contains("Anime", ignoreCase = true)

        val rawTotal = rawEp.seasons.sumOf { it.episodeCount }
        if (rawEp.seasons.size > 1) {
            return rawEp.copy(
                seasons = reconcileSeasonsWithTotalEpisodes(rawEp.seasons, rawTotal, isLikelyAnime)
            )
        }

        val aniSeasons = if (!title.isNullOrBlank()) {
            runCatching { ZangetsuAniListService.searchAnimeSeasonsByTitle(title) }.getOrNull().orEmpty()
        } else emptyList()

        val tmdbSeasons = if (!title.isNullOrBlank()) {
            runCatching { ZangetsuTmdbService.searchTvSeasonsByTitle(title, releaseYear) }.getOrNull().orEmpty()
        } else emptyList()

        val metaSeasons = when {
            aniSeasons.size > tmdbSeasons.size && aniSeasons.size > 1 -> aniSeasons
            tmdbSeasons.size > aniSeasons.size && tmdbSeasons.size > 1 -> tmdbSeasons
            isLikelyAnime && aniSeasons.size > 1 -> aniSeasons
            tmdbSeasons.size > 1 -> tmdbSeasons
            aniSeasons.size > 1 -> aniSeasons
            else -> emptyList()
        }

        if (metaSeasons.size > 1) {
            val reconciled = reconcileSeasonsWithTotalEpisodes(metaSeasons, rawTotal, isLikelyAnime)
            return rawEp.copy(seasons = reconciled)
        }

        // Fallback when external lookup returns <= 1 season (or is offline) but a single anime/series
        // season has a large flattened episode count (e.g. 78 episodes for 3 seasons of 24+24+30)
        if (rawTotal > 26 && (isLikelyAnime || rawTotal >= 48)) {
            val splitSeasons = partitionFlattenedEpisodes(rawTotal)
            if (splitSeasons.size > 1) {
                return rawEp.copy(seasons = splitSeasons)
            }
        }

        return rawEp
    }

    internal fun partitionFlattenedEpisodes(totalEpisodes: Int): List<SeasonInfo> {
        if (totalEpisodes <= 26) {
            return listOf(SeasonInfo(season = 1, episodeCount = totalEpisodes.coerceAtLeast(1), seasonName = "Season 1"))
        }
        val result = mutableListOf<SeasonInfo>()
        var remaining = totalEpisodes
        var seasonNum = 1
        while (remaining > 0) {
            val epCount = when {
                remaining <= 30 -> remaining
                remaining in 31..38 -> remaining / 2
                else -> 24
            }
            result.add(
                SeasonInfo(
                    season = seasonNum,
                    episodeCount = epCount,
                    seasonName = "Season $seasonNum"
                )
            )
            remaining -= epCount
            seasonNum++
        }
        return result
    }

    private fun MediaSummary.toFallbackDetail(): DetailResponse = DetailResponse(
        subjectId = subjectId,
        title = title,
        subjectType = if (isSeries) 2 else 1,
        type = if (isSeries) "Series" else "Movie",
        description = description,
        releaseDate = year,
        imdbRating = rating,
        genre = genre,
        cover = backdropUrl.ifBlank { posterUrl },
        seasons = if (isSeries) {
            listOf(SeasonInfo(season = 1, episodeCount = (episodeCount ?: 12).coerceAtLeast(1)))
        } else null
    )

    private suspend fun computeAbsoluteEpisodeIfNeeded(subjectId: String, season: Int, episode: Int): Int? {
        if (season <= 1 || episode <= 0) return null
        val seasons = findEnrichedSeasonsForSubject(subjectId)
            ?: (getEpisodes(subjectId) as? ApiResult.Success)?.data?.seasons?.takeIf { it.size > 1 }
            ?: return null
        val priorEpisodes = seasons
            .filter { it.season in 1 until season }
            .sumOf { it.episodeCount.coerceAtLeast(0) }
        return if (priorEpisodes > 0) priorEpisodes + episode else null
    }

    private fun findEnrichedSeasonsForSubject(subjectId: String): List<SeasonInfo>? {
        episodesCache[subjectId]?.data?.seasons?.takeIf { it.size > 1 }?.let { return it }
        detailCache[subjectId]?.data?.seasons?.takeIf { it.size > 1 }?.let { return it }
        detailCache.values.firstOrNull { entry ->
            entry.data.dubs?.any { it.subjectId == subjectId } == true &&
                (entry.data.seasons?.size ?: 0) > 1
        }?.data?.seasons?.let { return it }
        return null
    }

    private suspend fun resolveSeasonSpecificSubjectIdIfNeeded(subjectId: String, season: Int): String? {
        if (season <= 1) return null
        val seasons = findEnrichedSeasonsForSubject(subjectId)
        val seasonName = seasons?.firstOrNull { it.season == season }?.seasonName
        val baseTitle = detailCache[subjectId]?.data?.title?.takeIf { it.isNotBlank() }
            ?: summaryCache[subjectId]?.title?.takeIf { it.isNotBlank() }
            ?: detailCache.values.firstOrNull { entry ->
                entry.data.dubs?.any { it.subjectId == subjectId } == true
            }?.data?.title?.takeIf { it.isNotBlank() }
            ?: return null
        val cleanBase = baseTitle.replace(Regex("""(?i)\s*(?:season\s*\d+|s\d+|\[\s*[^\]]+\s*\])\s*$"""), "").trim()
        val queries = buildList {
            if (!seasonName.isNullOrBlank() && !seasonName.equals("Season $season", ignoreCase = true)) {
                add(seasonName)
            }
            add("$cleanBase Season $season")
            add("$cleanBase S$season")
        }.distinct()

        for (q in queries) {
            val hits = runCatching { nativeResolver.searchNative(q, page = 1, perPage = 8) }.getOrNull().orEmpty()
            val match = hits.firstOrNull { candidate ->
                candidate.subjectId != subjectId &&
                    candidate.isSeries &&
                    (candidate.title.contains("Season $season", ignoreCase = true) ||
                        candidate.title.contains("S$season", ignoreCase = true) ||
                        candidate.title.contains("${season}nd Season", ignoreCase = true) ||
                        candidate.title.contains("${season}rd Season", ignoreCase = true) ||
                        (!seasonName.isNullOrBlank() && candidate.title.equals(seasonName, ignoreCase = true)))
            }
            if (match != null) return match.subjectId
        }
        return null
    }

    /**
     * Fetches streams directly via MovieBoxNativeResolver (signed api.inmoviebox.com -> CloudFront
     * macdn.hakunaymatata.com, UGC bcdn.hakunaymatata.com, play-info/v2 urlprefix= HLS bypass,
     * and /sniff/config) without waiting on any external Render backend.
     */
    suspend fun getStreams(
        subjectId: String,
        season: Int = 0,
        episode: Int = 0,
        detailPath: String? = null
    ): ApiResult<List<StreamSource>> {
        return try {
            val absEp = computeAbsoluteEpisodeIfNeeded(subjectId, season, episode)
            var streams = nativeResolver.resolveStreams(
                subjectId = subjectId,
                season = season,
                episode = episode,
                absoluteEpisode = absEp
            )
                .filter { !it.url.isNullOrBlank() }
                .distinctBy { it.url }

            if (streams.isEmpty() && season > 1) {
                if (absEp != null) {
                    streams = nativeResolver.resolveStreams(
                        subjectId = subjectId,
                        season = 1,
                        episode = absEp,
                        absoluteEpisode = absEp
                    )
                        .filter { !it.url.isNullOrBlank() }
                        .distinctBy { it.url }
                }
                if (streams.isEmpty()) {
                    val seasonSpecificId = resolveSeasonSpecificSubjectIdIfNeeded(subjectId, season)
                    if (!seasonSpecificId.isNullOrBlank()) {
                        streams = nativeResolver.resolveStreams(
                            subjectId = seasonSpecificId,
                            season = 1,
                            episode = episode,
                            absoluteEpisode = episode
                        )
                            .filter { !it.url.isNullOrBlank() }
                            .distinctBy { it.url }
                    }
                }
            }
            ApiResult.Success(streams)
        } catch (t: Throwable) {
            mapException(t)
        }
    }

    suspend fun getCaptions(subjectId: String, season: Int = 0, episode: Int = 0): ApiResult<List<CaptionTrack>> {
        return try {
            val absEp = computeAbsoluteEpisodeIfNeeded(subjectId, season, episode)
            var caps = nativeResolver.resolveCaptions(
                subjectId = subjectId,
                season = season,
                episode = episode,
                absoluteEpisode = absEp
            )
                .filter { !it.url.isNullOrBlank() }
                .distinctBy { it.url }
            if (caps.isEmpty() && season > 1 && absEp != null) {
                caps = nativeResolver.resolveCaptions(
                    subjectId = subjectId,
                    season = 1,
                    episode = absEp,
                    absoluteEpisode = absEp
                )
                    .filter { !it.url.isNullOrBlank() }
                    .distinctBy { it.url }
            }
            ApiResult.Success(caps)
        } catch (t: Throwable) {
            mapException(t)
        }
    }

    suspend fun getVlcSources(subjectId: String, season: Int = 0, episode: Int = 0): ApiResult<VlcSourcesResponse> {
        return try {
            ApiResult.Success(nativeResolver.getVlcSourcesNative(subjectId, season, episode))
        } catch (t: Throwable) {
            mapException(t)
        }
    }

    suspend fun getStreamDiagnostics(subjectId: String, season: Int = 0, episode: Int = 0): ApiResult<DiagnosticsResponse> {
        return try {
            ApiResult.Success(nativeResolver.getDiagnosticsNative(subjectId, season, episode))
        } catch (t: Throwable) {
            mapException(t)
        }
    }

    suspend fun getHealth(): ApiResult<HealthResponse> {
        return try {
            ApiResult.Success(nativeResolver.checkNativeHealth())
        } catch (t: Throwable) {
            mapException(t)
        }
    }

    suspend fun getRichMediaExtras(
        subjectId: String,
        detail: DetailResponse,
        forceRefresh: Boolean = false
    ): RichMediaExtras = coroutineScope {
        val now = System.currentTimeMillis()
        val cached = richExtrasCache[subjectId]
        if (!forceRefresh && cached != null && (now - cached.cachedAtMs) < metadataTtlMs) {
            return@coroutineScope cached.data
        }

        val title = detail.title.orEmpty().trim()
        val year = detail.releaseDate?.take(4)
        val genre = detail.genre.orEmpty()
        val isLikelyAnime = subjectId.startsWith("anilist:") ||
            genre.contains("Animation", ignoreCase = true) ||
            genre.contains("Anime", ignoreCase = true) ||
            detail.country.orEmpty().equals("JP", ignoreCase = true) ||
            detail.country.orEmpty().contains("Japan", ignoreCase = true)

        val aniDef = async {
            when {
                subjectId.startsWith("anilist:") -> {
                    val aniId = subjectId.removePrefix("anilist:").toIntOrNull()
                    runCatching { ZangetsuAniListService.fetchAniListRichExtras(anilistId = aniId) }.getOrNull()
                }
                isLikelyAnime && title.isNotBlank() -> {
                    runCatching { ZangetsuAniListService.fetchAniListRichExtras(titleQuery = title) }.getOrNull()
                }
                else -> null
            }
        }

        val tmdbDef = async {
            val directTmdbId = if (subjectId.startsWith("tmdb:")) {
                subjectId.substringAfterLast(":").toIntOrNull()
            } else null
            val resolvedTmdbId = directTmdbId ?: if (title.isNotBlank()) {
                runCatching {
                    ZangetsuTmdbService.findTmdbIdByTitle(title = title, isTv = detail.isSeries, year = year)
                }.getOrNull()
            } else null
            if (resolvedTmdbId != null && resolvedTmdbId > 0) {
                runCatching { ZangetsuTmdbService.fetchTmdbRichExtras(detail.isSeries, resolvedTmdbId) }.getOrNull()
                    ?: RichMediaExtras(tmdbId = resolvedTmdbId)
            } else null
        }

        val ani = aniDef.await()
        val tmdb = tmdbDef.await()

        val merged = if (isLikelyAnime && ani != null) {
            ani.copy(
                status = ani.status.ifBlank { tmdb?.status.orEmpty() },
                creators = ani.creators.ifEmpty { tmdb?.creators.orEmpty() },
                cast = ani.cast.ifEmpty { tmdb?.cast.orEmpty() },
                relations = (ani.relations + tmdb?.relations.orEmpty()).distinctBy { it.subjectId }.take(20),
                externalWebUrl = ani.externalWebUrl.ifBlank { tmdb?.externalWebUrl.orEmpty() },
                tmdbId = tmdb?.tmdbId ?: ani.tmdbId,
                bannerUrl = ani.bannerUrl ?: tmdb?.bannerUrl
            )
        } else if (tmdb != null) {
            tmdb.copy(
                status = tmdb.status.ifBlank { ani?.status.orEmpty() },
                creators = tmdb.creators.ifEmpty { ani?.creators.orEmpty() },
                cast = tmdb.cast.ifEmpty { ani?.cast.orEmpty() },
                relations = (tmdb.relations + ani?.relations.orEmpty()).distinctBy { it.subjectId }.take(20),
                externalWebUrl = tmdb.externalWebUrl.ifBlank { ani?.externalWebUrl.orEmpty() },
                anilistId = ani?.anilistId ?: tmdb.anilistId,
                bannerUrl = tmdb.bannerUrl ?: ani?.bannerUrl,
                streamingEpisodeThumbnails = ani?.streamingEpisodeThumbnails.orEmpty()
            )
        } else {
            ani ?: RichMediaExtras(
                externalWebUrl = if (title.isNotBlank()) {
                    "https://www.google.com/search?q=${java.net.URLEncoder.encode(title, "UTF-8")}"
                } else ""
            )
        }

        richExtrasCache[subjectId] = CacheEntry(merged, now)
        merged
    }

    private suspend fun getTmdbSeasonsSummaryCached(
        tmdbTvId: Int,
        forceRefresh: Boolean
    ): List<SeasonInfo> {
        val now = System.currentTimeMillis()
        val cached = tmdbSeasonsSummaryCache[tmdbTvId]
        if (!forceRefresh && cached != null && (now - cached.cachedAtMs) < metadataTtlMs) {
            return cached.data
        }
        val fetched = runCatching { ZangetsuTmdbService.fetchTmdbSeasonsSummary(tmdbTvId) }
            .getOrNull().orEmpty()
        if (fetched.isNotEmpty()) {
            tmdbSeasonsSummaryCache[tmdbTvId] = CacheEntry(fetched, now)
        }
        return fetched
    }

    private suspend fun getTmdbRawSeasonCached(
        tmdbTvId: Int,
        tmdbSeasonNumber: Int,
        forceRefresh: Boolean
    ): Map<Int, EpisodeMetadata> {
        val rawKey = "${tmdbTvId}_S$tmdbSeasonNumber"
        val now = System.currentTimeMillis()
        val cached = tmdbRawSeasonCache[rawKey]
        if (!forceRefresh && cached != null && (now - cached.cachedAtMs) < metadataTtlMs) {
            return cached.data
        }
        val fetched = runCatching { ZangetsuTmdbService.fetchSeasonEpisodeMetadata(tmdbTvId, tmdbSeasonNumber) }
            .getOrNull().orEmpty()
        if (fetched.isNotEmpty()) {
            tmdbRawSeasonCache[rawKey] = CacheEntry(fetched, now)
        }
        return fetched
    }

    suspend fun getSeasonEpisodesMetadata(
        subjectId: String,
        title: String,
        season: Int,
        tmdbId: Int?,
        seasons: List<SeasonInfo> = emptyList(),
        year: String? = null,
        forceRefresh: Boolean = false
    ): Map<Int, EpisodeMetadata> {
        if (season <= 0) return emptyMap()

        val appSeasons = seasons.ifEmpty { episodesCache[subjectId]?.data?.seasons.orEmpty() }
            .sortedBy { it.season }
        val targetSeasonInfo = appSeasons.firstOrNull { it.season == season }
        val expectedCount = targetSeasonInfo?.episodeCount?.takeIf { it > 0 } ?: 0
        val appOffset = appSeasons.filter { it.season < season }.sumOf { it.episodeCount.coerceAtLeast(0) }

        val cacheKey = "${subjectId}_S${season}_o${appOffset}_c$expectedCount"
        val now = System.currentTimeMillis()
        val cached = seasonEpMetaCache[cacheKey]
        if (!forceRefresh && cached != null && (now - cached.cachedAtMs) < metadataTtlMs) {
            return cached.data
        }

        val resolvedTmdbId = tmdbId
            ?: richExtrasCache[subjectId]?.data?.tmdbId
            ?: if (subjectId.startsWith("tmdb:tv:")) subjectId.substringAfterLast(":").toIntOrNull() else null
            ?: if (title.isNotBlank()) {
                runCatching { ZangetsuTmdbService.findTmdbIdByTitle(title = title, isTv = true, year = year) }.getOrNull()
            } else null

        val mapped = linkedMapOf<Int, EpisodeMetadata>()

        if (resolvedTmdbId != null && resolvedTmdbId > 0) {
            val tmdbSeasons = getTmdbSeasonsSummaryCached(resolvedTmdbId, forceRefresh)
                .sortedBy { it.season }
            val directTmdbSeason = tmdbSeasons.firstOrNull { it.season == season && it.episodeCount > 0 }
            val tmdbPriorSum = tmdbSeasons.filter { it.season < season }.sumOf { it.episodeCount.coerceAtLeast(0) }

            val useDirectSeason = when {
                season == 1 -> directTmdbSeason != null || tmdbSeasons.isEmpty()
                directTmdbSeason == null -> false
                appSeasons.size <= 1 -> true
                kotlin.math.abs(appOffset - tmdbPriorSum) <= 3 -> true
                else -> false
            }

            if (useDirectSeason) {
                val rawDirect = getTmdbRawSeasonCached(resolvedTmdbId, season, forceRefresh)
                if (rawDirect.isNotEmpty()) {
                    val limit = if (expectedCount > 0) expectedCount else Int.MAX_VALUE
                    rawDirect.forEach { (epNum, meta) ->
                        if (epNum in 1..limit) {
                            mapped[epNum] = meta.copy(season = season, episode = epNum)
                        }
                    }
                }
            }

            // Cumulative absolute-episode mapping across TMDB seasons
            // Handles anime like Tokyo Revengers (all 50 eps in TMDB S1), Spy x Family, Attack on Titan split cours, etc.
            if (mapped.isEmpty() && tmdbSeasons.isNotEmpty()) {
                val startAbs = appOffset + 1
                val endAbs = if (expectedCount > 0) appOffset + expectedCount else Int.MAX_VALUE
                var runningCursor = 0
                for (tmdbSe in tmdbSeasons) {
                    val seLen = tmdbSe.episodeCount.coerceAtLeast(0)
                    if (seLen == 0) continue
                    val seStartAbs = runningCursor + 1
                    val seEndAbs = runningCursor + seLen
                    val ovStart = maxOf(startAbs, seStartAbs)
                    val ovEnd = minOf(endAbs, seEndAbs)
                    if (ovStart <= ovEnd) {
                        val rawMap = getTmdbRawSeasonCached(resolvedTmdbId, tmdbSe.season, forceRefresh)
                        for (absEp in ovStart..ovEnd) {
                            val tmdbLocalEp = absEp - runningCursor
                            val appLocalEp = absEp - appOffset
                            val meta = rawMap[tmdbLocalEp] ?: rawMap[absEp]
                            if (meta != null && appLocalEp > 0) {
                                mapped[appLocalEp] = meta.copy(season = season, episode = appLocalEp)
                            }
                        }
                    }
                    runningCursor += seLen
                    if (runningCursor >= endAbs) break
                }
            }

            // Safety fallback 1: if TMDB season 1 actually holds more episodes than its summary reported, slice by offset
            if (mapped.isEmpty() && season > 1 && appOffset > 0) {
                val rawS1 = getTmdbRawSeasonCached(resolvedTmdbId, 1, forceRefresh)
                val maxS1Key = rawS1.keys.maxOrNull() ?: 0
                if (maxS1Key > appOffset) {
                    val endAbs = if (expectedCount > 0) minOf(maxS1Key, appOffset + expectedCount) else maxS1Key
                    for (absEp in (appOffset + 1)..endAbs) {
                        val appLocalEp = absEp - appOffset
                        val meta = rawS1[absEp]
                        if (meta != null && appLocalEp > 0) {
                            mapped[appLocalEp] = meta.copy(season = season, episode = appLocalEp)
                        }
                    }
                }
            }

            // Safety fallback 2: direct TMDB season if still empty
            if (mapped.isEmpty() && !useDirectSeason && directTmdbSeason != null) {
                val rawDirect = getTmdbRawSeasonCached(resolvedTmdbId, season, forceRefresh)
                rawDirect.forEach { (epNum, meta) ->
                    mapped[epNum] = meta.copy(season = season, episode = epNum)
                }
            }
        }

        // AniList streamingEpisodes fallback (for Season 1 AND Season 2+ sequels when TMDB lacks data/thumbnails)
        val missingThumbs = mapped.isEmpty() ||
            (expectedCount > 0 && mapped.size < expectedCount) ||
            mapped.values.any { it.thumbnailUrl.isNullOrBlank() }

        if (missingThumbs) {
            val aniFallback: Map<Int, EpisodeMetadata> = when {
                season == 1 -> richExtrasCache[subjectId]?.data?.streamingEpisodeThumbnails.orEmpty()
                targetSeasonInfo?.subjectId?.startsWith("anilist:") == true -> {
                    val aniSeasonId = targetSeasonInfo.subjectId.removePrefix("anilist:").toIntOrNull()
                    if (aniSeasonId != null && aniSeasonId > 0) {
                        runCatching { ZangetsuAniListService.fetchStreamingEpisodesById(aniSeasonId, season) }
                            .getOrNull().orEmpty()
                    } else emptyMap()
                }
                else -> emptyMap()
            }

            aniFallback.forEach { (epNum, aniMeta) ->
                val existing = mapped[epNum]
                if (existing == null) {
                    mapped[epNum] = aniMeta.copy(season = season, episode = epNum)
                } else if (existing.thumbnailUrl.isNullOrBlank() && !aniMeta.thumbnailUrl.isNullOrBlank()) {
                    mapped[epNum] = existing.copy(
                        thumbnailUrl = aniMeta.thumbnailUrl,
                        title = existing.title.ifBlank { aniMeta.title }
                    )
                }
            }
        }

        if (mapped.isNotEmpty()) {
            seasonEpMetaCache[cacheKey] = CacheEntry(mapped, now)
        }
        return mapped
    }

    fun clearMemoryCaches() {
        homeCache = null
        detailCache.clear()
        episodesCache.clear()
        richExtrasCache.clear()
        seasonEpMetaCache.clear()
        tmdbSeasonsSummaryCache.clear()
        tmdbRawSeasonCache.clear()
        genreCardsCache.clear()
    }

    // ---------- Room Persistence ----------
    fun observeWatchlist(): Flow<List<WatchlistEntity>> = dao.observeWatchlist()
    fun observeIsInWatchlist(subjectId: String): Flow<Boolean> = dao.observeIsInWatchlist(subjectId)

    suspend fun toggleWatchlist(item: MediaSummary, currentlyInWatchlist: Boolean) {
        if (currentlyInWatchlist) {
            dao.deleteFromWatchlist(item.subjectId)
        } else {
            dao.upsertWatchlist(
                WatchlistEntity(
                    subjectId = item.subjectId,
                    title = item.title,
                    posterUrl = item.posterUrl,
                    rating = item.rating,
                    year = item.year,
                    isSeries = item.isSeries,
                    genre = item.genre
                )
            )
        }
    }

    suspend fun removeFromWatchlist(subjectId: String) = dao.deleteFromWatchlist(subjectId)

    fun observeWatchHistory(): Flow<List<WatchHistoryEntity>> = dao.observeWatchHistory()
    fun observeSubjectHistory(subjectId: String): Flow<List<WatchHistoryEntity>> = dao.observeSubjectHistory(subjectId)

    suspend fun getLatestHistoryForSubject(subjectId: String): WatchHistoryEntity? =
        dao.getLatestHistoryForSubject(subjectId)

    suspend fun getHistoryForEpisode(subjectId: String, season: Int, episode: Int, isSeries: Boolean): WatchHistoryEntity? {
        val key = if (isSeries) "${subjectId}_S${season}_E${episode}" else subjectId
        return dao.getHistoryById(key)
    }

    suspend fun savePlaybackProgress(
        subjectId: String,
        title: String,
        posterUrl: String,
        isSeries: Boolean,
        season: Int,
        episode: Int,
        positionMs: Long,
        durationMs: Long
    ) {
        if (positionMs < 0L) return
        val key = if (isSeries) "${subjectId}_S${season}_E${episode}" else subjectId
        dao.upsertWatchHistory(
            WatchHistoryEntity(
                historyId = key,
                subjectId = subjectId,
                title = title,
                posterUrl = posterUrl,
                isSeries = isSeries,
                season = season,
                episode = episode,
                positionMs = positionMs,
                durationMs = durationMs.coerceAtLeast(0L)
            )
        )
    }

    suspend fun deleteHistoryItem(historyId: String) = dao.deleteWatchHistoryById(historyId)
    suspend fun clearWatchHistory() = dao.clearWatchHistory()

    fun observeSearchHistory(): Flow<List<SearchHistoryEntity>> = dao.observeSearchHistory()
    suspend fun saveSearchQuery(query: String) {
        val trimmed = query.trim()
        if (trimmed.isNotEmpty()) {
            dao.upsertSearchQuery(SearchHistoryEntity(query = trimmed))
        }
    }
    suspend fun deleteSearchQuery(query: String) = dao.deleteSearchQuery(query)
    suspend fun clearSearchHistory() = dao.clearSearchHistory()

    suspend fun getUserPreference(subjectId: String): UserPreferenceEntity? = dao.getUserPreference(subjectId)
    suspend fun saveUserPreference(pref: UserPreferenceEntity) = dao.upsertUserPreference(pref)

    fun observeDownloads(): Flow<List<com.example.data.local.DownloadItemEntity>> = dao.observeDownloads()
    fun observeDownloadsForSubject(rootSubjectId: String): Flow<List<com.example.data.local.DownloadItemEntity>> =
        dao.observeDownloadsForSubject(rootSubjectId)
    suspend fun getCompletedDownload(subjectId: String, season: Int, episode: Int): com.example.data.local.DownloadItemEntity? =
        dao.getCompletedDownload(subjectId, season, episode)
}
