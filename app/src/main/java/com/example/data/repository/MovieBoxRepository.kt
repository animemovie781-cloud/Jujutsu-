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
import com.example.data.model.EpisodesResponse
import com.example.data.model.HealthResponse
import com.example.data.model.HomeFeed
import com.example.data.model.MediaSummary
import com.example.data.model.ProviderMediaFilter
import com.example.data.model.ProviderSortOption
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
    private val detailCache = ConcurrentHashMap<String, CacheEntry<DetailResponse>>()
    private val episodesCache = ConcurrentHashMap<String, CacheEntry<EpisodesResponse>>()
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

    suspend fun discoverByGenre(genre: String, mode: CatalogSourceMode): ApiResult<List<MediaSummary>> {
        return try {
            val list = when (mode) {
                CatalogSourceMode.ANIME -> ZangetsuAniListService.fetchAnimeByGenre(genre)
                CatalogSourceMode.MOVIE_TV -> ZangetsuTmdbService.discoverByGenre(genre)
                CatalogSourceMode.MOVIEBOX -> {
                    val tmdb = ZangetsuTmdbService.discoverByGenre(genre)
                    tmdb.ifEmpty { ZangetsuAniListService.fetchAnimeByGenre(genre) }
                }
            }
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

        if (subjectId.startsWith("anilist:")) {
            val aniId = subjectId.removePrefix("anilist:").toIntOrNull()
            val detail = aniId?.let { runCatching { ZangetsuAniListService.fetchAnimeDetail(it) }.getOrNull() }
                ?: summaryCache[subjectId]?.toFallbackDetail()
            return if (detail != null) {
                detailCache[subjectId] = CacheEntry(detail, now)
                ApiResult.Success(detail)
            } else {
                ApiResult.Error(ErrorKind.NOT_FOUND, "Anime metadata unavailable.")
            }
        }

        if (subjectId.startsWith("tmdb:")) {
            val parts = subjectId.split(":")
            val isTv = parts.getOrNull(1) == "tv"
            val tmdbId = parts.getOrNull(2)?.toIntOrNull()
            val detail = tmdbId?.let { runCatching { ZangetsuTmdbService.fetchTmdbDetail(isTv, it) }.getOrNull() }
                ?: summaryCache[subjectId]?.toFallbackDetail()
            return if (detail != null) {
                detailCache[subjectId] = CacheEntry(detail, now)
                ApiResult.Success(detail)
            } else {
                ApiResult.Error(ErrorKind.NOT_FOUND, "Movie/Series metadata unavailable.")
            }
        }

        return try {
            val nativeDetail = nativeResolver.getDetailNative(subjectId)
                ?: summaryCache[subjectId]?.toFallbackDetail()
                ?: return ApiResult.Error(ErrorKind.NOT_FOUND, "Title details not found.")
            detailCache[subjectId] = CacheEntry(nativeDetail, now)
            ApiResult.Success(nativeDetail)
        } catch (t: Throwable) {
            mapException(t)
        }
    }

    suspend fun getEpisodes(subjectId: String, forceRefresh: Boolean = false): ApiResult<EpisodesResponse> {
        val now = System.currentTimeMillis()
        val cached = episodesCache[subjectId]
        if (!forceRefresh && cached != null && (now - cached.cachedAtMs) < metadataTtlMs) {
            return ApiResult.Success(cached.data)
        }

        if (subjectId.startsWith("anilist:")) {
            val aniId = subjectId.removePrefix("anilist:").toIntOrNull()
            val aniEp = aniId?.let { runCatching { ZangetsuAniListService.fetchAnimeEpisodes(it) }.getOrNull() }
                ?.takeIf { it.seasons.isNotEmpty() }
                ?: summaryCache[subjectId]?.episodeCount?.takeIf { it > 0 }?.let { epCount ->
                    EpisodesResponse(subjectId = subjectId, seasons = listOf(SeasonInfo(season = 1, episodeCount = epCount)))
                }
            return if (aniEp != null && aniEp.seasons.isNotEmpty()) {
                episodesCache[subjectId] = CacheEntry(aniEp, now)
                ApiResult.Success(aniEp)
            } else {
                ApiResult.Success(EpisodesResponse(subjectId = subjectId, seasons = emptyList()))
            }
        }

        if (subjectId.startsWith("tmdb:tv:")) {
            val tmdbId = subjectId.removePrefix("tmdb:tv:").toIntOrNull()
            val tmdbEp = tmdbId?.let { runCatching { ZangetsuTmdbService.fetchTmdbEpisodes(it) }.getOrNull() }
            return if (tmdbEp != null) {
                episodesCache[subjectId] = CacheEntry(tmdbEp, now)
                ApiResult.Success(tmdbEp)
            } else {
                ApiResult.Success(EpisodesResponse(subjectId = subjectId, seasons = emptyList()))
            }
        }

        return try {
            val nativeEp = nativeResolver.getEpisodesNative(subjectId)
                ?: EpisodesResponse(subjectId = subjectId, seasons = emptyList())
            episodesCache[subjectId] = CacheEntry(nativeEp, now)
            ApiResult.Success(nativeEp)
        } catch (t: Throwable) {
            mapException(t)
        }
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
        cover = backdropUrl.ifBlank { posterUrl }
    )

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
            val streams = nativeResolver.resolveStreams(subjectId, season, episode)
                .filter { !it.url.isNullOrBlank() }
                .distinctBy { it.url }
            ApiResult.Success(streams)
        } catch (t: Throwable) {
            mapException(t)
        }
    }

    suspend fun getCaptions(subjectId: String, season: Int = 0, episode: Int = 0): ApiResult<List<CaptionTrack>> {
        return try {
            val caps = nativeResolver.resolveCaptions(subjectId, season, episode)
                .filter { !it.url.isNullOrBlank() }
                .distinctBy { it.url }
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

    fun clearMemoryCaches() {
        homeCache = null
        detailCache.clear()
        episodesCache.clear()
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
