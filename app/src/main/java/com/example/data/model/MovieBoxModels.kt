package com.example.data.model

import com.google.gson.annotations.SerializedName

// ---------- /home ----------
data class HomeResponse(
    @SerializedName("code") val code: Int = 0,
    @SerializedName("message") val message: String? = null,
    @SerializedName("data") val data: HomeData? = null
)

data class HomeData(
    @SerializedName("operatingList") val operatingList: List<OperatingSection> = emptyList()
)

data class OperatingSection(
    @SerializedName("type") val type: String? = null,
    @SerializedName("title") val title: String? = null,
    @SerializedName("subjects") val subjects: List<HomeSubject>? = null,
    @SerializedName("banner") val banner: HomeBanner? = null
)

data class HomeBanner(
    @SerializedName("items") val items: List<BannerItem>? = null
)

data class BannerItem(
    @SerializedName("id") val id: String? = null,
    @SerializedName("title") val title: String? = null,
    @SerializedName("image") val image: ImageAsset? = null,
    @SerializedName("subjectId") val subjectId: String? = null,
    @SerializedName("subjectType") val subjectType: Int = 1,
    @SerializedName("subject") val subject: HomeSubject? = null,
    @SerializedName("detailPath") val detailPath: String? = null
)

data class HomeSubject(
    @SerializedName("subjectId") val subjectId: String? = null,
    @SerializedName("subjectType") val subjectType: Int = 1,
    @SerializedName("title") val title: String? = null,
    @SerializedName("description") val description: String? = null,
    @SerializedName("releaseDate") val releaseDate: String? = null,
    @SerializedName("duration") val duration: String? = null,
    @SerializedName("genre") val genre: String? = null,
    @SerializedName("cover") val cover: ImageAsset? = null,
    @SerializedName("countryName") val countryName: String? = null,
    @SerializedName("imdbRatingValue") val imdbRatingValue: String? = null,
    @SerializedName("detailPath") val detailPath: String? = null,
    @SerializedName("season") val season: Int = 0,
    @SerializedName("hasResource") val hasResource: Boolean? = null
)

data class ImageAsset(
    @SerializedName("url") val url: String? = null,
    @SerializedName("width") val width: Int? = null,
    @SerializedName("height") val height: Int? = null,
    @SerializedName("avgHueDark") val avgHueDark: String? = null
)

// ---------- /movies & /tv-series ----------
data class CatalogPageResponse(
    @SerializedName("page") val page: Int = 1,
    @SerializedName("per_page") val perPage: Int = 24,
    @SerializedName("total") val total: Int = 0,
    @SerializedName("items") val items: List<CatalogItem> = emptyList()
)

data class CatalogItem(
    @SerializedName("title") val title: String? = null,
    @SerializedName("subject_id") val subjectId: String? = null,
    @SerializedName("detail_path") val detailPath: String? = null,
    @SerializedName("cover") val cover: String? = null,
    @SerializedName("rating") val rating: String? = null,
    @SerializedName("year") val year: String? = null
)

// ---------- /search & /search/suggest ----------
data class SearchResponse(
    @SerializedName("query") val query: String? = null,
    @SerializedName("page") val page: Int = 1,
    @SerializedName("results") val results: List<SearchResultItem> = emptyList()
)

data class SearchResultItem(
    @SerializedName("subject_id") val subjectId: String? = null,
    @SerializedName("title") val title: String? = null,
    @SerializedName("type") val type: String? = null,
    @SerializedName("subject_type") val subjectType: Int = 1,
    @SerializedName("release_date") val releaseDate: String? = null,
    @SerializedName("imdb_rating") val imdbRating: String? = null,
    @SerializedName("genre") val genre: String? = null,
    @SerializedName("cover") val cover: String? = null,
    @SerializedName("detail_path") val detailPath: String? = null,
    @SerializedName("language") val language: String? = null
)

data class SearchSuggestResponse(
    @SerializedName("suggestions") val suggestions: List<SuggestItem> = emptyList()
)

data class SuggestItem(
    @SerializedName("title") val title: String? = null,
    @SerializedName("slug") val slug: String? = null,
    @SerializedName("subject_id") val subjectId: String? = null
)

// ---------- /detail/{subject_id} ----------
data class DetailResponse(
    @SerializedName("subject_id") val subjectId: String? = null,
    @SerializedName("title") val title: String? = null,
    @SerializedName("subject_type") val subjectType: Int = 1,
    @SerializedName("type") val type: String? = null,
    @SerializedName("description") val description: String? = null,
    @SerializedName("release_date") val releaseDate: String? = null,
    @SerializedName("duration") val duration: String? = null,
    @SerializedName("imdb_rating") val imdbRating: String? = null,
    @SerializedName("genre") val genre: String? = null,
    @SerializedName("country") val country: String? = null,
    @SerializedName("language") val language: String? = null,
    @SerializedName("cover") val cover: String? = null,
    @SerializedName("detail_path") val detailPath: String? = null,
    @SerializedName("dubs") val dubs: List<DubOption>? = null,
    @SerializedName("seasons") val seasons: List<SeasonInfo>? = null
) {
    val isSeries: Boolean
        get() = subjectType == 2 ||
            type.equals("Series", ignoreCase = true) ||
            type.equals("TV", ignoreCase = true) ||
            type.equals("Anime", ignoreCase = true) ||
            !seasons.isNullOrEmpty() ||
            subjectId?.startsWith("tmdb:tv:") == true ||
            (subjectId?.startsWith("anilist:") == true && !type.equals("Movie", ignoreCase = true))
}

data class DubOption(
    @SerializedName("subject_id") val subjectId: String? = null,
    @SerializedName("lang_name") val langName: String? = null,
    @SerializedName("language") val language: String? = null
) {
    val displayName: String
        get() = langName?.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
            ?: language?.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }?.uppercase()
            ?: "Audio"
}

// ---------- /episodes/{subject_id} ----------
data class EpisodesResponse(
    @SerializedName("subject_id") val subjectId: String? = null,
    @SerializedName("seasons") val seasons: List<SeasonInfo> = emptyList()
)

data class SeasonInfo(
    @SerializedName("season") val season: Int = 1,
    @SerializedName("episode_count") val episodeCount: Int = 0,
    @SerializedName("resolutions") val resolutions: List<SeasonResolution>? = null,
    @SerializedName("season_name") val seasonName: String? = null,
    @SerializedName("subject_id") val subjectId: String? = null
)

data class SeasonResolution(
    @SerializedName("resolution") val resolution: Int = 0,
    @SerializedName("epNum") val epNum: Int = 0
)

// ---------- /api/stream/{subject_id} ----------
data class StreamResponse(
    @SerializedName("subject_id") val subjectId: String? = null,
    @SerializedName("season") val season: Int = 0,
    @SerializedName("episode") val episode: Int = 0,
    @SerializedName("count") val count: Int = 0,
    @SerializedName("streams") val streams: List<StreamSource> = emptyList()
)

data class StreamSource(
    @SerializedName("source") val source: String? = null,
    @SerializedName("format") val format: String? = null,
    @SerializedName("quality") val quality: String? = null,
    @SerializedName("quality_value") val qualityValue: Int = 0,
    @SerializedName("resolution_tag") val resolutionTag: String? = null,
    @SerializedName("url") val url: String? = null,
    @SerializedName("size_mb") val sizeMb: Double = 0.0,
    @SerializedName("codec") val codec: String? = null,
    @SerializedName("duration_sec") val durationSec: Int? = null,
    @SerializedName("cookie") val cookie: String? = null,
    @SerializedName("headers") val headers: Map<String, String>? = null
) {
    val normalizedQualityLabel: String
        get() = when {
            qualityValue > 0 -> "${qualityValue}p"
            !quality.isNullOrBlank() -> quality
            else -> "Default"
        }

    val isDash: Boolean
        get() = format.equals("DASH", ignoreCase = true) ||
            (url?.contains(".mpd", ignoreCase = true) == true)

    val isHls: Boolean
        get() = format.equals("HLS", ignoreCase = true) ||
            (url?.contains(".m3u8", ignoreCase = true) == true)

    val isStubStream: Boolean
        get() {
            val u = url.orEmpty().lowercase()
            if (u.contains("please_update") || u.contains("update_app") || u.contains("b164fbfb4347792950bdfbfb563d39d9")) {
                return true
            }
            if (u.contains("macdn.aoneroom.com") && (durationSec ?: 0) in 1..35 && sizeMb in 0.01..2.0) {
                return true
            }
            return false
        }

    val cdnHost: String
        get() = try {
            java.net.URI(url.orEmpty()).host.orEmpty().lowercase()
        } catch (_: Throwable) {
            ""
        }
}

// ---------- /api/stream/{subject_id}/sources & /vlc ----------
data class StreamSourcesResponse(
    @SerializedName("subject_id") val subjectId: String? = null,
    @SerializedName("season") val season: Int = 0,
    @SerializedName("episode") val episode: Int = 0,
    @SerializedName("count") val count: Int = 0,
    @SerializedName("recommended") val recommended: NormalizedStreamSource? = null,
    @SerializedName("sources") val sources: List<NormalizedStreamSource> = emptyList(),
    @SerializedName("playback_notes") val playbackNotes: Map<String, String>? = null
)

data class VlcSourcesResponse(
    @SerializedName("subject_id") val subjectId: String? = null,
    @SerializedName("season") val season: Int = 0,
    @SerializedName("episode") val episode: Int = 0,
    @SerializedName("count") val count: Int = 0,
    @SerializedName("sources") val sources: List<NormalizedStreamSource> = emptyList(),
    @SerializedName("note") val note: String? = null
)

data class NormalizedStreamSource(
    @SerializedName("source") val source: String? = null,
    @SerializedName("format") val format: String? = null,
    @SerializedName("quality") val quality: String? = null,
    @SerializedName("quality_value") val qualityValue: Int = 0,
    @SerializedName("resolution_tag") val resolutionTag: String? = null,
    @SerializedName("url") val url: String? = null,
    @SerializedName("size_mb") val sizeMb: Double = 0.0,
    @SerializedName("codec") val codec: String? = null,
    @SerializedName("duration_sec") val durationSec: Int? = null,
    @SerializedName("cookie") val cookie: String? = null,
    @SerializedName("headers") val headers: Map<String, String>? = null,
    @SerializedName("format_family") val formatFamily: String? = null,
    @SerializedName("codec_family") val codecFamily: String? = null,
    @SerializedName("direct_playback") val directPlayback: Boolean = false
) {
    fun toStreamSource(): StreamSource = StreamSource(
        source = source,
        format = format,
        quality = quality,
        qualityValue = qualityValue,
        resolutionTag = resolutionTag,
        url = url,
        sizeMb = sizeMb,
        codec = codec,
        durationSec = durationSec,
        cookie = cookie,
        headers = headers
    )
}

// ---------- /api/stream/{subject_id}/captions ----------
data class CaptionsResponse(
    @SerializedName("subject_id") val subjectId: String? = null,
    @SerializedName("season") val season: Int = 0,
    @SerializedName("episode") val episode: Int = 0,
    @SerializedName("count") val count: Int = 0,
    @SerializedName("captions") val captions: List<CaptionTrack> = emptyList()
)

data class CaptionTrack(
    @SerializedName("id") val id: String? = null,
    @SerializedName("language") val language: String? = null,
    @SerializedName("code") val code: String? = null,
    @SerializedName("url") val url: String? = null,
    @SerializedName("size") val size: String? = null
)

// ---------- /api/stream/{subject_id}/diagnostics ----------
data class DiagnosticsResponse(
    @SerializedName("subject_id") val subjectId: String? = null,
    @SerializedName("season") val season: Int = 0,
    @SerializedName("episode") val episode: Int = 0,
    @SerializedName("checked") val checked: Int = 0,
    @SerializedName("results") val results: List<DiagnosticResult> = emptyList(),
    @SerializedName("note") val note: String? = null
)

data class DiagnosticResult(
    @SerializedName("index") val index: Int = 0,
    @SerializedName("quality") val quality: String? = null,
    @SerializedName("format") val format: String? = null,
    @SerializedName("codec") val codec: String? = null,
    @SerializedName("host") val host: String? = null,
    @SerializedName("status") val status: Int? = null,
    @SerializedName("content_type") val contentType: String? = null,
    @SerializedName("accept_ranges") val acceptRanges: String? = null,
    @SerializedName("range_supported") val rangeSupported: Boolean = false,
    @SerializedName("cors") val cors: String? = null,
    @SerializedName("playable_candidate") val playableCandidate: Boolean = false,
    @SerializedName("error") val error: String? = null
)

// ---------- /health ----------
data class HealthResponse(
    @SerializedName("status") val status: String? = null,
    @SerializedName("service") val service: String? = null,
    @SerializedName("version") val version: String? = null,
    @SerializedName("features") val features: List<String>? = null
)

// ---------- Unified UI Domain Models ----------
data class MediaSummary(
    val subjectId: String,
    val title: String,
    val posterUrl: String,
    val backdropUrl: String = "",
    val rating: String = "",
    val year: String = "",
    val isSeries: Boolean = false,
    val genre: String = "",
    val detailPath: String? = null,
    val description: String = "",
    val episodeCount: Int? = null,
    val alternateTitle: String? = null,
    val country: String = "",
    val languageBadge: String = ""
)

enum class HomeSectionStyle {
    STANDARD_POSTER,
    TOP_RANKED,
    WIDE_BACKDROP
}

data class HomeFeedSection(
    val title: String,
    val items: List<MediaSummary>,
    val subtitle: String? = null,
    val style: HomeSectionStyle = HomeSectionStyle.STANDARD_POSTER,
    val genreFilter: String? = null
)

data class HomeFeed(
    val heroItems: List<MediaSummary>,
    val sections: List<HomeFeedSection>
)
