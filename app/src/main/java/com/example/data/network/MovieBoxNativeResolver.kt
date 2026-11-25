package com.example.data.network

import android.content.Context
import android.util.Base64
import com.example.data.model.CaptionTrack
import com.example.data.model.DetailResponse
import com.example.data.model.DiagnosticResult
import com.example.data.model.DiagnosticsResponse
import com.example.data.model.DubOption
import com.example.data.model.EpisodesResponse
import com.example.data.model.HealthResponse
import com.example.data.model.HomeFeed
import com.example.data.model.HomeFeedSection
import com.example.data.model.LanguageCatalogCategory
import com.example.data.model.LanguageCatalogSort
import com.example.data.model.MediaSummary
import com.example.data.model.NormalizedStreamSource
import com.example.data.model.SeasonInfo
import com.example.data.model.SeasonResolution
import com.example.data.model.StreamSource
import com.example.data.model.VlcSourcesResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Native MovieBox resolver modeled directly after Anime-'s LocalMovieBoxServer.kt:
 * Queries api.inmoviebox.com using signed mobile BFF headers (visitor-login, subject-api/get
 * resourceDetectors -> CloudFront macdn.hakunaymatata.com, play-info/v2 with urlprefix= bypass,
 * UGC collection/video download-list -> bcdn.hakunaymatata.com, and /sniff/config).
 */
class MovieBoxNativeResolver(context: Context) {

    private val appContext = context.applicationContext
    private val prefs by lazy {
        appContext.getSharedPreferences("moviebox_native_prefs", Context.MODE_PRIVATE)
    }

    @Volatile
    private var cachedGuestToken: String? = null

    suspend fun resolveStreams(
        subjectId: String,
        season: Int,
        episode: Int,
        absoluteEpisode: Int? = null
    ): List<StreamSource> = withContext(Dispatchers.IO) {
        if (subjectId.isBlank()) return@withContext emptyList()
        val isSeries = season > 0 || episode > 0
        val targetSe = if (isSeries) season.coerceAtLeast(1) else 0
        val targetEp = if (isSeries) episode.coerceAtLeast(1) else 1
        val effectiveAbsEp = if (isSeries) (absoluteEpisode ?: targetEp).coerceAtLeast(targetEp) else 1
        val isFirstEpisodeOfSeries = isSeries && targetSe == 1 && targetEp == 1 && effectiveAbsEp == 1

        val discovered = mutableListOf<StreamSource>()
        val seenUrls = mutableSetOf<String>()

        fun addStream(source: StreamSource) {
            val u = source.url?.trim().orEmpty()
            if (u.isBlank() || source.isStubStream || !seenUrls.add(u)) return
            discovered.add(source)
        }

        // 1. Subject detail -> resourceDetectors & native season structure
        val detailJson = runCatching {
            makeOfficialRequest("GET", "/wefeed-mobile-bff/subject-api/get", mapOf("subjectId" to subjectId))
        }.getOrNull()
        val detailData = detailJson?.optJSONObject("data")
        val subjectObj = detailData?.optJSONObject("subject") ?: detailData
        val nativeSeasons = if (detailData != null) {
            extractSeasonsFromData(detailData, subjectObj)
        } else {
            emptyList()
        }
        val isFlattenedOnNative = isSeries && targetSe > 1 &&
            (nativeSeasons.size <= 1 || nativeSeasons.none { it.season == targetSe })
        val primaryPlaySe = if (isFlattenedOnNative && effectiveAbsEp > 1) 1 else targetSe
        val primaryPlayEp = if (isFlattenedOnNative && effectiveAbsEp > 1) effectiveAbsEp else targetEp

        val detectors = detailData?.optJSONArray("resourceDetectors")
        var firstResourceId: String? = null
        var matchedSeasonResourceId: String? = null

        if (detectors != null) {
            for (i in 0 until detectors.length()) {
                val det = detectors.optJSONObject(i) ?: continue
                val rId = det.optString("resourceId").takeIf { it.isNotBlank() }
                if (firstResourceId.isNullOrBlank() && rId != null) {
                    firstResourceId = rId
                }
                val detSe = det.optInt("se", det.optInt("season", -1))
                val detEp = det.optInt("ep", det.optInt("episode", -1))
                if (rId != null && detSe == primaryPlaySe && matchedSeasonResourceId == null) {
                    matchedSeasonResourceId = rId
                }

                // IMPORTANT: /subject-api/get does not accept se/ep parameters, so an untagged
                // downloadUrl on a series is ALWAYS Season 1 Episode 1. Only use it for movies,
                // S1E1, or when the detector explicitly specifies matching se & ep.
                val explicitEpisodeMatch = detSe == primaryPlaySe && detEp == primaryPlayEp && detEp > 0
                val allowDirectDetectorUrl = !isSeries || isFirstEpisodeOfSeries || explicitEpisodeMatch
                val directDl = det.optString("downloadUrl")
                if (allowDirectDetectorUrl && directDl.isNotBlank() && !isDummyUrl(directDl)) {
                    val qVal = parseResolution(
                        det.optString("resolutions").ifBlank { det.optString("resolution") },
                        directDl,
                        fallback = 720
                    )
                    val sizeMb = parseSizeMb(det.optString("totalSize"))
                    addStream(
                        StreamSource(
                            source = "CineStream Native CloudFront",
                            format = detectFormat(directDl),
                            quality = "${qVal}p",
                            qualityValue = qVal,
                            resolutionTag = qVal.toString(),
                            url = directDl,
                            sizeMb = sizeMb,
                            codec = if (directDl.contains("h265", ignoreCase = true)) "hevc" else "h264",
                            headers = mapOf("User-Agent" to EXO_NATIVE_UA)
                        )
                    )
                }

                // Movie detector sniffer fallback (Engine 3 in Anime-)
                if (!isSeries) {
                    val rLink = det.optString("resourceLink").ifBlank { det.optString("sourceUrl") }
                    if (rLink.isNotBlank() && !isDummyUrl(rLink)) {
                        val sniffed = sniffConfigUrl(rLink, subjectId)
                        if (sniffed != null && !isDummyUrl(sniffed)) {
                            val qVal = parseResolution(
                                det.optString("resolutions").ifBlank { det.optString("resolution") },
                                sniffed,
                                fallback = 1080
                            )
                            addStream(
                                StreamSource(
                                    source = "CineStream Native Sniffer",
                                    format = detectFormat(sniffed),
                                    quality = "${qVal}p",
                                    qualityValue = qVal,
                                    resolutionTag = qVal.toString(),
                                    url = sniffed,
                                    sizeMb = 0.0,
                                    codec = "h264",
                                    headers = mapOf("User-Agent" to EXO_NATIVE_UA)
                                )
                            )
                        }
                    }
                }
            }
        }

        val effectiveResourceId = matchedSeasonResourceId ?: firstResourceId

        // 2. Official /subject-api/play-info/v2 + Anti-Piracy Dummy Bypass (urlprefix= -> index.m3u8)
        suspend fun queryPlayInfo(reqSe: Int, reqEp: Int): Int {
            val beforeCount = discovered.size
            val playParams = mutableMapOf(
                "subjectId" to subjectId,
                "host" to "api6.aoneroom.com"
            )
            if (isSeries) {
                playParams["se"] = reqSe.toString()
                playParams["ep"] = reqEp.toString()
            }
            if (!effectiveResourceId.isNullOrBlank()) {
                playParams["resourceId"] = effectiveResourceId
            }
            val playJson = runCatching {
                makeOfficialRequest("GET", "/wefeed-mobile-bff/subject-api/play-info/v2", playParams)
            }.getOrNull()
            val playData = playJson?.optJSONObject("data") ?: return 0

            // Guard against server returning S1E1 fallback when requesting a later season/episode
            val returnedSe = playData.optInt("se", playData.optInt("season", reqSe))
            val returnedEp = playData.optInt("ep", playData.optInt("episode", reqEp))
            if (isSeries && (reqSe > 1 || reqEp > 1) && returnedSe == 1 && returnedEp == 1) {
                return 0
            }

            val globalCookie = playJson.optString("signCookie")
                .ifBlank { playData.optString("signCookie") }
            val rawPlayStreams = playData.optJSONArray("streamList") ?: playData.optJSONArray("streams")
            if (rawPlayStreams != null) {
                for (i in 0 until rawPlayStreams.length()) {
                    val st = rawPlayStreams.optJSONObject(i) ?: continue
                    val stSe = st.optInt("se", st.optInt("season", reqSe))
                    val stEp = st.optInt("ep", st.optInt("episode", reqEp))
                    if (isSeries && (reqSe > 1 || reqEp > 1) && stSe == 1 && stEp == 1) {
                        continue
                    }
                    var streamUrl = st.optString("url")
                    val cookie = st.optString("signCookie").ifBlank { globalCookie }
                    val bypassed = decodeUrlPrefixCookie(cookie)
                    if (!bypassed.isNullOrBlank()) {
                        streamUrl = bypassed
                    }
                    if (streamUrl.isBlank() || isDummyUrl(streamUrl)) continue

                    val qVal = parseResolution(
                        st.optString("resolutions").ifBlank { st.optString("resolution") },
                        streamUrl,
                        fallback = 1080
                    )
                    val sizeMb = parseSizeMb(st.optString("size"))
                    val durSec = st.optInt("duration", 0).takeIf { it > 0 }
                    addStream(
                        StreamSource(
                            source = "CineStream Native PlayInfo",
                            format = detectFormat(streamUrl, st.optString("format")),
                            quality = "${qVal}p",
                            qualityValue = qVal,
                            resolutionTag = st.optString("resolutions").ifBlank { qVal.toString() },
                            url = streamUrl,
                            sizeMb = sizeMb,
                            codec = st.optString("codecName").ifBlank { "h264" },
                            durationSec = durSec,
                            cookie = cookie.takeIf { it.isNotBlank() },
                            headers = mapOf(
                                "User-Agent" to EXO_NATIVE_UA,
                                "Referer" to "https://api.inmoviebox.com/"
                            )
                        )
                    )
                }
            }
            return discovered.size - beforeCount
        }

        val addedPrimaryPlayInfo = queryPlayInfo(primaryPlaySe, primaryPlayEp)
        if (addedPrimaryPlayInfo == 0 && isSeries && targetSe > 1) {
            if (primaryPlaySe != 1 && effectiveAbsEp > 1) {
                queryPlayInfo(1, effectiveAbsEp)
            } else if (primaryPlaySe == 1 && nativeSeasons.any { it.season == targetSe }) {
                queryPlayInfo(targetSe, targetEp)
            }
        }

        // 3. Engine 1: UGC Bypass (/ugc/video/first-by-subject -> collection/download-list or video/download)
        val ugcFirstJson = runCatching {
            makeOfficialRequest("GET", "/wefeed-mobile-bff/ugc/video/first-by-subject", mapOf("subjectId" to subjectId))
        }.getOrNull()
        val ugcFirstData = ugcFirstJson?.optJSONObject("data")
        val ugcVideoId = ugcFirstData?.optString("ugcVideoId")
        val belongToCollection = ugcFirstData?.optJSONObject("belongToCollection")
        val collectionId = belongToCollection?.optString("collectionId")

        if (!collectionId.isNullOrBlank()) {
            val totalVideos = belongToCollection.optInt("videoNum", 0)
            val totalPages = maxOf(1, ((totalVideos - 1) / 50) + 1)
            // In UGC collections, multi-season series flattened into a single collection use continuous
            // episode numbering (1..totalVideos, i.e. effectiveAbsEp).
            val ugcLookupEp = if (targetSe > 1 && effectiveAbsEp > targetEp) effectiveAbsEp else targetEp
            val absPage = maxOf(1, minOf(totalPages, ((ugcLookupEp - 1) / 50) + 1))
            val relPage = maxOf(1, minOf(totalPages, ((targetEp - 1) / 50) + 1))
            val pagesToTry = linkedSetOf(
                absPage,
                (absPage - 1).coerceAtLeast(1),
                (absPage + 1).coerceAtMost(totalPages),
                relPage,
                1
            )
            // Strict season+episode regex (requires explicit S02E01 / Season 2 Ep 1 when targetSe > 1)
            val strictSeasonEpRegex = Regex(
                """(?i)(?:s|season\s*)0*${targetSe}\s*(?:ep|episode|e|\s*-\s*)0*${targetEp}(?:[^\d]|$)"""
            )
            // Continuous / absolute episode regex (matches Ep 25 for S2E1, or Ep 1 for S1E1)
            val absEpRegex = Regex(
                """(?i)(?:ep|episode|e|#|\s|^)0*${ugcLookupEp}(?:[^\d]|$)"""
            )
            val otherSeasonTagRegex = Regex("""(?i)(?:s|season\s*)0*(\d+)\s*(?:ep|episode|e)""")

            var matchedItem: JSONObject? = null
            var positionalCandidate: JSONObject? = null

            for (page in pagesToTry) {
                val dlJson = runCatching {
                    makeOfficialRequest(
                        "GET",
                        "/wefeed-mobile-bff/ugc/collection/download-list",
                        mapOf("collectionId" to collectionId, "page" to page.toString(), "perPage" to "50")
                    )
                }.getOrNull()
                val items = dlJson?.optJSONObject("data")?.optJSONArray("items") ?: continue
                for (idx in 0 until items.length()) {
                    val item = items.optJSONObject(idx) ?: continue
                    val collectionPos = (page - 1) * 50 + idx + 1
                    if (collectionPos == ugcLookupEp && positionalCandidate == null) {
                        positionalCandidate = item
                    }

                    val itemSe = listOf("se", "season", "seasonNum", "seasonNumber")
                        .firstNotNullOfOrNull { key -> item.optString(key).toIntOrNull()?.takeIf { it > 0 } }
                    val itemEp = listOf("episode", "ep", "episodeNumber", "order", "seq")
                        .firstNotNullOfOrNull { key -> item.optString(key).toIntOrNull()?.takeIf { it > 0 } }
                    val epTitle = item.optString("epTitle")
                    val title = item.optString("title")

                    // 1) Explicit Season + Episode match (e.g. se=2, ep=1 or "S02E01")
                    if (targetSe > 1) {
                        if (itemSe == targetSe && itemEp == targetEp) {
                            matchedItem = item
                            break
                        }
                        if (strictSeasonEpRegex.containsMatchIn(epTitle) || strictSeasonEpRegex.containsMatchIn(title)) {
                            matchedItem = item
                            break
                        }
                    }

                    // 2) Continuous / flat episode match (e.g. ep=25 for S2E1, or ep=1 for S1E1)
                    val titleSeasonNum = otherSeasonTagRegex.find(epTitle)?.groupValues?.getOrNull(1)?.toIntOrNull()
                        ?: otherSeasonTagRegex.find(title)?.groupValues?.getOrNull(1)?.toIntOrNull()
                    val hasConflictingSeason = (itemSe != null && itemSe != targetSe && ugcLookupEp == targetEp) ||
                        (titleSeasonNum != null && titleSeasonNum != targetSe && ugcLookupEp == targetEp)

                    if (!hasConflictingSeason) {
                        if (itemEp == ugcLookupEp) {
                            matchedItem = item
                            break
                        }
                        if (absEpRegex.containsMatchIn(epTitle) || absEpRegex.containsMatchIn(title)) {
                            matchedItem = item
                            break
                        }
                    }
                }
                if (matchedItem != null) break
            }

            if (matchedItem == null) {
                matchedItem = positionalCandidate
            }

            val resources = matchedItem?.optJSONArray("resources")
            if (resources != null) {
                extractUgcResources(resources, "CineStream UGC CDN", ::addStream)
            }
        }

        // IMPORTANT: /ugc/video/first-by-subject is strictly the very first video of the entire subject (S1E1).
        // Never use it for Season 2+, or Episode 2+!
        if ((!isSeries || isFirstEpisodeOfSeries) && !ugcVideoId.isNullOrBlank()) {
            val ugcDlJson = runCatching {
                makeOfficialRequest("GET", "/wefeed-mobile-bff/ugc/video/download", mapOf("ugcVideoId" to ugcVideoId))
            }.getOrNull()
            val items = ugcDlJson?.optJSONObject("data")?.optJSONArray("items")
            if (items != null) {
                for (i in 0 until items.length()) {
                    val res = items.optJSONObject(i)?.optJSONArray("resources") ?: continue
                    extractUgcResources(res, "CineStream UGC CDN", ::addStream)
                }
            }
        }

        // 4. Engine 2: Cloud Sniffer Engine (/subject-api/resource -> /sniff/config) if still sparse
        if (discovered.isEmpty()) {
            val page = maxOf(0, (primaryPlayEp - 1) / 20)
            val resJson = runCatching {
                makeOfficialRequest(
                    "GET",
                    "/wefeed-mobile-bff/subject-api/resource",
                    mapOf("subjectId" to subjectId, "page" to page.toString(), "perPage" to "20", "pagerMode" to "0")
                )
            }.getOrNull()
            val resData = resJson?.optJSONObject("data")
            val resItems = resData?.optJSONArray("list") ?: resData?.optJSONArray("items")
            if (resItems != null) {
                for (i in 0 until resItems.length()) {
                    val it = resItems.optJSONObject(i) ?: continue
                    val itEp = it.optString("ep").toIntOrNull() ?: it.optString("episode").toIntOrNull() ?: 0
                    if (!isSeries || itEp == primaryPlayEp || (!isSeries && itEp == 0)) {
                        val sUrl = it.optString("sourceUrl").ifBlank { it.optString("resourceLink") }
                        if (sUrl.isNotBlank() && !isDummyUrl(sUrl)) {
                            val sniffed = sniffConfigUrl(sUrl, subjectId)
                            if (sniffed != null && !isDummyUrl(sniffed)) {
                                val qVal = parseResolution(
                                    it.optString("resolutions").ifBlank { it.optString("resolution") },
                                    sniffed,
                                    fallback = 720
                                )
                                addStream(
                                    StreamSource(
                                        source = "CineStream Native Sniffer",
                                        format = detectFormat(sniffed),
                                        quality = "${qVal}p",
                                        qualityValue = qVal,
                                        resolutionTag = qVal.toString(),
                                        url = sniffed,
                                        sizeMb = parseSizeMb(it.optString("size")),
                                        codec = it.optString("codecName").ifBlank { "h264" },
                                        headers = mapOf("User-Agent" to EXO_NATIVE_UA)
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }

        discovered
    }

    suspend fun resolveCaptions(
        subjectId: String,
        season: Int,
        episode: Int,
        absoluteEpisode: Int? = null
    ): List<CaptionTrack> = withContext(Dispatchers.IO) {
        if (subjectId.isBlank()) return@withContext emptyList()
        val tracks = mutableListOf<CaptionTrack>()
        val seen = mutableSetOf<String>()

        val detailJson = runCatching {
            makeOfficialRequest("GET", "/wefeed-mobile-bff/subject-api/get", mapOf("subjectId" to subjectId))
        }.getOrNull()
        val detailData = detailJson?.optJSONObject("data")
        val subjectObj = detailData?.optJSONObject("subject") ?: detailData
        val nativeSeasons = if (detailData != null) {
            extractSeasonsFromData(detailData, subjectObj)
        } else {
            emptyList()
        }
        val isSeries = season > 0 || episode > 0
        val targetSe = if (isSeries) season.coerceAtLeast(1) else 0
        val targetEp = if (isSeries) episode.coerceAtLeast(1) else 1
        val effectiveAbsEp = if (isSeries) (absoluteEpisode ?: targetEp).coerceAtLeast(targetEp) else 1
        val isFlattenedOnNative = isSeries && targetSe > 1 &&
            (nativeSeasons.size <= 1 || nativeSeasons.none { it.season == targetSe })
        val primarySe = if (isFlattenedOnNative && effectiveAbsEp > 1) 1 else targetSe
        val primaryEp = if (isFlattenedOnNative && effectiveAbsEp > 1) effectiveAbsEp else targetEp

        val detectors = detailData?.optJSONArray("resourceDetectors")
        val resourceIds = mutableListOf<String>()
        if (detectors != null) {
            for (i in 0 until detectors.length()) {
                val rId = detectors.optJSONObject(i)?.optString("resourceId").orEmpty()
                if (rId.isNotBlank() && rId !in resourceIds) resourceIds.add(rId)
            }
        }
        if (resourceIds.isEmpty()) resourceIds.add("0")

        suspend fun fetchCaptionsFor(reqSe: Int, reqEp: Int) {
            for (rId in resourceIds.take(2)) {
                val params = mutableMapOf("subjectId" to subjectId, "resourceId" to rId)
                if (isSeries) {
                    params["se"] = reqSe.coerceAtLeast(1).toString()
                    params["ep"] = reqEp.coerceAtLeast(1).toString()
                }
                val subJson = runCatching {
                    makeOfficialRequest("GET", "/wefeed-mobile-bff/subject-api/get-ext-captions", params)
                }.getOrNull() ?: continue
                val subData = subJson.optJSONObject("data")
                val list = subData?.optJSONArray("extCaptions") ?: subData?.optJSONArray("list") ?: continue
                for (i in 0 until list.length()) {
                    val item = list.optJSONObject(i) ?: continue
                    val url = item.optString("url")
                    if (url.isNotBlank() && seen.add(url)) {
                        tracks.add(
                            CaptionTrack(
                                id = item.optString("id").ifBlank { url.hashCode().toString() },
                                language = item.optString("lanName").ifBlank { item.optString("language").ifBlank { "English" } },
                                code = item.optString("lan").ifBlank { "en" },
                                url = url,
                                size = item.optString("size").takeIf { it.isNotBlank() }
                            )
                        )
                    }
                }
            }
        }

        fetchCaptionsFor(primarySe, primaryEp)
        if (tracks.isEmpty() && isSeries && targetSe > 1 && primarySe == 1 && nativeSeasons.any { it.season == targetSe }) {
            fetchCaptionsFor(targetSe, targetEp)
        } else if (tracks.isEmpty() && isSeries && targetSe > 1 && primarySe != 1 && effectiveAbsEp > 1) {
            fetchCaptionsFor(1, effectiveAbsEp)
        }

        tracks
    }

    suspend fun searchNative(
        query: String,
        page: Int = 1,
        perPage: Int = 20
    ): List<MediaSummary> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return@withContext emptyList()

        val payload = JSONObject().apply {
            put("keyword", trimmed)
            put("page", page)
            put("perPage", perPage)
            put("pageSize", perPage)
            put("subjectType", 0)
            put("type", 0)
        }.toString()

        // 1. Signed Mobile BFF POST /subject-api/search
        val primaryJson = runCatching {
            makeOfficialRequest(
                method = "POST",
                endpoint = "/wefeed-mobile-bff/subject-api/search",
                bodyString = payload
            )
        }.getOrNull()
        val primaryItems = parseSearchItemsFromJson(primaryJson)
        if (primaryItems.isNotEmpty()) return@withContext primaryItems

        // 2. Signed Mobile BFF POST /subject-api/search-v2 (newer BFF route)
        val v2Json = runCatching {
            makeOfficialRequest(
                method = "POST",
                endpoint = "/wefeed-mobile-bff/subject-api/search-v2",
                bodyString = payload
            )
        }.getOrNull()
        val v2Items = parseSearchItemsFromJson(v2Json)
        if (v2Items.isNotEmpty()) return@withContext v2Items

        // 3. Public H5 Web BFF POST (same upstream used by Moviebox-API on Render)
        val h5Json = runCatching {
            makeH5PostRequest(
                endpoint = "/wefeed-h5-bff/web/subject/search",
                bodyString = JSONObject().apply {
                    put("keyword", trimmed)
                    put("page", page)
                    put("perPage", perPage)
                    put("subjectType", 0)
                }.toString()
            )
        }.getOrNull()
        val h5Items = parseSearchItemsFromJson(h5Json)
        if (h5Items.isNotEmpty()) return@withContext h5Items

        emptyList()
    }

    private fun parseSearchItemsFromJson(respJson: JSONObject?): List<MediaSummary> {
        val data = respJson?.optJSONObject("data") ?: return emptyList()
        val candidateObjects = mutableListOf<JSONObject>()

        fun collectFromArray(arr: JSONArray?) {
            if (arr == null) return
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val nestedSubjects = obj.optJSONArray("subjects") ?: obj.optJSONArray("items")
                if (nestedSubjects != null && obj.optString("subjectId").isBlank()) {
                    collectFromArray(nestedSubjects)
                } else {
                    candidateObjects.add(obj)
                }
            }
        }

        collectFromArray(data.optJSONArray("items"))
        if (candidateObjects.isEmpty()) collectFromArray(data.optJSONArray("subjects"))
        if (candidateObjects.isEmpty()) collectFromArray(data.optJSONArray("subjectList"))
        if (candidateObjects.isEmpty()) collectFromArray(data.optJSONArray("results"))
        if (candidateObjects.isEmpty()) collectFromArray(data.optJSONArray("list"))

        val out = mutableListOf<MediaSummary>()
        for (obj in candidateObjects) {
            val sid = obj.optString("subjectId")
                .ifBlank { obj.optString("subject_id") }
                .ifBlank { obj.optLong("subjectId", 0L).takeIf { it > 0L }?.toString().orEmpty() }
            val title = obj.optString("title").trim()
            if (sid.isBlank() || title.isBlank()) continue

            val coverUrl = obj.optJSONObject("cover")?.optString("url")
                ?.takeIf { it.isNotBlank() }
                ?: obj.optString("cover").takeIf { it.startsWith("http") }.orEmpty()
            val subjectType = obj.optInt("subjectType", obj.optInt("subject_type", 1))
            val isSeries = subjectType == 2 ||
                obj.optString("type").equals("Series", ignoreCase = true)
            val rating = obj.optString("imdbRatingValue")
                .ifBlank { obj.optString("imdb_rating") }
                .takeUnless { it == "null" || it == "0" || it == "0.0" }
                .orEmpty()
            val releaseDate = obj.optString("releaseDate")
                .ifBlank { obj.optString("release_date") }
                .takeUnless { it == "null" }
                .orEmpty()

            val countryName = obj.optString("countryName")
                .ifBlank { obj.optString("country") }
                .takeUnless { it == "null" }
                .orEmpty()
            val langBadge = extractLanguageBadgeFromObject(obj, title)

            out.add(
                MediaSummary(
                    subjectId = sid,
                    title = title,
                    posterUrl = coverUrl,
                    backdropUrl = coverUrl,
                    rating = rating,
                    year = releaseDate.take(4),
                    isSeries = isSeries,
                    genre = obj.optString("genre").takeUnless { it == "null" }.orEmpty(),
                    detailPath = obj.optString("detailPath")
                        .ifBlank { obj.optString("detail_path") }
                        .takeIf { it.isNotBlank() && it != "null" },
                    description = obj.optString("description").takeUnless { it == "null" }.orEmpty(),
                    country = countryName,
                    languageBadge = langBadge
                )
            )
        }
        return out.distinctBy { it.subjectId }
    }

    private fun extractLanguageBadgeFromObject(obj: JSONObject, title: String): String {
        val explicit = obj.optString("lanName")
            .ifBlank { obj.optString("langName") }
            .ifBlank { obj.optString("dub") }
            .ifBlank { obj.optString("language") }
            .takeUnless { it.isBlank() || it == "null" }
            ?.trim()
        if (!explicit.isNullOrBlank()) return explicit
        val bracketMatch = Regex("""\[([A-Za-z\s-]+)\]""").find(title)?.groupValues?.getOrNull(1)?.trim()
        if (!bracketMatch.isNullOrBlank() && bracketMatch.length <= 16) return bracketMatch
        return ""
    }

    /**
     * Fetches MovieBox titles strictly filtered by language (e.g. Hindi, Tamil, Telugu, English,
     * Japanese, Malayalam, Bengali, Kannada, Spanish, French) and category (Anime / Movie / TV/Series),
     * plus optional Genre, Country, Year, and Sort filters using MovieBox's real signed
     * `/wefeed-mobile-bff/subject-api/list` endpoint (and `/wefeed-h5-bff/web/filter` fallback)
     * with `classify = "<Language> dub"` and `genre = "Anime"`.
     */
    suspend fun filterByLanguageNative(
        language: String,
        category: LanguageCatalogCategory,
        genre: String = "All",
        country: String = "All",
        year: String = "All",
        sort: LanguageCatalogSort = LanguageCatalogSort.HOTTEST,
        page: Int = 1,
        perPage: Int = 24
    ): List<MediaSummary> = withContext(Dispatchers.IO) {
        val cleanLang = language.trim().ifBlank { "Hindi" }
        val langLower = cleanLang.lowercase()
        val isJapanese = langLower == "japanese" || langLower == "jp" || langLower == "ja"

        val isSubGenreInAnime = category == LanguageCatalogCategory.ANIME &&
            genre != "All" &&
            !genre.equals("Anime", ignoreCase = true) &&
            !genre.equals("Animation", ignoreCase = true)
        val isYearRangeFilter = year == "2015–2017" || year == "Older"
        val effectivePerPage = if (isSubGenreInAnime || isYearRangeFilter) maxOf(perPage, 48) else perPage

        val apiGenre = when (category) {
            LanguageCatalogCategory.ANIME -> {
                if (genre.equals("Animation", ignoreCase = true)) "Animation" else "Anime"
            }
            LanguageCatalogCategory.MOVIE,
            LanguageCatalogCategory.TV_SERIES -> {
                if (genre == "All") "" else genre
            }
        }

        val apiCountry = when {
            country != "All" -> country
            isJapanese -> "Japan"
            else -> ""
        }

        val apiYear = if (year != "All" && year.all { it.isDigit() }) year else ""
        val apiSort = sort.apiValue.ifBlank { "Popular" }
        val apiClassify = if (isJapanese) "" else "$cleanLang dub"

        fun buildFilterPayload(
            sortOverride: String = apiSort,
            classifyOverride: String = apiClassify,
            genreOverride: String = apiGenre
        ): String = JSONObject().apply {
            put("channelId", category.channelId)
            put("page", page)
            put("perPage", effectivePerPage)
            put("sort", sortOverride)
            if (classifyOverride.isNotBlank()) put("classify", classifyOverride)
            if (genreOverride.isNotBlank()) put("genre", genreOverride)
            if (apiCountry.isNotBlank()) put("country", apiCountry)
            if (apiYear.isNotBlank()) put("year", apiYear)
        }.toString()

        fun queryOfficialAndH5(payload: String): List<MediaSummary> {
            val mobileResp = runCatching {
                makeOfficialRequest(
                    method = "POST",
                    endpoint = "/wefeed-mobile-bff/subject-api/list",
                    bodyString = payload
                )
            }.getOrNull()
            val mobileItems = parseSearchItemsFromJson(mobileResp)
            if (mobileItems.isNotEmpty()) return mobileItems

            val h5Resp = runCatching {
                makeH5PostRequest("/wefeed-h5-bff/web/filter", payload)
            }.getOrNull()
            return parseSearchItemsFromJson(h5Resp)
        }

        // 1. Primary request using exact MovieBox filter contract (`classify = "<Lang> dub"`)
        var rawItems = queryOfficialAndH5(buildFilterPayload())

        // 2. If chosen sort (e.g. Popular/Rating) returns empty for a rare filter combo, retry with Latest
        if (rawItems.isEmpty() && apiSort != "Latest") {
            rawItems = queryOfficialAndH5(buildFilterPayload(sortOverride = "Latest"))
        }

        // 3. For Anime tab where some western/Chinese animated Hindi dubs are tagged only under "Animation",
        //    blend in Animation results if Anime came back sparse on page 1
        if (category == LanguageCatalogCategory.ANIME &&
            genre == "All" &&
            rawItems.size < 6
        ) {
            val animItems = queryOfficialAndH5(
                buildFilterPayload(sortOverride = "Latest", genreOverride = "Animation")
            )
            rawItems = (rawItems + animItems).distinctBy { it.subjectId }
        }

        val knownForeignDubTags = listOf(
            "hindi", "english", "tamil", "telugu", "malayalam", "bengali", "kannada",
            "spanish", "french", "version française", "indonesian", "arabic", "russian",
            "portuguese", "german", "italian", "korean", "turkish", "thai", "vietnamese",
            "filipino", "tagalog", "urdu", "punjabi", "marathi"
        )

        val filtered = rawItems.filter { item ->
            // For Japanese original audio, strip items explicitly dubbed in another language
            if (isJapanese) {
                val tLower = item.title.lowercase()
                val brackets = Regex("""[\[\(]([^\]\)]+)[\]\)]""")
                    .findAll(tLower)
                    .map { it.groupValues[1].trim() }
                    .toList()
                val isForeignDub = brackets.any { b ->
                    knownForeignDubTags.any { tag -> b.contains(tag) }
                }
                if (isForeignDub) return@filter false
            }

            // Client-side sub-genre check when user chose a specific genre inside Anime tab
            if (isSubGenreInAnime) {
                if (!item.genre.contains(genre, ignoreCase = true)) return@filter false
            }

            // Client-side year range check for "2015–2017" / "Older"
            if (isYearRangeFilter) {
                val yr = item.year.toIntOrNull()
                val yearOk = when (year) {
                    "2015–2017" -> yr != null && yr in 2015..2017
                    "Older" -> yr != null && yr < 2015
                    else -> true
                }
                if (!yearOk) return@filter false
            }
            true
        }.distinctBy { it.subjectId }

        filtered.map { item ->
            item.copy(languageBadge = cleanLang)
        }
    }

    suspend fun getDetailNative(subjectId: String): DetailResponse? = withContext(Dispatchers.IO) {
        if (subjectId.isBlank()) return@withContext null
        val respJson = runCatching {
            makeOfficialRequest("GET", "/wefeed-mobile-bff/subject-api/get", mapOf("subjectId" to subjectId))
        }.getOrNull() ?: runCatching {
            makeH5GetRequest("/wefeed-h5-bff/web/subject/detail", mapOf("subjectId" to subjectId))
        }.getOrNull() ?: return@withContext null

        val data = respJson.optJSONObject("data") ?: return@withContext null
        val subjectObj = data.optJSONObject("subject") ?: data
        val title = subjectObj.optString("title").takeUnless { it == "null" }.orEmpty()
        if (title.isBlank()) return@withContext null

        val coverUrl = subjectObj.optJSONObject("cover")?.optString("url")
            ?.takeIf { it.isNotBlank() }
            ?: subjectObj.optString("cover").takeIf { it.startsWith("http") }.orEmpty()
        val parsedSeasons = extractSeasonsFromData(data, subjectObj)
        val rawSubjectType = subjectObj.optInt("subjectType", subjectObj.optInt("subject_type", 1))
        val isSeriesDetected = rawSubjectType == 2 ||
            parsedSeasons.isNotEmpty() ||
            subjectObj.optInt("season", 0) > 0 ||
            subjectObj.optInt("totalEpisodes", 0) > 0 ||
            subjectObj.optString("type").equals("Series", ignoreCase = true)
        val subjectType = if (isSeriesDetected) 2 else rawSubjectType

        val dubsArr = data.optJSONArray("dubs") ?: subjectObj.optJSONArray("dubs")
        val dubs = buildList {
            if (dubsArr != null) {
                for (i in 0 until dubsArr.length()) {
                    val d = dubsArr.optJSONObject(i) ?: continue
                    val dId = d.optString("subjectId")
                        .ifBlank { d.optString("subject_id") }
                        .takeIf { it.isNotBlank() && it != "null" }
                        .orEmpty()
                    val dCode = d.optString("lanCode")
                        .ifBlank { d.optString("langCode") }
                        .ifBlank { d.optString("language") }
                        .takeIf { it.isNotBlank() && it != "null" }
                    val dName = d.optString("lanName")
                        .ifBlank { d.optString("langName") }
                        .ifBlank { d.optString("lang_name") }
                        .ifBlank { d.optString("name") }
                        .ifBlank { dCode.orEmpty().uppercase() }
                        .takeIf { it.isNotBlank() && it != "null" }
                    if (dId.isNotBlank()) {
                        add(
                            DubOption(
                                subjectId = dId,
                                langName = dName ?: "Audio",
                                language = dCode
                            )
                        )
                    }
                }
            }
        }

        DetailResponse(
            subjectId = subjectObj.optString("subjectId").ifBlank { subjectId },
            title = title,
            subjectType = subjectType,
            type = if (subjectType == 2) "Series" else "Movie",
            description = subjectObj.optString("description").takeUnless { it == "null" }.orEmpty(),
            releaseDate = subjectObj.optString("releaseDate").takeUnless { it == "null" }.orEmpty(),
            duration = subjectObj.optString("duration").takeUnless { it == "null" }.orEmpty(),
            imdbRating = subjectObj.optString("imdbRatingValue").takeUnless { it == "null" }.orEmpty(),
            genre = subjectObj.optString("genre").takeUnless { it == "null" }.orEmpty(),
            country = subjectObj.optString("countryName").takeUnless { it == "null" }.orEmpty(),
            cover = coverUrl,
            detailPath = subjectObj.optString("detailPath").takeIf { it.isNotBlank() && it != "null" },
            dubs = dubs.takeIf { it.isNotEmpty() },
            seasons = parsedSeasons.takeIf { it.isNotEmpty() }
        )
    }

    suspend fun getEpisodesNative(subjectId: String): EpisodesResponse? = withContext(Dispatchers.IO) {
        if (subjectId.isBlank()) return@withContext null
        val mobileJson = runCatching {
            makeOfficialRequest("GET", "/wefeed-mobile-bff/subject-api/get", mapOf("subjectId" to subjectId))
        }.getOrNull()
        val seasons = mutableListOf<SeasonInfo>()
        if (mobileJson != null) {
            val data = mobileJson.optJSONObject("data")
            val subjectObj = data?.optJSONObject("subject") ?: data
            if (data != null) {
                seasons.addAll(extractSeasonsFromData(data, subjectObj))
            }
        }

        // If Mobile BFF did not return seasons array, try H5 Web BFF /web/subject/detail
        if (seasons.isEmpty()) {
            val h5Json = runCatching {
                makeH5GetRequest("/wefeed-h5-bff/web/subject/detail", mapOf("subjectId" to subjectId))
            }.getOrNull()
            val h5Data = h5Json?.optJSONObject("data")
            val h5Subject = h5Data?.optJSONObject("subject") ?: h5Data
            if (h5Data != null) {
                seasons.addAll(extractSeasonsFromData(h5Data, h5Subject))
            }
        }

        // Fallback to UGC collection video count
        if (seasons.isEmpty()) {
            val ugcFirst = runCatching {
                makeOfficialRequest("GET", "/wefeed-mobile-bff/ugc/video/first-by-subject", mapOf("subjectId" to subjectId))
            }.getOrNull()
            val videoNum = ugcFirst?.optJSONObject("data")
                ?.optJSONObject("belongToCollection")
                ?.optInt("videoNum", 0) ?: 0
            if (videoNum > 0) {
                seasons.add(SeasonInfo(season = 1, episodeCount = videoNum))
            }
        }

        // Fallback to /wefeed-mobile-bff/subject-api/resource episode listing
        if (seasons.isEmpty()) {
            val resJson = runCatching {
                makeOfficialRequest(
                    "GET",
                    "/wefeed-mobile-bff/subject-api/resource",
                    mapOf("subjectId" to subjectId, "page" to "0", "perPage" to "50", "pagerMode" to "0")
                )
            }.getOrNull()
            val resData = resJson?.optJSONObject("data")
            val totalCount = resData?.optInt("total", resData.optInt("totalCount", 0)) ?: 0
            val listArr = resData?.optJSONArray("list") ?: resData?.optJSONArray("items")
            val maxEpInList = buildList {
                if (listArr != null) {
                    for (i in 0 until listArr.length()) {
                        val item = listArr.optJSONObject(i) ?: continue
                        val ep = item.optInt("ep", item.optInt("episode", i + 1))
                        if (ep > 0) add(ep)
                    }
                }
            }.maxOrNull() ?: 0
            val finalEpCount = maxOf(totalCount, maxEpInList, listArr?.length() ?: 0)
            if (finalEpCount > 0) {
                seasons.add(SeasonInfo(season = 1, episodeCount = finalEpCount))
            }
        }

        EpisodesResponse(
            subjectId = subjectId,
            seasons = seasons.distinctBy { it.season }.sortedBy { it.season }
        )
    }

    private fun extractSeasonsFromData(data: JSONObject, subjectObj: JSONObject?): List<SeasonInfo> {
        val seasonsArr = data.optJSONObject("resource")?.optJSONArray("seasons")
            ?: subjectObj?.optJSONObject("resource")?.optJSONArray("seasons")
            ?: data.optJSONArray("seasons")
            ?: subjectObj?.optJSONArray("seasons")
            ?: data.optJSONArray("seasonList")
            ?: subjectObj?.optJSONArray("seasonList")
        val seasons = mutableListOf<SeasonInfo>()
        if (seasonsArr != null) {
            for (i in 0 until seasonsArr.length()) {
                val s = seasonsArr.optJSONObject(i) ?: continue
                val seNum = listOf("se", "season", "seasonNum", "season_number")
                    .firstNotNullOfOrNull { key -> s.optInt(key, -1).takeIf { it > 0 } }
                    ?: (i + 1)
                val resArr = s.optJSONArray("resolutions")
                var maxEpFromRes = 0
                val resList = buildList {
                    if (resArr != null) {
                        for (r in 0 until resArr.length()) {
                            val ro = resArr.optJSONObject(r) ?: continue
                            val epN = ro.optInt("epNum", ro.optInt("maxEp", 0))
                            if (epN > maxEpFromRes) maxEpFromRes = epN
                            add(
                                SeasonResolution(
                                    resolution = ro.optInt("resolution", 0),
                                    epNum = epN
                                )
                            )
                        }
                    }
                }
                val allEpStr = s.optString("allEp").trim()
                val maxEpFromAllEp = if (allEpStr.isNotBlank() && allEpStr != "null") {
                    allEpStr.split(",", "-", "~", " ")
                        .mapNotNull { it.trim().toIntOrNull() }
                        .maxOrNull() ?: 0
                } else 0
                val epArrLen = (s.optJSONArray("episodes") ?: s.optJSONArray("epList"))?.length() ?: 0
                val rawMaxEp = listOf("maxEp", "episode_count", "episodeCount", "totalEp", "totalEpisodes", "epNum", "count")
                    .firstNotNullOfOrNull { key -> s.optInt(key, 0).takeIf { it > 0 } }
                    ?: 0
                val maxEp = maxOf(rawMaxEp, maxEpFromRes, maxEpFromAllEp, epArrLen)
                if (maxEp > 0) {
                    seasons.add(
                        SeasonInfo(
                            season = seNum,
                            episodeCount = maxEp,
                            resolutions = resList.ifEmpty { null }
                        )
                    )
                }
            }
        }
        if (seasons.isEmpty()) {
            val subjectEpCount = listOf("totalEpisodes", "episodeCount", "maxEp", "episode_count")
                .firstNotNullOfOrNull { key ->
                    subjectObj?.optInt(key, 0)?.takeIf { it > 0 }
                        ?: data.optInt(key, 0).takeIf { it > 0 }
                } ?: 0
            val subjectSeasonCount = subjectObj?.optInt("season", 0)?.takeIf { it > 0 } ?: 0
            if (subjectEpCount > 0) {
                val seCount = subjectSeasonCount.coerceAtLeast(1)
                for (se in 1..seCount) {
                    seasons.add(SeasonInfo(season = se, episodeCount = subjectEpCount))
                }
            }
        }
        return seasons.distinctBy { it.season }.sortedBy { it.season }
    }

    suspend fun getHomeFeedNative(): HomeFeed? = withContext(Dispatchers.IO) {
        val respJson = runCatching {
            makeH5GetRequest("/wefeed-h5-bff/web/home", emptyMap())
        }.getOrNull() ?: runCatching {
            makeOfficialRequest("GET", "/wefeed-mobile-bff/home")
        }.getOrNull() ?: return@withContext null

        val data = respJson.optJSONObject("data") ?: return@withContext null
        val opList = data.optJSONArray("operatingList") ?: return@withContext null

        val heroItems = mutableListOf<MediaSummary>()
        val sections = mutableListOf<HomeFeedSection>()

        for (i in 0 until opList.length()) {
            val op = opList.optJSONObject(i) ?: continue
            val bannerItems = op.optJSONObject("banner")?.optJSONArray("items")
            if (bannerItems != null) {
                for (bIdx in 0 until bannerItems.length()) {
                    val b = bannerItems.optJSONObject(bIdx) ?: continue
                    val sub = b.optJSONObject("subject")
                    val sid = b.optString("subjectId")
                        .takeIf { it.isNotBlank() && it != "0" }
                        ?: sub?.optString("subjectId")?.takeIf { it.isNotBlank() && it != "0" }
                        ?: continue
                    val cover = sub?.optJSONObject("cover")?.optString("url")
                        ?.takeIf { it.isNotBlank() }
                        ?: b.optJSONObject("image")?.optString("url").orEmpty()
                    val backdrop = b.optJSONObject("image")?.optString("url")
                        ?.takeIf { it.isNotBlank() }
                        ?: cover
                    val bType = b.optInt("subjectType", sub?.optInt("subjectType", 1) ?: 1)
                    heroItems.add(
                        MediaSummary(
                            subjectId = sid,
                            title = sub?.optString("title")?.takeIf { it.isNotBlank() } ?: b.optString("title"),
                            posterUrl = cover,
                            backdropUrl = backdrop,
                            rating = sub?.optString("imdbRatingValue")?.takeUnless { it == "null" || it == "0" }.orEmpty(),
                            year = sub?.optString("releaseDate")?.take(4).orEmpty(),
                            isSeries = bType == 2,
                            genre = sub?.optString("genre")?.takeUnless { it == "null" }.orEmpty(),
                            detailPath = b.optString("detailPath").takeIf { it.isNotBlank() && it != "null" }
                                ?: sub?.optString("detailPath")?.takeIf { it.isNotBlank() && it != "null" },
                            description = sub?.optString("description")?.takeUnless { it == "null" }.orEmpty()
                        )
                    )
                }
            }

            val subjectsArr = op.optJSONArray("subjects")
            val opTitle = op.optString("title").trim()
            if (subjectsArr != null && opTitle.isNotBlank()) {
                val mapped = parseSummaryArray(subjectsArr)
                if (mapped.isNotEmpty()) {
                    sections.add(HomeFeedSection(title = opTitle, items = mapped))
                }
            }
        }

        val feed = HomeFeed(heroItems = heroItems.distinctBy { it.subjectId }, sections = sections)
        feed.takeIf { it.heroItems.isNotEmpty() || it.sections.isNotEmpty() }
    }

    suspend fun getCatalogPageNative(
        isSeries: Boolean,
        page: Int = 1,
        perPage: Int = 24
    ): List<MediaSummary> = withContext(Dispatchers.IO) {
        val subjectType = if (isSeries) "2" else "1"
        val trendingJson = runCatching {
            makeH5GetRequest(
                "/wefeed-h5-bff/web/subject/trending",
                mapOf(
                    "page" to page.toString(),
                    "perPage" to perPage.toString(),
                    "subjectType" to subjectType
                )
            )
        }.getOrNull() ?: runCatching {
            makeH5PostRequest(
                "/wefeed-h5-bff/web/subject/trending",
                JSONObject().apply {
                    put("page", page)
                    put("perPage", perPage)
                    put("subjectType", if (isSeries) 2 else 1)
                }.toString()
            )
        }.getOrNull()

        val data = trendingJson?.optJSONObject("data")
        val arr = data?.optJSONArray("subjectList")
            ?: data?.optJSONArray("items")
            ?: data?.optJSONArray("list")
        val parsed = parseSummaryArray(arr)
        val typeMatched = parsed.filter { it.isSeries == isSeries }
        if (typeMatched.isNotEmpty()) return@withContext typeMatched
        if (parsed.isNotEmpty()) return@withContext parsed

        if (page == 1) {
            val home = getHomeFeedNative()
            val fromHome = home?.sections?.flatMap { it.items }?.distinctBy { it.subjectId }.orEmpty()
            val homeMatched = fromHome.filter { it.isSeries == isSeries }
            if (homeMatched.isNotEmpty()) return@withContext homeMatched.take(perPage)
        }

        emptyList()
    }

    suspend fun getVlcSourcesNative(
        subjectId: String,
        season: Int,
        episode: Int
    ): VlcSourcesResponse = withContext(Dispatchers.IO) {
        val streams = resolveStreams(subjectId, season, episode)
        val normalized = streams.map { s ->
            NormalizedStreamSource(
                source = s.source,
                format = s.format,
                quality = s.quality,
                qualityValue = s.qualityValue,
                resolutionTag = s.resolutionTag,
                url = s.url,
                sizeMb = s.sizeMb,
                codec = s.codec,
                durationSec = s.durationSec,
                cookie = s.cookie,
                headers = s.headers,
                formatFamily = s.format,
                codecFamily = s.codec,
                directPlayback = !s.isHls && !s.isDash
            )
        }
        VlcSourcesResponse(
            subjectId = subjectId,
            season = season,
            episode = episode,
            count = normalized.size,
            sources = normalized,
            note = "Resolved directly via CineStream Native CDN endpoints"
        )
    }

    suspend fun getDiagnosticsNative(
        subjectId: String,
        season: Int,
        episode: Int
    ): DiagnosticsResponse = withContext(Dispatchers.IO) {
        val streams = resolveStreams(subjectId, season, episode).take(4)
        val results = streams.mapIndexed { idx, s ->
            val u = s.url.orEmpty()
            val reqBuilder = Request.Builder()
                .url(u)
                .get()
                .header("Range", "bytes=0-1")
            s.headers?.forEach { (k, v) -> reqBuilder.header(k, v) }
            runCatching {
                MovieBoxApiClient.streamingOkHttpClient.newCall(reqBuilder.build()).execute().use { resp ->
                    DiagnosticResult(
                        index = idx + 1,
                        quality = s.normalizedQualityLabel,
                        format = s.format,
                        codec = s.codec,
                        host = s.cdnHost,
                        status = resp.code,
                        contentType = resp.header("Content-Type"),
                        acceptRanges = resp.header("Accept-Ranges"),
                        rangeSupported = resp.code == 206 || resp.header("Accept-Ranges")?.contains("bytes", true) == true,
                        cors = resp.header("Access-Control-Allow-Origin"),
                        playableCandidate = resp.isSuccessful || resp.code == 206
                    )
                }
            }.getOrElse { err ->
                DiagnosticResult(
                    index = idx + 1,
                    quality = s.normalizedQualityLabel,
                    format = s.format,
                    codec = s.codec,
                    host = s.cdnHost,
                    playableCandidate = false,
                    error = err.localizedMessage ?: "Probe failed"
                )
            }
        }
        DiagnosticsResponse(
            subjectId = subjectId,
            season = season,
            episode = episode,
            checked = results.size,
            results = results,
            note = "Probed directly against CineStream CDN nodes"
        )
    }

    suspend fun checkNativeHealth(): HealthResponse = withContext(Dispatchers.IO) {
        val h5Ok = runCatching { makeH5GetRequest("/wefeed-h5-bff/web/home", emptyMap()) != null }.getOrDefault(false)
        val mobileOk = runCatching {
            val token = cachedGuestToken ?: bootstrapGuestToken()
            !token.isNullOrBlank()
        }.getOrDefault(false)

        if (!h5Ok && !mobileOk) {
            throw java.net.ConnectException("Unable to reach direct CineStream CDN/BFF endpoints")
        }
        HealthResponse(
            status = if (h5Ok && mobileOk) "ok" else "degraded",
            service = "CineStream Direct Native",
            version = "4.0",
            features = listOfNotNull(
                if (h5Ok) "h5-web-bff" else null,
                if (mobileOk) "mobile-signed-bff" else null,
                "anilist-graphql",
                "tmdb-discovery"
            )
        )
    }

    private fun parseSummaryArray(arr: JSONArray?): List<MediaSummary> {
        if (arr == null) return emptyList()
        val out = mutableListOf<MediaSummary>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val sid = obj.optString("subjectId")
                .ifBlank { obj.optString("subject_id") }
                .ifBlank { obj.optLong("subjectId", 0L).takeIf { it > 0L }?.toString().orEmpty() }
            val title = obj.optString("title").trim()
            if (sid.isBlank() || title.isBlank()) continue

            val coverUrl = obj.optJSONObject("cover")?.optString("url")
                ?.takeIf { it.isNotBlank() }
                ?: obj.optString("cover").takeIf { it.startsWith("http") }.orEmpty()
            val subjectType = obj.optInt("subjectType", obj.optInt("subject_type", 1))
            val isSeries = subjectType == 2 ||
                obj.optString("type").equals("Series", ignoreCase = true)
            val rating = obj.optString("imdbRatingValue")
                .ifBlank { obj.optString("imdb_rating") }
                .takeUnless { it == "null" || it == "0" || it == "0.0" }
                .orEmpty()
            val releaseDate = obj.optString("releaseDate")
                .ifBlank { obj.optString("release_date") }
                .takeUnless { it == "null" }
                .orEmpty()

            val countryName = obj.optString("countryName")
                .ifBlank { obj.optString("country") }
                .takeUnless { it == "null" }
                .orEmpty()
            val langBadge = extractLanguageBadgeFromObject(obj, title)

            out.add(
                MediaSummary(
                    subjectId = sid,
                    title = title,
                    posterUrl = coverUrl,
                    backdropUrl = coverUrl,
                    rating = rating,
                    year = releaseDate.take(4),
                    isSeries = isSeries,
                    genre = obj.optString("genre").takeUnless { it == "null" }.orEmpty(),
                    detailPath = obj.optString("detailPath")
                        .ifBlank { obj.optString("detail_path") }
                        .takeIf { it.isNotBlank() && it != "null" },
                    description = obj.optString("description").takeUnless { it == "null" }.orEmpty(),
                    country = countryName,
                    languageBadge = langBadge
                )
            )
        }
        return out.distinctBy { it.subjectId }
    }

    private fun extractUgcResources(
        resources: JSONArray,
        sourceLabel: String,
        onFound: (StreamSource) -> Unit
    ) {
        for (i in 0 until resources.length()) {
            val res = resources.optJSONObject(i) ?: continue
            val rUrl = res.optString("url")
            if (rUrl.isBlank() || isDummyUrl(rUrl)) continue

            val rawRes = res.optString("resolutions")
                .ifBlank { res.optString("resolution") }
                .ifBlank { res.optString("quality") }
                .ifBlank { res.optString("definition") }
            val qVal = parseResolution(rawRes, rUrl, fallback = 720)
            val durSec = res.optInt("duration", 0).takeIf { it > 0 }
            val sizeMb = parseSizeMb(res.optString("size"))
            onFound(
                StreamSource(
                    source = sourceLabel,
                    format = detectFormat(rUrl, res.optString("format")),
                    quality = "${qVal}p",
                    qualityValue = qVal,
                    resolutionTag = qVal.toString(),
                    url = rUrl,
                    sizeMb = sizeMb,
                    codec = res.optString("codecName").ifBlank {
                        if (rUrl.contains("h265", ignoreCase = true)) "hevc" else "h264"
                    },
                    durationSec = durSec,
                    cookie = res.optString("signCookie").takeIf { it.isNotBlank() },
                    headers = mapOf("User-Agent" to EXO_NATIVE_UA)
                )
            )
        }
    }

    private fun sniffConfigUrl(linkUrl: String, subjectId: String): String? {
        val sniffJson = runCatching {
            makeOfficialRequest(
                "GET",
                "/wefeed-mobile-bff/sniff/config",
                mapOf("linkUrl" to linkUrl, "subjectId" to subjectId)
            )
        }.getOrNull()
        return sniffJson?.optJSONObject("data")?.optString("downloadUrl")?.takeIf { it.isNotBlank() }
    }

    private fun decodeUrlPrefixCookie(cookie: String): String? {
        if (!cookie.contains("urlprefix=")) return null
        return try {
            val start = cookie.indexOf("urlprefix=") + "urlprefix=".length
            val endCandidates = listOf(cookie.indexOf(':', start), cookie.indexOf(';', start)).filter { it != -1 }
            val end = endCandidates.minOrNull() ?: cookie.length
            var base64Str = cookie.substring(start, end)
            val pad = (4 - base64Str.length % 4) % 4
            base64Str += "=".repeat(pad)
            val decoded = String(Base64.decode(base64Str, Base64.DEFAULT), Charsets.UTF_8)
            if (decoded.endsWith("/")) "${decoded}index.m3u8" else "${decoded}/index.m3u8"
        } catch (_: Throwable) {
            null
        }
    }

    private fun makeOfficialRequest(
        method: String,
        endpoint: String,
        queryParams: Map<String, String> = emptyMap(),
        bodyString: String = "",
        allowRetryOn401: Boolean = true
    ): JSONObject? {
        val urlBuilder = "$NATIVE_API_BASE$endpoint".toHttpUrl().newBuilder()
        if (!queryParams.containsKey("host")) {
            urlBuilder.addQueryParameter("host", "api.inmoviebox.com")
        }
        queryParams.forEach { (k, v) -> urlBuilder.addQueryParameter(k, v) }
        val httpUrl = urlBuilder.build()

        var token = cachedGuestToken ?: prefs.getString("visitor_token", null)
        if (endpoint != VISITOR_LOGIN_ENDPOINT && (token.isNullOrBlank() || isJwtExpired(token))) {
            token = bootstrapGuestToken()
        }

        val responsePair = executeSignedCall(method, httpUrl, bodyString, token)
        val rawBody = responsePair.second
        if (allowRetryOn401 && endpoint != VISITOR_LOGIN_ENDPOINT &&
            (responsePair.first == 401 || rawBody.contains("JWT token has expired") || rawBody.contains("\"code\":401"))
        ) {
            cachedGuestToken = null
            prefs.edit().remove("visitor_token").apply()
            val freshToken = bootstrapGuestToken()
            if (!freshToken.isNullOrBlank()) {
                val retryPair = executeSignedCall(method, httpUrl, bodyString, freshToken)
                return runCatching { JSONObject(retryPair.second) }.getOrNull()
            }
        }
        return runCatching { JSONObject(rawBody) }.getOrNull()
    }

    private fun executeSignedCall(
        method: String,
        httpUrl: okhttp3.HttpUrl,
        bodyString: String,
        token: String?
    ): Pair<Int, String> {
        val timestamp = System.currentTimeMillis().toString()
        val clientToken = "$timestamp,${md5(timestamp.reversed())}"
        val sortedQuery = httpUrl.queryParameterNames.sorted().joinToString("&") { name ->
            "$name=${httpUrl.queryParameter(name).orEmpty()}"
        }
        val bodyBytes = bodyString.toByteArray(Charsets.UTF_8)
        val actualBodyLen = if (bodyString.isNotEmpty()) bodyBytes.size.toString() else ""
        val bodyHash = if (bodyString.isNotEmpty()) {
            md5Bytes(bodyBytes.copyOfRange(0, minOf(bodyBytes.size, 102400)))
        } else ""

        val canonicalPathAndQuery = httpUrl.encodedPath + if (sortedQuery.isNotEmpty()) "?$sortedQuery" else ""
        val accept = "application/json"
        val contentType = "application/json;charset=UTF-8"
        val canonical = "$method\n$accept\n$contentType\n$actualBodyLen\n$timestamp\n$bodyHash\n$canonicalPathAndQuery"

        val keyBytes = Base64.decode(SECRET_KEY_B64, Base64.DEFAULT)
        val sigDigest = hmacMd5(keyBytes, canonical.toByteArray(Charsets.UTF_8))
        val signatureHeader = "$timestamp|2|${Base64.encodeToString(sigDigest, Base64.NO_WRAP)}"

        val clientInfoJson = JSONObject().apply {
            put("package_name", "com.community.oneroom")
            put("version_name", "4.0.02")
            put("version_code", 50020126)
            put("os", "android")
            put("os_version", "14")
            put("install_ch", "ps")
            put("device_id", getDeviceId())
            put("install_store", "ps")
            put("gaid", "")
            put("brand", "Google")
            put("model", "Pixel 6")
            put("system_language", "en")
            put("net", "wifi")
            put("region", "IN")
            put("timezone", "Asia/Kolkata")
            put("sp_code", "404")
        }.toString()

        val jsonMediaType = contentType.toMediaTypeOrNull()
        val reqBody = if (method == "POST" || method == "PUT") {
            bodyBytes.toRequestBody(jsonMediaType)
        } else null

        val builder = Request.Builder()
            .url(httpUrl)
            .method(method, reqBody)
            .header("User-Agent", NATIVE_API_UA)
            .header("Accept", accept)
            .header("Accept-Language", "en-IN,hi-IN;q=0.9,en;q=0.8")
            .header("Content-Type", contentType)
            .header("X-Sign-Version", "2.0")
            .header("appid", "4U01pxRu278GqCZKY9")
            .header("region", "IN")
            .header("lang", "en")
            .header("os", "android")
            .header("X-Timestamp", timestamp)
            .header("Referer", "$NATIVE_API_BASE/")
            .header("X-Client-Token", clientToken)
            .header("x-tr-signature", signatureHeader)
            .header("X-Play-Mode", "2")
            .header("X-Client-Info", clientInfoJson)

        if (!token.isNullOrBlank()) {
            builder.header("Authorization", "Bearer $token")
            builder.header("X-Client-Status", "0")
        } else {
            builder.header("X-Client-Status", "1")
        }

        MovieBoxApiClient.streamingOkHttpClient.newCall(builder.build()).execute().use { resp ->
            val xUser = resp.header("x-user") ?: resp.header("X-User")
            if (!xUser.isNullOrBlank()) {
                runCatching {
                    val refreshed = JSONObject(xUser).optString("token")
                    if (refreshed.isNotBlank()) {
                        cachedGuestToken = refreshed
                        prefs.edit().putString("visitor_token", refreshed).apply()
                    }
                }
            }
            return resp.code to resp.body?.string().orEmpty()
        }
    }

    private fun makeH5PostRequest(endpoint: String, bodyString: String): JSONObject? {
        val url = "$H5_API_BASE$endpoint"
        val reqBody = bodyString.toRequestBody("application/json; charset=utf-8".toMediaTypeOrNull())
        val req = Request.Builder()
            .url(url)
            .post(reqBody)
            .header("User-Agent", H5_API_UA)
            .header("Accept", "application/json")
            .header("Content-Type", "application/json")
            .header("Referer", "$H5_API_BASE/")
            .header("Origin", H5_API_BASE)
            .header("X-Client-Info", "{\"timezone\":\"Asia/Kolkata\"}")
            .build()
        return MovieBoxApiClient.streamingOkHttpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val raw = resp.body?.string().orEmpty()
            if (raw.isBlank()) null else runCatching { JSONObject(raw) }.getOrNull()
        }
    }

    private fun makeH5GetRequest(endpoint: String, queryParams: Map<String, String>): JSONObject? {
        val urlBuilder = "$H5_API_BASE$endpoint".toHttpUrl().newBuilder()
        queryParams.forEach { (k, v) -> urlBuilder.addQueryParameter(k, v) }
        val req = Request.Builder()
            .url(urlBuilder.build())
            .get()
            .header("User-Agent", H5_API_UA)
            .header("Accept", "application/json")
            .header("Referer", "$H5_API_BASE/")
            .header("Origin", H5_API_BASE)
            .header("X-Client-Info", "{\"timezone\":\"Asia/Kolkata\"}")
            .build()
        return MovieBoxApiClient.streamingOkHttpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val raw = resp.body?.string().orEmpty()
            if (raw.isBlank()) null else runCatching { JSONObject(raw) }.getOrNull()
        }
    }

    private fun bootstrapGuestToken(): String? {
        val devId = getDeviceId()
        val payload = JSONObject().apply {
            put("device_id", devId)
            put("deviceId", devId)
        }.toString()
        val respJson = runCatching {
            makeOfficialRequest(
                method = "POST",
                endpoint = VISITOR_LOGIN_ENDPOINT,
                bodyString = payload,
                allowRetryOn401 = false
            )
        }.getOrNull()
        val token = respJson?.optJSONObject("data")?.optString("token")?.takeIf { it.isNotBlank() }
        if (token != null) {
            cachedGuestToken = token
            prefs.edit().putString("visitor_token", token).apply()
        }
        return token
    }

    private fun getDeviceId(): String {
        val existing = prefs.getString("device_id", null)
        if (!existing.isNullOrBlank()) return existing
        val created = java.util.UUID.randomUUID().toString().replace("-", "")
        prefs.edit().putString("device_id", created).apply()
        return created
    }

    private fun isJwtExpired(jwt: String): Boolean {
        return try {
            val parts = jwt.split(".")
            if (parts.size < 2) return true
            val payload = String(
                Base64.decode(parts[1], Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP),
                Charsets.UTF_8
            )
            val exp = JSONObject(payload).optLong("exp", 0L)
            exp > 0L && (exp * 1000L) <= (System.currentTimeMillis() + 60_000L)
        } catch (_: Throwable) {
            true
        }
    }

    private fun isDummyUrl(url: String): Boolean {
        val lower = url.lowercase()
        return lower.contains("macdn.aoneroom.com") ||
            lower.contains("please_update") ||
            lower.contains("update_app") ||
            lower.contains("b164fbfb43")
    }

    private fun parseResolution(raw: String, url: String, fallback: Int): Int {
        val fromRaw = listOf(2160, 1440, 1080, 720, 480, 360, 240).firstOrNull { raw.contains(it.toString()) }
            ?: raw.filter { it.isDigit() }.toIntOrNull()?.takeIf { it in 240..2160 }
        if (fromRaw != null) return fromRaw
        val lower = url.lowercase()
        return when {
            lower.contains("2160") || lower.contains("4k") -> 2160
            lower.contains("1080") -> 1080
            lower.contains("720") -> 720
            lower.contains("480") -> 480
            lower.contains("360") -> 360
            else -> fallback
        }
    }

    private fun parseSizeMb(rawSize: String): Double {
        val bytes = rawSize.filter { it.isDigit() }.toLongOrNull() ?: return 0.0
        if (bytes <= 0L) return 0.0
        val mb = bytes.toDouble() / (1024.0 * 1024.0)
        return kotlin.math.round(mb * 10.0) / 10.0
    }

    private fun detectFormat(url: String, apiFormat: String = ""): String {
        val lower = url.lowercase()
        return when {
            lower.contains(".m3u8") -> "HLS"
            lower.contains(".mpd") -> "DASH"
            apiFormat.isNotBlank() -> apiFormat
            else -> "MP4"
        }
    }

    private fun md5(input: String): String = md5Bytes(input.toByteArray(Charsets.UTF_8))

    private fun md5Bytes(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("MD5").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun hmacMd5(keyBytes: ByteArray, dataBytes: ByteArray): ByteArray {
        val mac = Mac.getInstance("HmacMD5")
        mac.init(SecretKeySpec(keyBytes, "HmacMD5"))
        return mac.doFinal(dataBytes)
    }

    companion object {
        private const val NATIVE_API_BASE = "https://api.inmoviebox.com"
        private const val H5_API_BASE = "https://h5.aoneroom.com"
        private const val VISITOR_LOGIN_ENDPOINT = "/wefeed-mobile-bff/user-api/visitor-login"
        private const val SECRET_KEY_B64 = "76iRl07s0xSN9jqmEWAt79EBJZulIQIsV64FZr2O"
        private const val NATIVE_API_UA = "MovieBox/4.0.02 (Android 14; Pixel 6)"
        private const val H5_API_UA = "Mozilla/5.0 (Linux; Android 14; Pixel 6) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Mobile Safari/537.36"
        const val EXO_NATIVE_UA = "MovieBoxPro/16.2.1 (Android 14; com.community.mbox.in)"
    }
}
