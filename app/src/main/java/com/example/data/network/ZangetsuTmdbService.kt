package com.example.data.network

import com.example.data.model.CastMember
import com.example.data.model.DetailResponse
import com.example.data.model.EpisodeMetadata
import com.example.data.model.EpisodesResponse
import com.example.data.model.HomeFeed
import com.example.data.model.HomeFeedSection
import com.example.data.model.MediaSummary
import com.example.data.model.ProviderMediaFilter
import com.example.data.model.ProviderSortOption
import com.example.data.model.RelatedMediaItem
import com.example.data.model.RichMediaExtras
import com.example.data.model.SeasonInfo
import com.example.data.model.StreamingServiceItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

/**
 * Zangetsu TMDB Discovery & Streaming Providers service, ported from:
 * - lib/core/metadata/tmdb.dart (primary host + ISP DNS fallback api.tmdb.org)
 * - lib/core/metadata/streaming_providers.dart (watch providers rail)
 * - lib/core/zmode/tmdb_catalogue.dart (discovery rows & watch provider discover)
 */
object ZangetsuTmdbService {

    private const val PRIMARY_HOST = "api.themoviedb.org"
    private const val FALLBACK_HOST = "api.tmdb.org"
    private const val TMDB_IMG_POSTER = "https://image.tmdb.org/t/p/w500"
    private const val TMDB_IMG_BACKDROP = "https://image.tmdb.org/t/p/w780"
    private const val TMDB_IMG_STILL = "https://image.tmdb.org/t/p/w300"
    private const val TMDB_IMG_PROFILE = "https://image.tmdb.org/t/p/w185"
    private const val TMDB_IMG_LOGO = "https://image.tmdb.org/t/p/w154"
    private const val TMDB_V3_KEY = "fab792d6c5936a7332045ca4565c7353"

    // Priority ranking ported from Zangetsu's kPopularProviderIds + major regional/global platforms
    private val popularProviderIds = listOf(
        8,      // Netflix
        119,    // Amazon Prime Video
        9,      // Amazon Prime Video (US)
        2336,   // JioHotstar
        122,    // Hotstar
        337,    // Disney+
        350,    // Apple TV+
        283,    // Crunchyroll
        1899,   // Max
        237,    // SonyLIV
        232,    // Zee5
        220,    // JioCinema
        15,     // Hulu
        531,    // Paramount+
        386,    // Peacock
        11,     // MUBI
        561,    // Lionsgate Play
        520,    // Discovery+
        315,    // Hoichoi
        309,    // Sun NXT
        532,    // aha
        218,    // Eros Now
        515     // MX Player
    )

    private val providerBrandColors = mapOf(
        8 to 0xFFE50914L,       // Netflix
        119 to 0xFF00A8E1L,     // Prime Video
        9 to 0xFF00A8E1L,
        337 to 0xFF113CCFL,     // Disney+
        2336 to 0xFF141838L,    // JioHotstar
        122 to 0xFF141838L,
        350 to 0xFF1C1C22L,     // Apple TV+
        1899 to 0xFF002BE7L,    // Max
        283 to 0xFFF47521L,     // Crunchyroll
        15 to 0xFF1CE783L,      // Hulu
        531 to 0xFF0064FFL,     // Paramount+
        386 to 0xFF18181FL,     // Peacock
        220 to 0xFFD9008DL,     // JioCinema
        237 to 0xFF21212BL,     // SonyLIV
        232 to 0xFF6B21A8L,     // Zee5
        11 to 0xFF0F172AL,      // MUBI
        561 to 0xFF1E293BL,     // Lionsgate Play
        520 to 0xFF0C4A6EL,     // Discovery+
        315 to 0xFF991B1BL,     // Hoichoi
        309 to 0xFFD97706L,     // Sun NXT
        532 to 0xFFEA580CL      // aha
    )

    private val movieGenres = mapOf(
        28 to "Action", 12 to "Adventure", 16 to "Animation", 35 to "Comedy",
        80 to "Crime", 99 to "Documentary", 18 to "Drama", 10751 to "Family",
        14 to "Fantasy", 36 to "History", 27 to "Horror", 10402 to "Music",
        9648 to "Mystery", 10749 to "Romance", 878 to "Sci-Fi", 53 to "Thriller",
        10752 to "War", 37 to "Western"
    )

    private val tvGenres = mapOf(
        10759 to "Action & Adventure", 16 to "Animation", 35 to "Comedy", 80 to "Crime",
        99 to "Documentary", 18 to "Drama", 10751 to "Family", 10762 to "Kids",
        9648 to "Mystery", 10763 to "News", 10764 to "Reality", 10765 to "Sci-Fi & Fantasy",
        10766 to "Soap", 10767 to "Talk", 10768 to "War & Politics", 37 to "Western"
    )

    private val providerCache = mutableMapOf<String, List<StreamingServiceItem>>()

    private suspend fun getJson(
        path: String,
        params: Map<String, String> = emptyMap()
    ): JSONObject? = withContext(Dispatchers.IO) {
        for (host in listOf(PRIMARY_HOST, FALLBACK_HOST)) {
            val result = runCatching {
                val urlBuilder = "https://$host/3$path".toHttpUrl().newBuilder()
                    .addQueryParameter("api_key", TMDB_V3_KEY)
                params.forEach { (k, v) -> urlBuilder.addQueryParameter(k, v) }
                val req = Request.Builder()
                    .url(urlBuilder.build())
                    .header("Accept", "application/json")
                    .build()
                MovieBoxApiClient.okHttpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@runCatching null
                    val body = resp.body?.string().orEmpty()
                    if (body.isBlank()) null else JSONObject(body)
                }
            }.getOrNull()
            if (result != null) return@withContext result
        }
        null
    }

    suspend fun getStreamingServices(region: String = "IN"): List<StreamingServiceItem> {
        providerCache[region]?.let { return it }
        return coroutineScope {
            val inTvDef = async { getJson("/watch/providers/tv", mapOf("watch_region" to region)) }
            val inMovieDef = async { getJson("/watch/providers/movie", mapOf("watch_region" to region)) }
            val usTvDef = if (!region.equals("US", ignoreCase = true)) {
                async { getJson("/watch/providers/tv", mapOf("watch_region" to "US")) }
            } else null
            val usMovieDef = if (!region.equals("US", ignoreCase = true)) {
                async { getJson("/watch/providers/movie", mapOf("watch_region" to "US")) }
            } else null

            val responses = listOfNotNull(
                inTvDef.await(),
                inMovieDef.await(),
                usTvDef?.await(),
                usMovieDef?.await()
            )
            val byId = linkedMapOf<Int, StreamingServiceItem>()
            val seenNames = mutableSetOf<String>()
            for (json in responses) {
                val arr = json.optJSONArray("results") ?: continue
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optInt("provider_id", -1)
                    val name = obj.optString("provider_name").trim()
                    val logoPath = obj.optString("logo_path").trim()
                    if (id <= 0 || name.isBlank() || logoPath.isBlank()) continue
                    val lowerName = name.lowercase()
                    if (lowerName.contains("with ads") ||
                        lowerName.contains("amazon channel") ||
                        lowerName.contains("apple tv channel") ||
                        lowerName.contains("roku premium")
                    ) continue
                    val normName = lowerName.replace(Regex("[^a-z0-9]"), "")
                    if (!seenNames.add(normName)) continue
                    byId.putIfAbsent(
                        id,
                        StreamingServiceItem(
                            providerId = id,
                            name = name,
                            logoUrl = "$TMDB_IMG_LOGO$logoPath",
                            priority = obj.optInt("display_priority", 999),
                            brandColorHex = providerBrandColors[id] ?: 0xFF20212AL
                        )
                    )
                }
            }
            val sorted = byId.values.sortedWith(
                compareBy<StreamingServiceItem> {
                    val idx = popularProviderIds.indexOf(it.providerId)
                    if (idx < 0) popularProviderIds.size else idx
                }.thenBy { it.priority }.thenBy { it.name }
            )
            if (sorted.isNotEmpty()) {
                providerCache[region] = sorted
            }
            sorted
        }
    }

    suspend fun fetchZangetsuHome(): HomeFeed = coroutineScope {
        val rows = listOf(
            Triple("Recently released", "/trending/all/week", null),
            Triple("Now Playing", "/movie/now_playing", false),
            Triple("Airing Today", "/tv/on_the_air", true),
            Triple("Popular Movies", "/movie/popular", false),
            Triple("Popular Series", "/tv/popular", true),
            Triple("Top Rated", "/movie/top_rated", false)
        )
        val deferred = rows.map { (title, path, forcedTv) ->
            async {
                val json = getJson(path)
                val items = parseTmdbItems(json?.optJSONArray("results"), forcedTv = forcedTv)
                if (items.isEmpty()) null else HomeFeedSection(title = title, items = items)
            }
        }
        val sections = deferred.mapNotNull { it.await() }
        val heroItems = sections.firstOrNull()?.items?.take(6).orEmpty()
        HomeFeed(heroItems = heroItems, sections = sections)
    }

    suspend fun fetchTmdbDetail(isTv: Boolean, tmdbId: Int): DetailResponse? {
        val path = if (isTv) "/tv/$tmdbId" else "/movie/$tmdbId"
        val json = getJson(path) ?: return null
        val title = (if (isTv) json.optString("name") else json.optString("title"))
            .ifBlank { json.optString("original_name").ifBlank { json.optString("original_title") } }
            .trim()
        if (title.isBlank()) return null

        val backdrop = json.optString("backdrop_path").takeIf { it.isNotBlank() && it != "null" }
            ?.let { "$TMDB_IMG_BACKDROP$it" }
        val poster = json.optString("poster_path").takeIf { it.isNotBlank() && it != "null" }
            ?.let { "$TMDB_IMG_POSTER$it" }
        val voteAvg = json.optDouble("vote_average", 0.0)
        val rating = if (voteAvg > 0.1) String.format(java.util.Locale.US, "%.1f", voteAvg) else ""
        val dateStr = if (isTv) json.optString("first_air_date") else json.optString("release_date")
        val runtimeMin = if (isTv) {
            json.optJSONArray("episode_run_time")?.optInt(0, 0) ?: 0
        } else {
            json.optInt("runtime", 0)
        }
        val genresArr = json.optJSONArray("genres")
        val genres = buildList {
            if (genresArr != null) {
                for (i in 0 until genresArr.length()) {
                    genresArr.optJSONObject(i)?.optString("name")?.takeIf { it.isNotBlank() }?.let { add(it) }
                }
            }
        }.take(4).joinToString(", ")

        val seasons = if (isTv) extractTmdbSeasons(json) else emptyList()

        return DetailResponse(
            subjectId = "tmdb:${if (isTv) "tv" else "movie"}:$tmdbId",
            title = title,
            subjectType = if (isTv) 2 else 1,
            type = if (isTv) "Series" else "Movie",
            description = json.optString("overview").takeUnless { it == "null" }.orEmpty().trim(),
            releaseDate = dateStr.takeUnless { it == "null" }.orEmpty(),
            duration = if (runtimeMin > 0) (runtimeMin * 60).toString() else "",
            imdbRating = rating,
            genre = genres,
            cover = backdrop ?: poster.orEmpty(),
            seasons = seasons.ifEmpty { null }
        )
    }

    suspend fun fetchTmdbEpisodes(tmdbTvId: Int): EpisodesResponse? {
        val json = getJson("/tv/$tmdbTvId") ?: return null
        val seasons = extractTmdbSeasons(json)
        return EpisodesResponse(
            subjectId = "tmdb:tv:$tmdbTvId",
            seasons = seasons
        )
    }

    suspend fun fetchTmdbSeasonsSummary(tmdbTvId: Int): List<SeasonInfo> {
        if (tmdbTvId <= 0) return emptyList()
        val json = getJson("/tv/$tmdbTvId") ?: return emptyList()
        return extractTmdbSeasons(json)
    }

    /**
     * Searches TMDB (TV or Movie) by title and returns the best matching TMDB ID.
     */
    suspend fun findTmdbIdByTitle(
        title: String,
        isTv: Boolean,
        year: String? = null
    ): Int? {
        val cleanTitle = title
            .replace(Regex("""(?i)\s*(?:season|part|cour|stage)\s*\d+.*$"""), "")
            .replace(Regex("""(?i)\s*\d+(?:st|nd|rd|th)\s+season.*$"""), "")
            .replace(Regex("""(?i)\s*\[.*?\]|\s*\(.*?\)"""), "")
            .trim()
        if (cleanTitle.length < 2) return null

        val endpoint = if (isTv) "/search/tv" else "/search/movie"
        val searchJson = getJson(endpoint, mapOf("query" to cleanTitle, "page" to "1")) ?: return null
        val results = searchJson.optJSONArray("results") ?: return null
        if (results.length() == 0) return null

        val targetNorm = cleanTitle.lowercase().replace(Regex("[^a-z0-9]"), "")
        val targetYr = year?.take(4)?.toIntOrNull()
        var bestId = -1
        var bestScore = -1

        for (i in 0 until minOf(results.length(), 8)) {
            val obj = results.optJSONObject(i) ?: continue
            val id = obj.optInt("id", -1)
            if (id <= 0) continue
            val name = (if (isTv) obj.optString("name") else obj.optString("title"))
                .lowercase().replace(Regex("[^a-z0-9]"), "")
            val origName = (if (isTv) obj.optString("original_name") else obj.optString("original_title"))
                .lowercase().replace(Regex("[^a-z0-9]"), "")
            val candYr = (if (isTv) obj.optString("first_air_date") else obj.optString("release_date"))
                .take(4).toIntOrNull()

            var score = 0
            if (name == targetNorm || origName == targetNorm) score += 100
            else if (name.contains(targetNorm) || targetNorm.contains(name)) score += 65
            else if (origName.isNotBlank() && (origName.contains(targetNorm) || targetNorm.contains(origName))) score += 55

            if (targetYr != null && candYr != null) {
                score += when {
                    targetYr == candYr -> 30
                    kotlin.math.abs(targetYr - candYr) <= 2 -> 15
                    else -> -10
                }
            }
            if (score > bestScore) {
                bestScore = score
                bestId = id
            }
        }

        return if (bestId > 0 && bestScore >= 45) bestId else null
    }

    /**
     * Fetches real episode thumbnails (still_path), titles, ratings, runtime, and air dates for a season.
     */
    suspend fun fetchSeasonEpisodeMetadata(
        tmdbTvId: Int,
        seasonNumber: Int
    ): Map<Int, EpisodeMetadata> {
        if (tmdbTvId <= 0 || seasonNumber <= 0) return emptyMap()
        val json = getJson("/tv/$tmdbTvId/season/$seasonNumber") ?: return emptyMap()
        val epsArr = json.optJSONArray("episodes") ?: return emptyMap()
        val out = linkedMapOf<Int, EpisodeMetadata>()
        for (i in 0 until epsArr.length()) {
            val ep = epsArr.optJSONObject(i) ?: continue
            val epNum = ep.optInt("episode_number", i + 1).takeIf { it > 0 } ?: continue
            val name = ep.optString("name").takeUnless { it == "null" }.orEmpty().trim()
            val stillPath = ep.optString("still_path").takeIf { it.isNotBlank() && it != "null" }
            val voteAvg = ep.optDouble("vote_average", 0.0)
            val rating = if (voteAvg > 0.1) String.format(java.util.Locale.US, "%.1f", voteAvg) else null
            val runtime = ep.optInt("runtime", 0).takeIf { it > 0 }
            val airDate = ep.optString("air_date").takeIf { it.isNotBlank() && it != "null" }
            val overview = ep.optString("overview").takeIf { it.isNotBlank() && it != "null" }?.trim()
            out[epNum] = EpisodeMetadata(
                season = seasonNumber,
                episode = epNum,
                title = name,
                thumbnailUrl = stillPath?.let { "$TMDB_IMG_STILL$it" },
                rating = rating,
                runtimeMin = runtime,
                airDate = airDate,
                overview = overview
            )
        }
        return out
    }

    /**
     * Fetches rich Zangetsu detail extras from TMDB: status, creators/studios, cast, recommendations,
     * similar titles, and external web URL.
     */
    suspend fun fetchTmdbRichExtras(isTv: Boolean, tmdbId: Int): RichMediaExtras? {
        if (tmdbId <= 0) return null
        val path = if (isTv) "/tv/$tmdbId" else "/movie/$tmdbId"
        val json = getJson(path, mapOf("append_to_response" to "credits,recommendations,similar")) ?: return null

        val rawStatus = json.optString("status").takeUnless { it == "null" }.orEmpty().trim()
        val normalizedStatus = when {
            rawStatus.equals("Returning Series", ignoreCase = true) -> "Ongoing"
            rawStatus.equals("In Production", ignoreCase = true) -> "Ongoing"
            rawStatus.equals("Ended", ignoreCase = true) -> "Finished"
            rawStatus.isNotBlank() -> rawStatus
            else -> ""
        }

        val creators = buildList {
            if (isTv) {
                val createdBy = json.optJSONArray("created_by")
                if (createdBy != null) {
                    for (i in 0 until createdBy.length()) {
                        createdBy.optJSONObject(i)?.optString("name")?.takeIf { it.isNotBlank() }?.let { add(it) }
                    }
                }
            }
            if (isEmpty()) {
                val companies = json.optJSONArray("production_companies")
                if (companies != null) {
                    for (i in 0 until minOf(companies.length(), 3)) {
                        companies.optJSONObject(i)?.optString("name")?.takeIf { it.isNotBlank() }?.let { add(it) }
                    }
                }
            }
            if (isEmpty() && isTv) {
                val networks = json.optJSONArray("networks")
                if (networks != null) {
                    for (i in 0 until minOf(networks.length(), 2)) {
                        networks.optJSONObject(i)?.optString("name")?.takeIf { it.isNotBlank() }?.let { add(it) }
                    }
                }
            }
        }.distinct().take(4)

        val castArr = json.optJSONObject("credits")?.optJSONArray("cast")
        val cast = buildList {
            if (castArr != null) {
                for (i in 0 until minOf(castArr.length(), 18)) {
                    val c = castArr.optJSONObject(i) ?: continue
                    val id = c.optInt("id", i).toString()
                    val name = c.optString("name").trim()
                    if (name.isBlank()) continue
                    val role = c.optString("character").takeUnless { it == "null" }.orEmpty().trim()
                    val profile = c.optString("profile_path").takeIf { it.isNotBlank() && it != "null" }
                        ?.let { "$TMDB_IMG_PROFILE$it" }.orEmpty()
                    add(CastMember(id = "tmdb_$id", name = name, role = role, imageUrl = profile))
                }
            }
        }

        val relations = buildList {
            val recItems = parseTmdbItems(
                json.optJSONObject("recommendations")?.optJSONArray("results"),
                forcedTv = isTv
            )
            recItems.take(8).forEach { m ->
                add(
                    RelatedMediaItem(
                        subjectId = m.subjectId,
                        title = m.title,
                        posterUrl = m.posterUrl.ifBlank { m.backdropUrl },
                        relationLabel = "Recommended",
                        format = if (m.isSeries) "TV" else "Movie",
                        year = m.year,
                        rating = m.rating,
                        isSeries = m.isSeries
                    )
                )
            }
            val simItems = parseTmdbItems(
                json.optJSONObject("similar")?.optJSONArray("results"),
                forcedTv = isTv
            )
            simItems.take(8).forEach { m ->
                if (none { it.subjectId == m.subjectId }) {
                    add(
                        RelatedMediaItem(
                            subjectId = m.subjectId,
                            title = m.title,
                            posterUrl = m.posterUrl.ifBlank { m.backdropUrl },
                            relationLabel = "Similar",
                            format = if (m.isSeries) "TV" else "Movie",
                            year = m.year,
                            rating = m.rating,
                            isSeries = m.isSeries
                        )
                    )
                }
            }
        }

        val backdrop = json.optString("backdrop_path").takeIf { it.isNotBlank() && it != "null" }
            ?.let { "$TMDB_IMG_BACKDROP$it" }
        val nativeTitle = (if (isTv) json.optString("original_name") else json.optString("original_title"))
            .takeUnless { it == "null" }.orEmpty().trim()

        return RichMediaExtras(
            status = normalizedStatus,
            creators = creators,
            cast = cast,
            relations = relations,
            externalWebUrl = "https://www.themoviedb.org/${if (isTv) "tv" else "movie"}/$tmdbId",
            formatLabel = if (isTv) "TV Series" else "Movie",
            nativeTitle = nativeTitle,
            tmdbId = tmdbId,
            bannerUrl = backdrop
        )
    }

    /**
     * Searches TMDB TV by title (and optional release year) and returns multi-season breakdown
     * when a series on MovieBox/AniList is flattened into a single season (e.g., 1 Season 78 Eps -> 3 Seasons).
     */
    suspend fun searchTvSeasonsByTitle(title: String, year: String? = null): List<SeasonInfo> {
        val bestId = findTmdbIdByTitle(title = title, isTv = true, year = year) ?: return emptyList()
        val tvJson = getJson("/tv/$bestId") ?: return emptyList()
        return extractTmdbSeasons(tvJson)
    }

    private fun extractTmdbSeasons(json: JSONObject): List<SeasonInfo> {
        val seasonsArr = json.optJSONArray("seasons")
        val seasons = mutableListOf<SeasonInfo>()
        if (seasonsArr != null) {
            for (i in 0 until seasonsArr.length()) {
                val s = seasonsArr.optJSONObject(i) ?: continue
                val seNum = s.optInt("season_number", 0)
                val epCount = s.optInt("episode_count", 0)
                val sName = s.optString("name").takeIf { it.isNotBlank() && it != "null" }
                if (seNum > 0 && epCount > 0) {
                    seasons.add(SeasonInfo(season = seNum, episodeCount = epCount, seasonName = sName))
                }
            }
        }
        if (seasons.isEmpty()) {
            val totalSeasons = json.optInt("number_of_seasons", 0)
            val totalEps = json.optInt("number_of_episodes", 0)
            if (totalSeasons > 0) {
                val perSeason = if (totalEps >= totalSeasons) (totalEps / totalSeasons).coerceAtLeast(1) else 10
                for (se in 1..totalSeasons) {
                    seasons.add(SeasonInfo(season = se, episodeCount = perSeason))
                }
            } else if (totalEps > 0) {
                seasons.add(SeasonInfo(season = 1, episodeCount = totalEps))
            } else {
                seasons.add(SeasonInfo(season = 1, episodeCount = 12))
            }
        }
        return seasons.sortedBy { it.season }
    }

    suspend fun discoverByGenre(genreName: String, page: Int = 1): List<MediaSummary> = coroutineScope {
        val movieGenreId = movieGenres.entries.firstOrNull {
            it.value.equals(genreName, ignoreCase = true) ||
                genreName.contains(it.value, ignoreCase = true)
        }?.key
        val tvGenreId = tvGenres.entries.firstOrNull {
            it.value.equals(genreName, ignoreCase = true) ||
                it.value.contains(genreName, ignoreCase = true)
        }?.key

        val movieDef = async {
            if (movieGenreId == null) emptyList()
            else {
                val json = getJson(
                    "/discover/movie",
                    mapOf("page" to page.toString(), "with_genres" to movieGenreId.toString(), "sort_by" to "popularity.desc")
                )
                parseTmdbItems(json?.optJSONArray("results"), forcedTv = false)
            }
        }
        val tvDef = async {
            if (tvGenreId == null) emptyList()
            else {
                val json = getJson(
                    "/discover/tv",
                    mapOf("page" to page.toString(), "with_genres" to tvGenreId.toString(), "sort_by" to "popularity.desc")
                )
                parseTmdbItems(json?.optJSONArray("results"), forcedTv = true)
            }
        }
        val m = movieDef.await()
        val t = tvDef.await()
        val interleaved = mutableListOf<MediaSummary>()
        val maxLen = maxOf(m.size, t.size)
        for (i in 0 until maxLen) {
            if (i < m.size) interleaved.add(m[i])
            if (i < t.size) interleaved.add(t[i])
        }
        interleaved.distinctBy { it.subjectId }
    }

    val TMDB_GENRES: List<String> = listOf(
        "Action",
        "Adventure",
        "Animation",
        "Comedy",
        "Crime",
        "Documentary",
        "Drama",
        "Family",
        "Fantasy",
        "History",
        "Horror",
        "Music",
        "Mystery",
        "Romance",
        "Sci-Fi",
        "Thriller",
        "War",
        "Western"
    )

    suspend fun fetchGenreBackdrops(genres: List<String> = TMDB_GENRES): Map<String, String> = coroutineScope {
        val deferreds = genres.map { genreName ->
            val genreId = movieGenres.entries.firstOrNull {
                it.value.equals(genreName, ignoreCase = true)
            }?.key
            genreName to async {
                if (genreId == null) emptyList<String>()
                else {
                    val json = getJson(
                        "/discover/movie",
                        mapOf(
                            "page" to "1",
                            "with_genres" to genreId.toString(),
                            "sort_by" to "popularity.desc"
                        )
                    )
                    val arr = json?.optJSONArray("results")
                    buildList {
                        if (arr != null) {
                            for (i in 0 until minOf(arr.length(), 10)) {
                                val bp = arr.optJSONObject(i)?.optString("backdrop_path")
                                    ?.takeIf { it.isNotBlank() && it != "null" }
                                if (bp != null) add("$TMDB_IMG_BACKDROP$bp")
                            }
                        }
                    }
                }
            }
        }
        val used = mutableSetOf<String>()
        val out = linkedMapOf<String, String>()
        deferreds.forEach { (genreName, def) ->
            val candidates = runCatching { def.await() }.getOrDefault(emptyList())
            val pick = candidates.firstOrNull { it !in used } ?: candidates.firstOrNull()
            if (!pick.isNullOrBlank()) {
                used.add(pick)
                out[genreName] = pick
            }
        }
        out
    }

    suspend fun discoverByProvider(
        providerId: Int,
        region: String = "IN",
        page: Int = 1,
        mediaFilter: ProviderMediaFilter = ProviderMediaFilter.ALL,
        sortOption: ProviderSortOption = ProviderSortOption.POPULARITY
    ): List<MediaSummary> {
        val regional = fetchProviderPage(providerId, region, page, mediaFilter, sortOption)
        if (regional.isNotEmpty() || region.equals("US", ignoreCase = true) || page > 1) {
            return regional
        }
        return fetchProviderPage(providerId, "US", page, mediaFilter, sortOption)
    }

    private suspend fun fetchProviderPage(
        providerId: Int,
        region: String,
        page: Int,
        mediaFilter: ProviderMediaFilter,
        sortOption: ProviderSortOption
    ): List<MediaSummary> = coroutineScope {
        val movieDef = async {
            if (mediaFilter == ProviderMediaFilter.TV) return@async emptyList()
            val params = mutableMapOf(
                "page" to page.toString(),
                "with_watch_providers" to providerId.toString(),
                "watch_region" to region,
                "sort_by" to sortOption.tmdbMovieSort
            )
            if (sortOption == ProviderSortOption.TOP_RATED) {
                params["vote_count.gte"] = "50"
            }
            val json = getJson("/discover/movie", params)
            parseTmdbItems(json?.optJSONArray("results"), forcedTv = false)
        }
        val tvDef = async {
            if (mediaFilter == ProviderMediaFilter.MOVIES) return@async emptyList()
            val params = mutableMapOf(
                "page" to page.toString(),
                "with_watch_providers" to providerId.toString(),
                "watch_region" to region,
                "sort_by" to sortOption.tmdbTvSort
            )
            if (sortOption == ProviderSortOption.TOP_RATED) {
                params["vote_count.gte"] = "50"
            }
            val json = getJson("/discover/tv", params)
            parseTmdbItems(json?.optJSONArray("results"), forcedTv = true)
        }
        val m = movieDef.await()
        val t = tvDef.await()
        val interleaved = mutableListOf<MediaSummary>()
        val maxLen = maxOf(m.size, t.size)
        for (i in 0 until maxLen) {
            if (i < m.size) interleaved.add(m[i])
            if (i < t.size) interleaved.add(t[i])
        }
        interleaved.distinctBy { it.subjectId }
    }

    fun parseTmdbItems(array: JSONArray?, forcedTv: Boolean?): List<MediaSummary> {
        if (array == null) return emptyList()
        val out = mutableListOf<MediaSummary>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val mediaType = obj.optString("media_type")
            if (forcedTv == null && mediaType != "movie" && mediaType != "tv") continue
            val isTv = forcedTv ?: (mediaType == "tv")
            val id = obj.optInt("id", -1)
            if (id <= 0) continue

            val title = (if (isTv) obj.optString("name") else obj.optString("title"))
                .ifBlank { obj.optString("original_name").ifBlank { obj.optString("original_title") } }
                .trim()
            if (title.isBlank()) continue

            val posterPath = obj.optString("poster_path").takeIf { it.isNotBlank() && it != "null" }
            val backdropPath = obj.optString("backdrop_path").takeIf { it.isNotBlank() && it != "null" }
            val voteAvg = obj.optDouble("vote_average", 0.0)
            val rating = if (voteAvg > 0.1) String.format(java.util.Locale.US, "%.1f", voteAvg) else ""
            val dateStr = if (isTv) obj.optString("first_air_date") else obj.optString("release_date")
            val genreIdsArr = obj.optJSONArray("genre_ids")
            val genreMap = if (isTv) tvGenres else movieGenres
            val genres = buildList {
                if (genreIdsArr != null) {
                    for (gIdx in 0 until genreIdsArr.length()) {
                        genreMap[genreIdsArr.optInt(gIdx)]?.let { add(it) }
                    }
                }
            }.take(3).joinToString(", ")

            out.add(
                MediaSummary(
                    subjectId = "tmdb:${if (isTv) "tv" else "movie"}:$id",
                    title = title,
                    posterUrl = posterPath?.let { "$TMDB_IMG_POSTER$it" }.orEmpty(),
                    backdropUrl = backdropPath?.let { "$TMDB_IMG_BACKDROP$it" }
                        ?: posterPath?.let { "$TMDB_IMG_POSTER$it" }.orEmpty(),
                    rating = rating,
                    year = dateStr.take(4),
                    isSeries = isTv,
                    genre = genres,
                    description = obj.optString("overview").trim()
                )
            )
        }
        return out
    }
}
