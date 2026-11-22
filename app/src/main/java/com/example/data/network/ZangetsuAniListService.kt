package com.example.data.network

import com.example.data.model.AiringScheduleItem
import com.example.data.model.CastMember
import com.example.data.model.DetailResponse
import com.example.data.model.EpisodeMetadata
import com.example.data.model.EpisodesResponse
import com.example.data.model.HomeFeed
import com.example.data.model.HomeFeedSection
import com.example.data.model.HomeSectionStyle
import com.example.data.model.MediaSummary
import com.example.data.model.RelatedMediaItem
import com.example.data.model.RichMediaExtras
import com.example.data.model.SeasonInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.Locale

/**
 * Zangetsu AniList GraphQL catalogue service (ported from Spyou/Zangetsu anilist_catalogue.dart):
 * Fetches real anime hero banners, recently released airing episodes, trending, current/upcoming
 * seasons, top 10 ranked, top airing, all-time popular, top movies, most favorited, genre
 * spotlights, airing schedule, and genre discovery from https://graphql.anilist.co.
 */
object ZangetsuAniListService {

    private const val ENDPOINT = "https://graphql.anilist.co"
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val mediaFields = """
        id
        isAdult
        format
        episodes
        averageScore
        seasonYear
        genres
        synonyms
        bannerImage
        description(asHtml: false)
        nextAiringEpisode {
          episode
        }
        coverImage {
          extraLarge
          large
        }
        title {
          english
          romaji
        }
    """.trimIndent()

    private suspend fun postGraphQl(
        query: String,
        variables: JSONObject = JSONObject()
    ): JSONObject? = withContext(Dispatchers.IO) {
        runCatching {
            val payload = JSONObject()
                .put("query", query)
                .put("variables", variables)
            val req = Request.Builder()
                .url(ENDPOINT)
                .header("Accept", "application/json")
                .header("Content-Type", "application/json")
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()
            MovieBoxApiClient.okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val body = resp.body?.string().orEmpty()
                if (body.isBlank()) null else JSONObject(body).optJSONObject("data")
            }
        }.getOrNull()
    }

    private data class SeasonSpec(
        val apiEnum: String,
        val year: Int,
        val label: String
    )

    private fun resolveCurrentAndNextSeason(): Pair<SeasonSpec, SeasonSpec> {
        val cal = Calendar.getInstance()
        val year = cal.get(Calendar.YEAR)
        val month = cal.get(Calendar.MONTH) // 0..11
        return when (month) {
            in 0..2 -> SeasonSpec("WINTER", year, "Winter $year") to
                SeasonSpec("SPRING", year, "Spring $year")
            in 3..5 -> SeasonSpec("SPRING", year, "Spring $year") to
                SeasonSpec("SUMMER", year, "Summer $year")
            in 6..8 -> SeasonSpec("SUMMER", year, "Summer $year") to
                SeasonSpec("FALL", year, "Fall $year")
            else -> SeasonSpec("FALL", year, "Fall $year") to
                SeasonSpec("WINTER", year + 1, "Winter ${year + 1}")
        }
    }

    private fun parseAiringSchedulesToSummaries(array: JSONArray?): List<MediaSummary> {
        if (array == null) return emptyList()
        val out = mutableListOf<MediaSummary>()
        val seenIds = mutableSetOf<String>()
        for (i in 0 until array.length()) {
            val row = array.optJSONObject(i) ?: continue
            val mediaObj = row.optJSONObject("media") ?: continue
            if (mediaObj.optBoolean("isAdult", false)) continue
            val parsed = parseMediaObject(mediaObj) ?: continue
            if (!seenIds.add(parsed.subjectId)) continue
            val airedEp = row.optInt("episode", 0)
            val enriched = if (airedEp > 0 && (parsed.episodeCount == null || parsed.episodeCount < airedEp)) {
                parsed.copy(episodeCount = airedEp)
            } else {
                parsed
            }
            out.add(enriched)
            if (out.size >= 18) break
        }
        return out
    }

    suspend fun fetchAnimeHome(): HomeFeed = coroutineScope {
        val (currentSeason, nextSeason) = resolveCurrentAndNextSeason()
        val nowSec = (System.currentTimeMillis() / 1000L).toInt()

        val batch1Query = """
            query(${"$"}nowSec: Int) {
              recentAired: Page(page: 1, perPage: 30) {
                airingSchedules(airingAt_lesser: ${"$"}nowSec, notYetAired: false, sort: TIME_DESC) {
                  episode
                  media { $mediaFields }
                }
              }
              trending: Page(page: 1, perPage: 18) {
                media(type: ANIME, sort: TRENDING_DESC, isAdult: false) { $mediaFields }
              }
              popularSeason: Page(page: 1, perPage: 18) {
                media(type: ANIME, season: ${currentSeason.apiEnum}, seasonYear: ${currentSeason.year}, sort: POPULARITY_DESC, isAdult: false) { $mediaFields }
              }
              upcomingSeason: Page(page: 1, perPage: 18) {
                media(type: ANIME, season: ${nextSeason.apiEnum}, seasonYear: ${nextSeason.year}, sort: POPULARITY_DESC, isAdult: false) { $mediaFields }
              }
              topAiring: Page(page: 1, perPage: 18) {
                media(type: ANIME, status: RELEASING, sort: [SCORE_DESC, POPULARITY_DESC], isAdult: false) { $mediaFields }
              }
            }
        """.trimIndent()

        val batch2Query = """
            query {
              topRated: Page(page: 1, perPage: 18) {
                media(type: ANIME, sort: SCORE_DESC, isAdult: false) { $mediaFields }
              }
              allTimePopular: Page(page: 1, perPage: 18) {
                media(type: ANIME, sort: POPULARITY_DESC, isAdult: false) { $mediaFields }
              }
              topMovies: Page(page: 1, perPage: 18) {
                media(type: ANIME, format: MOVIE, sort: [POPULARITY_DESC, SCORE_DESC], isAdult: false) { $mediaFields }
              }
              mostFavorited: Page(page: 1, perPage: 18) {
                media(type: ANIME, sort: FAVOURITES_DESC, isAdult: false) { $mediaFields }
              }
              actionAnime: Page(page: 1, perPage: 16) {
                media(type: ANIME, genre: "Action", sort: [TRENDING_DESC, POPULARITY_DESC], isAdult: false) { $mediaFields }
              }
              fantasyAnime: Page(page: 1, perPage: 16) {
                media(type: ANIME, genre: "Fantasy", sort: [TRENDING_DESC, POPULARITY_DESC], isAdult: false) { $mediaFields }
              }
              romanceAnime: Page(page: 1, perPage: 16) {
                media(type: ANIME, genre: "Romance", sort: [TRENDING_DESC, POPULARITY_DESC], isAdult: false) { $mediaFields }
              }
            }
        """.trimIndent()

        val batch1Def = async { postGraphQl(batch1Query, JSONObject().put("nowSec", nowSec)) }
        val batch2Def = async { postGraphQl(batch2Query) }

        val data1 = batch1Def.await()
        val data2 = batch2Def.await()
        if (data1 == null && data2 == null) {
            return@coroutineScope HomeFeed(emptyList(), emptyList())
        }

        val recentAired = parseAiringSchedulesToSummaries(
            data1?.optJSONObject("recentAired")?.optJSONArray("airingSchedules")
        )
        val trending = parseMediaArray(data1?.optJSONObject("trending")?.optJSONArray("media"))
        val popularSeason = parseMediaArray(data1?.optJSONObject("popularSeason")?.optJSONArray("media"))
        val upcomingSeason = parseMediaArray(data1?.optJSONObject("upcomingSeason")?.optJSONArray("media"))
        val topAiring = parseMediaArray(data1?.optJSONObject("topAiring")?.optJSONArray("media"))

        val topRated = parseMediaArray(data2?.optJSONObject("topRated")?.optJSONArray("media"))
        val allTimePopular = parseMediaArray(data2?.optJSONObject("allTimePopular")?.optJSONArray("media"))
        val topMovies = parseMediaArray(data2?.optJSONObject("topMovies")?.optJSONArray("media"))
        val mostFavorited = parseMediaArray(data2?.optJSONObject("mostFavorited")?.optJSONArray("media"))
        val actionAnime = parseMediaArray(data2?.optJSONObject("actionAnime")?.optJSONArray("media"))
        val fantasyAnime = parseMediaArray(data2?.optJSONObject("fantasyAnime")?.optJSONArray("media"))
        val romanceAnime = parseMediaArray(data2?.optJSONObject("romanceAnime")?.optJSONArray("media"))

        val heroSource = trending.ifEmpty { popularSeason }.ifEmpty { allTimePopular }
        val hero = heroSource.take(6)
        val recentlyReleased = recentAired.ifEmpty { topAiring }.ifEmpty { trending }

        val sections = buildList {
            if (recentlyReleased.isNotEmpty()) {
                add(
                    HomeFeedSection(
                        title = "Recently released",
                        items = recentlyReleased
                    )
                )
            }
            if (trending.isNotEmpty()) {
                add(
                    HomeFeedSection(
                        title = "Trending Now",
                        items = trending
                    )
                )
            }
            if (popularSeason.isNotEmpty()) {
                add(
                    HomeFeedSection(
                        title = "Popular This Season",
                        items = popularSeason,
                        subtitle = currentSeason.label
                    )
                )
            }
            if (topRated.isNotEmpty()) {
                add(
                    HomeFeedSection(
                        title = "Top 10 Anime",
                        items = topRated,
                        subtitle = "Highest rated on AniList",
                        style = HomeSectionStyle.TOP_RANKED
                    )
                )
            }
            if (topAiring.isNotEmpty()) {
                add(
                    HomeFeedSection(
                        title = "Top Airing",
                        items = topAiring,
                        subtitle = "Currently broadcasting"
                    )
                )
            }
            if (upcomingSeason.isNotEmpty()) {
                add(
                    HomeFeedSection(
                        title = "Upcoming Next Season",
                        items = upcomingSeason,
                        subtitle = nextSeason.label,
                        style = HomeSectionStyle.WIDE_BACKDROP
                    )
                )
            }
            if (allTimePopular.isNotEmpty()) {
                add(
                    HomeFeedSection(
                        title = "All-Time Popular",
                        items = allTimePopular
                    )
                )
            }
            if (topMovies.isNotEmpty()) {
                add(
                    HomeFeedSection(
                        title = "Top Anime Movies",
                        items = topMovies,
                        subtitle = "Feature films",
                        style = HomeSectionStyle.WIDE_BACKDROP
                    )
                )
            }
            if (mostFavorited.isNotEmpty()) {
                add(
                    HomeFeedSection(
                        title = "Most Favorited",
                        items = mostFavorited
                    )
                )
            }
            if (actionAnime.isNotEmpty()) {
                add(
                    HomeFeedSection(
                        title = "Action Spotlight",
                        items = actionAnime,
                        genreFilter = "Action"
                    )
                )
            }
            if (fantasyAnime.isNotEmpty()) {
                add(
                    HomeFeedSection(
                        title = "Fantasy Worlds",
                        items = fantasyAnime,
                        genreFilter = "Fantasy"
                    )
                )
            }
            if (romanceAnime.isNotEmpty()) {
                add(
                    HomeFeedSection(
                        title = "Romance & Drama",
                        items = romanceAnime,
                        genreFilter = "Romance"
                    )
                )
            }
        }
        HomeFeed(heroItems = hero, sections = sections)
    }

    suspend fun fetchAiringSchedule(): List<AiringScheduleItem> {
        val nowSec = System.currentTimeMillis() / 1000L
        val query = """
            query(${"$"}greater: Int) {
              Page(page: 1, perPage: 24) {
                airingSchedules(airingAt_greater: ${"$"}greater, sort: TIME) {
                  episode
                  airingAt
                  media { $mediaFields }
                }
              }
            }
        """.trimIndent()
        val vars = JSONObject().put("greater", nowSec.toInt())
        val data = postGraphQl(query, vars) ?: return emptyList()
        val arr = data.optJSONObject("Page")?.optJSONArray("airingSchedules") ?: return emptyList()
        val out = mutableListOf<AiringScheduleItem>()
        for (i in 0 until arr.length()) {
            val row = arr.optJSONObject(i) ?: continue
            val mediaObj = row.optJSONObject("media") ?: continue
            val summary = parseMediaObject(mediaObj) ?: continue
            out.add(
                AiringScheduleItem(
                    media = summary,
                    episode = row.optInt("episode", 1),
                    airingAtEpochSec = row.optLong("airingAt", nowSec)
                )
            )
        }
        return out.distinctBy { "${it.media.subjectId}_${it.episode}" }
    }

    val ANIME_GENRES: List<String> = listOf(
        "Action",
        "Adventure",
        "Comedy",
        "Drama",
        "Ecchi",
        "Fantasy",
        "Horror",
        "Mahou Shoujo",
        "Mecha",
        "Music",
        "Mystery",
        "Psychological",
        "Romance",
        "Sci-Fi",
        "Slice of Life",
        "Sports",
        "Supernatural",
        "Thriller"
    )

    /**
     * Fetches unique widescreen anime banner images for all 18 AniList genres in a single
     * aliased GraphQL query so the Genres screen loads fast without rate-limit hits.
     */
    suspend fun fetchGenreBackdrops(genres: List<String> = ANIME_GENRES): Map<String, String> {
        if (genres.isEmpty()) return emptyMap()
        val aliases = genres.mapIndexed { idx, genre ->
            val escaped = genre.replace("\\", "\\\\").replace("\"", "\\\"")
            """
              g$idx: Page(page: 1, perPage: 8) {
                media(type: ANIME, genre: "$escaped", sort: POPULARITY_DESC, isAdult: false) {
                  bannerImage
                  coverImage {
                    extraLarge
                    large
                  }
                }
              }
            """.trimIndent()
        }.joinToString("\n")
        val query = "query {\n$aliases\n}"
        val data = postGraphQl(query, JSONObject()) ?: return emptyMap()

        val result = linkedMapOf<String, String>()
        val usedUrls = mutableSetOf<String>()

        genres.forEachIndexed { idx, genre ->
            val arr = data.optJSONObject("g$idx")?.optJSONArray("media") ?: return@forEachIndexed
            var chosen: String? = null
            // First pass: prefer unique widescreen bannerImage
            for (i in 0 until arr.length()) {
                val m = arr.optJSONObject(i) ?: continue
                val banner = m.optString("bannerImage").takeIf { it.isNotBlank() && it != "null" }
                if (banner != null && banner !in usedUrls) {
                    chosen = banner
                    break
                }
            }
            // Second pass: allow unique extraLarge/large coverImage if no unique bannerImage found
            if (chosen == null) {
                for (i in 0 until arr.length()) {
                    val m = arr.optJSONObject(i) ?: continue
                    val coverObj = m.optJSONObject("coverImage")
                    val cover = coverObj?.optString("extraLarge")?.takeIf { it.isNotBlank() && it != "null" }
                        ?: coverObj?.optString("large")?.takeIf { it.isNotBlank() && it != "null" }
                    if (cover != null && cover !in usedUrls) {
                        chosen = cover
                        break
                    }
                }
            }
            // Final fallback: any banner or cover from the top entry
            if (chosen == null && arr.length() > 0) {
                val first = arr.optJSONObject(0)
                chosen = first?.optString("bannerImage")?.takeIf { it.isNotBlank() && it != "null" }
                    ?: first?.optJSONObject("coverImage")?.optString("extraLarge")?.takeIf { it.isNotBlank() && it != "null" }
            }
            if (!chosen.isNullOrBlank()) {
                usedUrls.add(chosen)
                result[genre] = chosen
            }
        }
        return result
    }

    suspend fun fetchAnimeByGenre(genre: String, page: Int = 1): List<MediaSummary> {
        val query = """
            query(${"$"}genre: String, ${"$"}page: Int) {
              Page(page: ${"$"}page, perPage: 24) {
                media(type: ANIME, genre: ${"$"}genre, sort: POPULARITY_DESC, isAdult: false) {
                  $mediaFields
                }
              }
            }
        """.trimIndent()
        val vars = JSONObject()
            .put("genre", genre)
            .put("page", page.coerceAtLeast(1))
        val data = postGraphQl(query, vars) ?: return emptyList()
        return parseMediaArray(data.optJSONObject("Page")?.optJSONArray("media"))
    }

    private val relationFields = """
        relations {
          edges {
            relationType(version: 2)
            node {
              id
              type
              format
              status
              episodes
              seasonYear
              startDate {
                year
                month
                day
              }
              nextAiringEpisode {
                episode
              }
              title {
                english
                romaji
              }
            }
          }
        }
    """.trimIndent()

    suspend fun fetchAnimeDetail(anilistId: Int): DetailResponse? {
        val query = """
            query(${"$"}id: Int) {
              Media(id: ${"$"}id, type: ANIME) {
                $mediaFields
                countryOfOrigin
                duration
                startDate {
                  year
                  month
                  day
                }
                $relationFields
              }
            }
        """.trimIndent()
        val data = postGraphQl(query, JSONObject().put("id", anilistId)) ?: return null
        val obj = data.optJSONObject("Media") ?: return null
        val summary = parseMediaObject(obj) ?: return null
        val durationMin = obj.optInt("duration", 0)
        val isMovie = !summary.isSeries
        val seasons = if (isMovie) emptyList() else buildFranchiseSeasons(obj, summary.episodeCount)
        return DetailResponse(
            subjectId = summary.subjectId,
            title = summary.title,
            subjectType = if (isMovie) 1 else 2,
            type = if (isMovie) "Movie" else "Series",
            description = summary.description,
            releaseDate = summary.year,
            duration = if (durationMin > 0) (durationMin * 60).toString() else "",
            imdbRating = summary.rating,
            genre = summary.genre,
            country = obj.optString("countryOfOrigin").takeUnless { it == "null" }.orEmpty(),
            cover = summary.backdropUrl.ifBlank { summary.posterUrl },
            seasons = seasons.ifEmpty { null }
        )
    }

    suspend fun fetchAnimeEpisodes(anilistId: Int): EpisodesResponse? {
        val query = """
            query(${"$"}id: Int) {
              Media(id: ${"$"}id, type: ANIME) {
                id
                format
                status
                episodes
                seasonYear
                startDate {
                  year
                  month
                  day
                }
                nextAiringEpisode {
                  episode
                }
                title {
                  english
                  romaji
                }
                $relationFields
              }
            }
        """.trimIndent()
        val data = postGraphQl(query, JSONObject().put("id", anilistId)) ?: return null
        val obj = data.optJSONObject("Media") ?: return null
        val format = obj.optString("format").uppercase(Locale.US)
        val rawEpCount = extractEpisodeCount(obj)
        if (format == "MOVIE" && (rawEpCount == null || rawEpCount <= 1)) {
            return EpisodesResponse("anilist:$anilistId", emptyList())
        }
        val seasons = buildFranchiseSeasons(obj, rawEpCount)
        return EpisodesResponse(
            subjectId = "anilist:$anilistId",
            seasons = seasons
        )
    }

    /**
     * Searches AniList by anime title and builds its multi-season franchise list (Season 1, Season 2, Season 3...)
     * when an anime is opened via MovieBox (where all episodes are flattened into 1 Season).
     */
    suspend fun searchAnimeSeasonsByTitle(title: String): List<SeasonInfo> {
        val cleanTitle = title
            .replace(Regex("""(?i)\s*(?:season|part|cour|stage)\s*\d+.*$"""), "")
            .replace(Regex("""(?i)\s*\d+(?:st|nd|rd|th)\s+season.*$"""), "")
            .replace(Regex("""(?i)\s*\[.*?\]|\s*\(.*?\)"""), "")
            .trim()
        if (cleanTitle.length < 2) return emptyList()

        val query = """
            query(${"$"}search: String) {
              Media(search: ${"$"}search, type: ANIME, format_in: [TV, TV_SHORT, ONA], isAdult: false) {
                id
                format
                status
                episodes
                seasonYear
                startDate {
                  year
                  month
                  day
                }
                nextAiringEpisode {
                  episode
                }
                title {
                  english
                  romaji
                }
                $relationFields
              }
            }
        """.trimIndent()
        val data = postGraphQl(query, JSONObject().put("search", cleanTitle)) ?: return emptyList()
        val media = data.optJSONObject("Media") ?: return emptyList()
        return buildFranchiseSeasons(media, extractEpisodeCount(media))
    }

    /**
     * Fetches rich Zangetsu anime details from AniList GraphQL:
     * status (Ongoing/Finished), main studios (Creators: MAPPA), characters + Japanese VAs (Starring/Cast),
     * related anime (Prequel/Sequel/Side Story/Recommendations), siteUrl, and streamingEpisode thumbnails.
     */
    suspend fun fetchAniListRichExtras(
        anilistId: Int? = null,
        titleQuery: String? = null
    ): RichMediaExtras? {
        val cleanTitle = titleQuery
            ?.replace(Regex("""(?i)\s*(?:season|part|cour|stage)\s*\d+.*$"""), "")
            ?.replace(Regex("""(?i)\s*\d+(?:st|nd|rd|th)\s+season.*$"""), "")
            ?.replace(Regex("""(?i)\s*\[.*?\]|\s*\(.*?\)"""), "")
            ?.trim()
        if (anilistId == null && (cleanTitle.isNullOrBlank() || cleanTitle.length < 2)) return null

        val richFields = """
            id
            siteUrl
            format
            status
            season
            seasonYear
            source
            popularity
            bannerImage
            title {
              english
              romaji
              native
            }
            studios(isMain: true) {
              nodes {
                name
              }
            }
            characters(sort: [ROLE, RELEVANCE, ID], perPage: 16) {
              edges {
                role
                node {
                  id
                  name {
                    full
                  }
                  image {
                    large
                    medium
                  }
                }
                voiceActors(language: JAPANESE, sort: [RELEVANCE, ID]) {
                  name {
                    full
                  }
                  image {
                    medium
                  }
                }
              }
            }
            relations {
              edges {
                relationType(version: 2)
                node {
                  id
                  type
                  format
                  seasonYear
                  averageScore
                  coverImage {
                    large
                  }
                  title {
                    english
                    romaji
                  }
                }
              }
            }
            recommendations(sort: RATING_DESC, perPage: 8) {
              nodes {
                mediaRecommendation {
                  id
                  type
                  format
                  seasonYear
                  averageScore
                  coverImage {
                    large
                  }
                  title {
                    english
                    romaji
                  }
                }
              }
            }
            streamingEpisodes {
              title
              thumbnail
            }
        """.trimIndent()

        val (query, vars) = if (anilistId != null && anilistId > 0) {
            """
                query(${"$"}id: Int) {
                  Media(id: ${"$"}id, type: ANIME) {
                    $richFields
                  }
                }
            """.trimIndent() to JSONObject().put("id", anilistId)
        } else {
            """
                query(${"$"}search: String) {
                  Media(search: ${"$"}search, type: ANIME, isAdult: false) {
                    $richFields
                  }
                }
            """.trimIndent() to JSONObject().put("search", cleanTitle)
        }

        val data = postGraphQl(query, vars) ?: return null
        val obj = data.optJSONObject("Media") ?: return null
        val resolvedId = obj.optInt("id", -1).takeIf { it > 0 } ?: return null

        val rawStatus = obj.optString("status").uppercase(Locale.US)
        val statusLabel = when (rawStatus) {
            "RELEASING" -> "Ongoing"
            "FINISHED" -> "Finished"
            "NOT_YET_RELEASED" -> "Upcoming"
            "HIATUS" -> "Hiatus"
            "CANCELLED" -> "Cancelled"
            else -> ""
        }

        val studios = buildList {
            val nodes = obj.optJSONObject("studios")?.optJSONArray("nodes")
            if (nodes != null) {
                for (i in 0 until nodes.length()) {
                    nodes.optJSONObject(i)?.optString("name")?.takeIf { it.isNotBlank() && it != "null" }?.let { add(it) }
                }
            }
        }.distinct()

        val cast = buildList {
            val edges = obj.optJSONObject("characters")?.optJSONArray("edges")
            if (edges != null) {
                for (i in 0 until edges.length()) {
                    val edge = edges.optJSONObject(i) ?: continue
                    val node = edge.optJSONObject("node") ?: continue
                    val charId = node.optInt("id", i).toString()
                    val charName = node.optJSONObject("name")?.optString("full")?.trim().orEmpty()
                    if (charName.isBlank()) continue
                    val imgObj = node.optJSONObject("image")
                    val charImg = imgObj?.optString("large")?.takeIf { it.isNotBlank() && it != "null" }
                        ?: imgObj?.optString("medium")?.takeIf { it.isNotBlank() && it != "null" }.orEmpty()
                    val rawRole = edge.optString("role").uppercase(Locale.US)
                    val roleLabel = when (rawRole) {
                        "MAIN" -> "Main"
                        "SUPPORTING" -> "Supporting"
                        "BACKGROUND" -> "Background"
                        else -> rawRole.lowercase(Locale.US).replaceFirstChar { it.uppercase() }
                    }
                    val vaArr = edge.optJSONArray("voiceActors")
                    val firstVa = vaArr?.optJSONObject(0)
                    val vaName = firstVa?.optJSONObject("name")?.optString("full")
                        ?.takeIf { it.isNotBlank() && it != "null" }
                    val vaImg = firstVa?.optJSONObject("image")?.optString("medium")
                        ?.takeIf { it.isNotBlank() && it != "null" }

                    add(
                        CastMember(
                            id = "ani_$charId",
                            name = charName,
                            role = roleLabel,
                            imageUrl = charImg,
                            voiceActorName = vaName,
                            voiceActorImageUrl = vaImg
                        )
                    )
                }
            }
        }

        val relations = buildList {
            val relEdges = obj.optJSONObject("relations")?.optJSONArray("edges")
            if (relEdges != null) {
                for (i in 0 until relEdges.length()) {
                    val edge = relEdges.optJSONObject(i) ?: continue
                    val node = edge.optJSONObject("node") ?: continue
                    if (!node.optString("type").equals("ANIME", ignoreCase = true)) continue
                    val relId = node.optInt("id", -1).takeIf { it > 0 } ?: continue
                    val tObj = node.optJSONObject("title")
                    val relTitle = tObj?.optString("english")?.takeUnless { it.isBlank() || it == "null" }
                        ?: tObj?.optString("romaji")?.takeUnless { it.isBlank() || it == "null" }
                        ?: continue
                    val relType = edge.optString("relationType")
                        .replace("_", " ")
                        .lowercase(Locale.US)
                        .split(" ")
                        .joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }
                    val fmt = node.optString("format").replace("_", " ")
                    val yr = node.optInt("seasonYear", 0).takeIf { it > 0 }?.toString().orEmpty()
                    val score = node.optInt("averageScore", 0)
                    val rating = if (score > 0) String.format(Locale.US, "%.1f", score / 10.0) else ""
                    val poster = node.optJSONObject("coverImage")?.optString("large")
                        ?.takeIf { it.isNotBlank() && it != "null" }.orEmpty()
                    add(
                        RelatedMediaItem(
                            subjectId = "anilist:$relId",
                            title = relTitle,
                            posterUrl = poster,
                            relationLabel = relType.ifBlank { "Related" },
                            format = fmt,
                            year = yr,
                            rating = rating,
                            isSeries = !fmt.equals("MOVIE", ignoreCase = true)
                        )
                    )
                }
            }
            val recNodes = obj.optJSONObject("recommendations")?.optJSONArray("nodes")
            if (recNodes != null) {
                for (i in 0 until recNodes.length()) {
                    val node = recNodes.optJSONObject(i)?.optJSONObject("mediaRecommendation") ?: continue
                    val recId = node.optInt("id", -1).takeIf { it > 0 } ?: continue
                    val sid = "anilist:$recId"
                    if (any { it.subjectId == sid }) continue
                    val tObj = node.optJSONObject("title")
                    val recTitle = tObj?.optString("english")?.takeUnless { it.isBlank() || it == "null" }
                        ?: tObj?.optString("romaji")?.takeUnless { it.isBlank() || it == "null" }
                        ?: continue
                    val fmt = node.optString("format").replace("_", " ")
                    val yr = node.optInt("seasonYear", 0).takeIf { it > 0 }?.toString().orEmpty()
                    val score = node.optInt("averageScore", 0)
                    val rating = if (score > 0) String.format(Locale.US, "%.1f", score / 10.0) else ""
                    val poster = node.optJSONObject("coverImage")?.optString("large")
                        ?.takeIf { it.isNotBlank() && it != "null" }.orEmpty()
                    add(
                        RelatedMediaItem(
                            subjectId = sid,
                            title = recTitle,
                            posterUrl = poster,
                            relationLabel = "Recommended",
                            format = fmt,
                            year = yr,
                            rating = rating,
                            isSeries = !fmt.equals("MOVIE", ignoreCase = true)
                        )
                    )
                }
            }
        }

        val streamingEpMap = linkedMapOf<Int, EpisodeMetadata>()
        val streamEps = obj.optJSONArray("streamingEpisodes")
        if (streamEps != null) {
            val epRegex = Regex("""(?i)Episode\s+(\d+)\s*[-–:]?\s*(.*)""")
            for (i in 0 until streamEps.length()) {
                val seObj = streamEps.optJSONObject(i) ?: continue
                val rawTitle = seObj.optString("title").takeUnless { it == "null" }.orEmpty().trim()
                val thumb = seObj.optString("thumbnail").takeIf { it.isNotBlank() && it != "null" }
                val match = epRegex.find(rawTitle)
                val epNum = match?.groupValues?.getOrNull(1)?.toIntOrNull() ?: (i + 1)
                val cleanEpTitle = match?.groupValues?.getOrNull(2)?.trim()?.ifBlank { rawTitle } ?: rawTitle
                streamingEpMap[epNum] = EpisodeMetadata(
                    season = 1,
                    episode = epNum,
                    title = cleanEpTitle,
                    thumbnailUrl = thumb
                )
            }
        }

        val titleObj = obj.optJSONObject("title")
        val seasonStr = obj.optString("season").takeUnless { it.isBlank() || it == "null" }
            ?.lowercase(Locale.US)?.replaceFirstChar { it.uppercase() }.orEmpty()
        val yearInt = obj.optInt("seasonYear", 0)
        val seasonAirLabel = listOfNotNull(
            seasonStr.takeIf { it.isNotBlank() },
            yearInt.takeIf { it > 0 }?.toString()
        ).joinToString(" ")

        val sourceLabel = obj.optString("source").takeUnless { it.isBlank() || it == "null" }
            ?.replace("_", " ")
            ?.lowercase(Locale.US)
            ?.split(" ")
            ?.joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }
            .orEmpty()

        return RichMediaExtras(
            status = statusLabel,
            creators = studios,
            cast = cast,
            relations = relations,
            externalWebUrl = obj.optString("siteUrl").takeIf { it.isNotBlank() && it != "null" }
                ?: "https://anilist.co/anime/$resolvedId",
            formatLabel = obj.optString("format").takeUnless { it == "null" }?.replace("_", " ").orEmpty(),
            nativeTitle = titleObj?.optString("native")?.takeUnless { it == "null" }.orEmpty(),
            romajiTitle = titleObj?.optString("romaji")?.takeUnless { it == "null" }.orEmpty(),
            seasonAirLabel = seasonAirLabel,
            sourceMaterial = sourceLabel,
            popularity = obj.optInt("popularity", 0),
            anilistId = resolvedId,
            bannerUrl = obj.optString("bannerImage").takeIf { it.isNotBlank() && it != "null" },
            streamingEpisodeThumbnails = streamingEpMap
        )
    }

    /**
     * Fetches AniList streamingEpisodes (thumbnails & titles) for a specific season's AniList ID.
     * Used as a fallback when TMDB lacks stills or season entries for Season 2+.
     */
    suspend fun fetchStreamingEpisodesById(
        anilistId: Int,
        seasonNumber: Int
    ): Map<Int, EpisodeMetadata> {
        if (anilistId <= 0) return emptyMap()
        val query = """
            query(${"$"}id: Int) {
              Media(id: ${"$"}id, type: ANIME) {
                duration
                streamingEpisodes {
                  title
                  thumbnail
                }
              }
            }
        """.trimIndent()
        val data = postGraphQl(query, JSONObject().put("id", anilistId)) ?: return emptyMap()
        val media = data.optJSONObject("Media") ?: return emptyMap()
        val defaultDuration = media.optInt("duration", 0).takeIf { it > 0 }
        val streamEps = media.optJSONArray("streamingEpisodes") ?: return emptyMap()
        val out = linkedMapOf<Int, EpisodeMetadata>()
        val epRegex = Regex("""(?i)Episode\s+(\d+)\s*[-–:]?\s*(.*)""")
        for (i in 0 until streamEps.length()) {
            val seObj = streamEps.optJSONObject(i) ?: continue
            val rawTitle = seObj.optString("title").takeUnless { it == "null" }.orEmpty().trim()
            val thumb = seObj.optString("thumbnail").takeIf { it.isNotBlank() && it != "null" }
            val match = epRegex.find(rawTitle)
            val parsedEp = match?.groupValues?.getOrNull(1)?.toIntOrNull()
            // Some sequels number streamingEpisodes sequentially starting at 1, others use absolute numbers
            val epNum = if (parsedEp != null && parsedEp in 1..streamEps.length() + 4) parsedEp else (i + 1)
            val cleanEpTitle = match?.groupValues?.getOrNull(2)?.trim()?.ifBlank { rawTitle } ?: rawTitle
            out[epNum] = EpisodeMetadata(
                season = seasonNumber,
                episode = epNum,
                title = cleanEpTitle,
                thumbnailUrl = thumb,
                runtimeMin = defaultDuration
            )
        }
        return out
    }

    private data class AnimeSeasonNode(
        val id: Int,
        val title: String,
        val episodeCount: Int,
        val sortKey: Long
    )

    private suspend fun buildFranchiseSeasons(rootMedia: JSONObject, fallbackEpCount: Int?): List<SeasonInfo> {
        val rootId = rootMedia.optInt("id", -1)
        if (rootId <= 0) {
            return listOf(SeasonInfo(season = 1, episodeCount = (fallbackEpCount ?: 12).coerceAtLeast(1)))
        }

        val visited = linkedMapOf<Int, AnimeSeasonNode>()

        fun addNodeIfTvSeason(nodeObj: JSONObject): Pair<Int, List<Int>>? {
            val id = nodeObj.optInt("id", -1)
            if (id <= 0) return null
            val type = nodeObj.optString("type", "ANIME").uppercase(Locale.US)
            if (type.isNotBlank() && type != "ANIME") return null
            val fmt = nodeObj.optString("format").uppercase(Locale.US)
            // Keep TV, TV_SHORT, ONA or not-yet-aired sequel entries (where format may be TV or blank)
            if (fmt in listOf("MOVIE", "SPECIAL", "OVA", "MUSIC", "MANGA", "NOVEL", "ONE_SHOT")) {
                return null
            }

            val titleObj = nodeObj.optJSONObject("title")
            val en = titleObj?.optString("english").orEmpty().takeUnless { it == "null" }.orEmpty().trim()
            val ro = titleObj?.optString("romaji").orEmpty().takeUnless { it == "null" }.orEmpty().trim()
            val nodeTitle = en.ifBlank { ro }.ifBlank { "Season" }

            val epCount = (extractEpisodeCount(nodeObj) ?: if (id == rootId) fallbackEpCount else null)
                ?.takeIf { it > 0 } ?: 12

            val startObj = nodeObj.optJSONObject("startDate")
            val y = startObj?.optInt("year", 0)?.takeIf { it > 0 }
                ?: nodeObj.optInt("seasonYear", 0).takeIf { it > 0 }
                ?: 9999
            val m = startObj?.optInt("month", 0)?.takeIf { it > 0 } ?: 12
            val d = startObj?.optInt("day", 0)?.takeIf { it > 0 } ?: 31
            val sortKey = y.toLong() * 10000L + m.toLong() * 100L + d.toLong()

            visited.putIfAbsent(
                id,
                AnimeSeasonNode(
                    id = id,
                    title = nodeTitle,
                    episodeCount = epCount,
                    sortKey = sortKey
                )
            )

            val neighborIds = mutableListOf<Int>()
            val edges = nodeObj.optJSONObject("relations")?.optJSONArray("edges")
            if (edges != null) {
                for (i in 0 until edges.length()) {
                    val edge = edges.optJSONObject(i) ?: continue
                    val relType = edge.optString("relationType").uppercase(Locale.US)
                    if (relType == "PREQUEL" || relType == "SEQUEL") {
                        val target = edge.optJSONObject("node") ?: continue
                        val targetFmt = target.optString("format").uppercase(Locale.US)
                        val targetType = target.optString("type", "ANIME").uppercase(Locale.US)
                        if (targetType == "ANIME" && targetFmt !in listOf("MOVIE", "SPECIAL", "OVA", "MUSIC")) {
                            addNodeIfTvSeason(target)
                            val tid = target.optInt("id", -1)
                            if (tid > 0) neighborIds.add(tid)
                        }
                    }
                }
            }
            return id to neighborIds
        }

        val initial = addNodeIfTvSeason(rootMedia)
        val queue = ArrayDeque<Int>()
        initial?.second?.forEach { queue.add(it) }
        val expanded = mutableSetOf(rootId)

        // Follow up to 4 hops of PREQUEL/SEQUEL edges so Season 1 -> Season 2 -> Season 3 -> Season 4 are all discovered
        var hops = 0
        while (queue.isNotEmpty() && hops < 4) {
            val nextId = queue.removeFirst()
            if (!expanded.add(nextId)) continue
            hops++
            val relQuery = """
                query(${"$"}id: Int) {
                  Media(id: ${"$"}id, type: ANIME) {
                    id
                    type
                    format
                    status
                    episodes
                    seasonYear
                    startDate {
                      year
                      month
                      day
                    }
                    nextAiringEpisode {
                      episode
                    }
                    title {
                      english
                      romaji
                    }
                    $relationFields
                  }
                }
            """.trimIndent()
            val relData = postGraphQl(relQuery, JSONObject().put("id", nextId))
            val relMedia = relData?.optJSONObject("Media") ?: continue
            val parsed = addNodeIfTvSeason(relMedia)
            parsed?.second?.forEach { cand ->
                if (cand !in expanded) queue.add(cand)
            }
        }

        val sortedNodes = visited.values.sortedWith(compareBy<AnimeSeasonNode> { it.sortKey }.thenBy { it.id })
        if (sortedNodes.isEmpty()) {
            return listOf(SeasonInfo(season = 1, episodeCount = (fallbackEpCount ?: 12).coerceAtLeast(1)))
        }
        return sortedNodes.mapIndexed { index, node ->
            SeasonInfo(
                season = index + 1,
                episodeCount = node.episodeCount,
                seasonName = node.title,
                subjectId = "anilist:${node.id}"
            )
        }
    }

    private fun extractEpisodeCount(obj: JSONObject): Int? {
        val direct = obj.optInt("episodes", 0)
        if (direct > 0) return direct
        val nextEp = obj.optJSONObject("nextAiringEpisode")?.optInt("episode", 0) ?: 0
        if (nextEp > 1) return nextEp - 1
        if (nextEp == 1) return 1
        return null
    }

    fun parseMediaArray(array: JSONArray?): List<MediaSummary> {
        if (array == null) return emptyList()
        val out = mutableListOf<MediaSummary>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            parseMediaObject(obj)?.let { out.add(it) }
        }
        return out
    }

    private fun parseMediaObject(obj: JSONObject): MediaSummary? {
        val id = obj.optInt("id", -1)
        if (id <= 0) return null
        val titleObj = obj.optJSONObject("title")
        val english = titleObj?.optString("english").orEmpty().takeUnless { it == "null" }.orEmpty().trim()
        val romaji = titleObj?.optString("romaji").orEmpty().takeUnless { it == "null" }.orEmpty().trim()
        val title = english.ifBlank { romaji }
        if (title.isBlank()) return null

        val coverObj = obj.optJSONObject("coverImage")
        val posterUrl = coverObj?.optString("extraLarge").orEmpty()
            .takeUnless { it.isBlank() || it == "null" }
            ?: coverObj?.optString("large").orEmpty()
                .takeUnless { it.isBlank() || it == "null" }
                .orEmpty()
        val bannerUrl = obj.optString("bannerImage")
            .takeUnless { it.isBlank() || it == "null" }
            ?: posterUrl

        val avgScore = obj.optInt("averageScore", 0)
        val rating = if (avgScore > 0) String.format(Locale.US, "%.1f", avgScore / 10.0) else ""
        val yearInt = obj.optInt("seasonYear", 0)
        val epCount = extractEpisodeCount(obj)
        val format = obj.optString("format").uppercase(Locale.US)
        val isMovie = format == "MOVIE" && (epCount == null || epCount <= 1)

        val genresArr = obj.optJSONArray("genres")
        val genres = buildList {
            if (genresArr != null) {
                for (g in 0 until genresArr.length()) {
                    val name = genresArr.optString(g).trim()
                    if (name.isNotBlank() && name != "null") add(name)
                }
            }
        }.take(3).joinToString(", ")

        val synArr = obj.optJSONArray("synonyms")
        val firstSynonym = if (synArr != null) {
            (0 until synArr.length())
                .map { synArr.optString(it).trim() }
                .firstOrNull { it.isNotBlank() && it != "null" && !it.equals(title, ignoreCase = true) && it.any { ch -> ch in 'a'..'z' || ch in 'A'..'Z' } }
        } else null

        val cleanDesc = obj.optString("description")
            .takeUnless { it == "null" }
            .orEmpty()
            .replace(Regex("<[^>]+>"), "")
            .trim()

        return MediaSummary(
            subjectId = "anilist:$id",
            title = title,
            posterUrl = posterUrl,
            backdropUrl = bannerUrl,
            rating = rating,
            year = if (yearInt > 0) yearInt.toString() else "",
            isSeries = !isMovie,
            genre = genres,
            description = cleanDesc,
            episodeCount = epCount,
            alternateTitle = romaji.takeIf { it.isNotBlank() && !it.equals(title, ignoreCase = true) } ?: firstSynonym
        )
    }
}
