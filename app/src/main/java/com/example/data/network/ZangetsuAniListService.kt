package com.example.data.network

import com.example.data.model.AiringScheduleItem
import com.example.data.model.DetailResponse
import com.example.data.model.EpisodesResponse
import com.example.data.model.HomeFeed
import com.example.data.model.HomeFeedSection
import com.example.data.model.MediaSummary
import com.example.data.model.SeasonInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/**
 * Zangetsu AniList GraphQL catalogue service (ported from Spyou/Zangetsu anilist_catalogue.dart):
 * Fetches real anime hero banners, recently released anime, trending, popular, top rated,
 * airing schedule, and genre discovery from https://graphql.anilist.co.
 */
object ZangetsuAniListService {

    private const val ENDPOINT = "https://graphql.anilist.co"
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val mediaFields = """
        id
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

    suspend fun fetchAnimeHome(): HomeFeed {
        val query = """
            query {
              hero: Page(page: 1, perPage: 6) {
                media(type: ANIME, sort: TRENDING_DESC, isAdult: false) { $mediaFields }
              }
              recent: Page(page: 1, perPage: 16) {
                media(type: ANIME, status_in: [RELEASING, FINISHED], sort: [START_DATE_DESC, TRENDING_DESC], isAdult: false) { $mediaFields }
              }
              trending: Page(page: 1, perPage: 16) {
                media(type: ANIME, sort: TRENDING_DESC, isAdult: false) { $mediaFields }
              }
              popular: Page(page: 1, perPage: 16) {
                media(type: ANIME, sort: POPULARITY_DESC, isAdult: false) { $mediaFields }
              }
              topRated: Page(page: 1, perPage: 16) {
                media(type: ANIME, sort: SCORE_DESC, isAdult: false) { $mediaFields }
              }
            }
        """.trimIndent()

        val data = postGraphQl(query) ?: return HomeFeed(emptyList(), emptyList())
        val hero = parseMediaArray(data.optJSONObject("hero")?.optJSONArray("media"))
        val recent = parseMediaArray(data.optJSONObject("recent")?.optJSONArray("media"))
        val trending = parseMediaArray(data.optJSONObject("trending")?.optJSONArray("media"))
        val popular = parseMediaArray(data.optJSONObject("popular")?.optJSONArray("media"))
        val topRated = parseMediaArray(data.optJSONObject("topRated")?.optJSONArray("media"))

        val sections = buildList {
            if (recent.isNotEmpty()) add(HomeFeedSection("Recently released", recent))
            if (trending.isNotEmpty()) add(HomeFeedSection("Trending Anime", trending))
            if (popular.isNotEmpty()) add(HomeFeedSection("Popular Anime", popular))
            if (topRated.isNotEmpty()) add(HomeFeedSection("Top Rated", topRated))
        }
        return HomeFeed(heroItems = hero, sections = sections)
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

    suspend fun fetchAnimeByGenre(genre: String): List<MediaSummary> {
        val query = """
            query(${"$"}genre: String) {
              Page(page: 1, perPage: 24) {
                media(type: ANIME, genre: ${"$"}genre, sort: POPULARITY_DESC, isAdult: false) {
                  $mediaFields
                }
              }
            }
        """.trimIndent()
        val vars = JSONObject().put("genre", genre)
        val data = postGraphQl(query, vars) ?: return emptyList()
        return parseMediaArray(data.optJSONObject("Page")?.optJSONArray("media"))
    }

    suspend fun fetchAnimeDetail(anilistId: Int): DetailResponse? {
        val query = """
            query(${"$"}id: Int) {
              Media(id: ${"$"}id, type: ANIME) {
                $mediaFields
                countryOfOrigin
                duration
              }
            }
        """.trimIndent()
        val data = postGraphQl(query, JSONObject().put("id", anilistId)) ?: return null
        val obj = data.optJSONObject("Media") ?: return null
        val summary = parseMediaObject(obj) ?: return null
        val durationMin = obj.optInt("duration", 0)
        val isMovie = !summary.isSeries
        return DetailResponse(
            subjectId = summary.subjectId,
            title = summary.title,
            subjectType = if (isMovie) 1 else 2,
            type = if (isMovie) "Movie" else "Anime",
            description = summary.description,
            releaseDate = summary.year,
            duration = if (durationMin > 0) (durationMin * 60).toString() else "",
            imdbRating = summary.rating,
            genre = summary.genre,
            country = obj.optString("countryOfOrigin").takeUnless { it == "null" }.orEmpty(),
            cover = summary.backdropUrl.ifBlank { summary.posterUrl }
        )
    }

    suspend fun fetchAnimeEpisodes(anilistId: Int): EpisodesResponse? {
        val query = """
            query(${"$"}id: Int) {
              Media(id: ${"$"}id, type: ANIME) {
                id
                format
                episodes
                nextAiringEpisode {
                  episode
                }
              }
            }
        """.trimIndent()
        val data = postGraphQl(query, JSONObject().put("id", anilistId)) ?: return null
        val obj = data.optJSONObject("Media") ?: return null
        val epCount = extractEpisodeCount(obj) ?: return EpisodesResponse("anilist:$anilistId", emptyList())
        return EpisodesResponse(
            subjectId = "anilist:$anilistId",
            seasons = listOf(SeasonInfo(season = 1, episodeCount = epCount))
        )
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
