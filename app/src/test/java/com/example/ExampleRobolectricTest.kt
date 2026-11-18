package com.example

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.CineStreamDatabase
import com.example.data.local.DownloadItemEntity
import com.example.data.local.DownloadStatus
import com.example.data.local.SearchHistoryEntity
import com.example.data.local.WatchHistoryEntity
import com.example.data.local.WatchlistEntity
import com.example.player.VideoCacheManager
import com.example.ui.screens.formatDownloadBytes
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `app name matches CineStream`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("CineStream", appName)
    }

    @Test
    fun `room database persists watchlist history and search`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, CineStreamDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val dao = db.cineStreamDao()

        dao.upsertWatchlist(
            WatchlistEntity(
                subjectId = "8906247916759695608",
                title = "Avatar",
                posterUrl = "https://example.com/avatar.jpg",
                rating = "7.9",
                year = "2009",
                isSeries = false
            )
        )
        assertTrue(dao.observeIsInWatchlist("8906247916759695608").first())

        dao.upsertWatchHistory(
            WatchHistoryEntity(
                historyId = "5074096615720375064_S1_E1",
                subjectId = "5074096615720375064",
                title = "The Rings of Power",
                posterUrl = "https://example.com/lotr.jpg",
                isSeries = true,
                season = 1,
                episode = 1,
                positionMs = 120_000L,
                durationMs = 3_600_000L
            )
        )
        val latest = dao.getLatestHistoryForSubject("5074096615720375064")
        assertEquals(120_000L, latest?.positionMs)

        dao.upsertSearchQuery(SearchHistoryEntity(query = "Avatar"))
        assertEquals("Avatar", dao.observeSearchHistory().first().first().query)

        db.close()
    }

    @Test
    fun `video cache key strips signed query tokens`() {
        val uri1 = Uri.parse("https://bcdnxw.hakunaymatata.com/resource/abc.mp4?sign=111&t=123")
        val uri2 = Uri.parse("https://bcdnxw.hakunaymatata.com/resource/abc.mp4?sign=999&t=456")
        assertEquals(VideoCacheManager.getCacheKey(uri1), VideoCacheManager.getCacheKey(uri2))
    }

    @Test
    fun `zangetsu tmdb parser maps movie tv and skips person entries`() {
        val arr = org.json.JSONArray(
            """
            [
              {
                "id": 101,
                "media_type": "movie",
                "title": "Dune: Part Two",
                "poster_path": "/dune.jpg",
                "backdrop_path": "/dune_bg.jpg",
                "vote_average": 8.4,
                "release_date": "2024-02-27",
                "genre_ids": [878, 12],
                "overview": "Sci-fi epic"
              },
              {
                "id": 202,
                "media_type": "tv",
                "name": "Solo Leveling",
                "poster_path": "/solo.jpg",
                "vote_average": 8.7,
                "first_air_date": "2024-01-07",
                "genre_ids": [16, 10759],
                "overview": "Hunter action"
              },
              {
                "id": 303,
                "media_type": "person",
                "name": "Actor Name"
              }
            ]
            """.trimIndent()
        )
        val parsed = com.example.data.network.ZangetsuTmdbService.parseTmdbItems(arr, forcedTv = null)
        assertEquals(2, parsed.size)
        assertEquals("tmdb:movie:101", parsed[0].subjectId)
        assertEquals("Dune: Part Two", parsed[0].title)
        assertEquals("2024", parsed[0].year)
        assertEquals("8.4", parsed[0].rating)
        assertEquals("Sci-Fi, Adventure", parsed[0].genre)
        assertEquals(false, parsed[0].isSeries)

        assertEquals("tmdb:tv:202", parsed[1].subjectId)
        assertEquals("Solo Leveling", parsed[1].title)
        assertEquals(true, parsed[1].isSeries)
        assertEquals("Animation, Action & Adventure", parsed[1].genre)
    }

    @Test
    fun `zangetsu anilist parser maps anime metadata and episode count`() {
        val arr = org.json.JSONArray(
            """
            [
              {
                "id": 21,
                "episodes": 1180,
                "averageScore": 88,
                "seasonYear": 1999,
                "genres": ["Action", "Adventure", "Fantasy"],
                "bannerImage": "https://s4.anilist.co/banner.jpg",
                "description": "<b>Straw Hat</b> pirate crew",
                "coverImage": {"extraLarge": "https://s4.anilist.co/poster.jpg"},
                "title": {"english": "ONE PIECE", "romaji": "ONE PIECE"}
              }
            ]
            """.trimIndent()
        )
        val parsed = com.example.data.network.ZangetsuAniListService.parseMediaArray(arr)
        assertEquals(1, parsed.size)
        assertEquals("anilist:21", parsed[0].subjectId)
        assertEquals("ONE PIECE", parsed[0].title)
        assertEquals(1180, parsed[0].episodeCount)
        assertEquals("8.8", parsed[0].rating)
        assertEquals("Action, Adventure, Fantasy", parsed[0].genre)
        assertEquals("Straw Hat pirate crew", parsed[0].description)
        assertEquals(true, parsed[0].isSeries)
    }

    @Test
    fun `zangetsu anilist parser derives ongoing episodes from nextAiringEpisode and detects movies`() {
        val arr = org.json.JSONArray(
            """
            [
              {
                "id": 21,
                "format": "TV",
                "episodes": null,
                "nextAiringEpisode": {"episode": 1123},
                "averageScore": 88,
                "seasonYear": 1999,
                "genres": ["Action", "Adventure"],
                "title": {"english": "ONE PIECE", "romaji": "ONE PIECE"}
              },
              {
                "id": 199,
                "format": "MOVIE",
                "episodes": 1,
                "averageScore": 86,
                "seasonYear": 2001,
                "genres": ["Fantasy"],
                "title": {"english": "Spirited Away", "romaji": "Sen to Chihiro"}
              }
            ]
            """.trimIndent()
        )
        val parsed = com.example.data.network.ZangetsuAniListService.parseMediaArray(arr)
        assertEquals(2, parsed.size)
        assertEquals(1122, parsed[0].episodeCount)
        assertEquals(true, parsed[0].isSeries)
        assertEquals(false, parsed[1].isSeries)
    }

    @Test
    fun `downloads dao persists episodes and formats download bytes`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, CineStreamDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val dao = db.cineStreamDao()

        val ep1 = DownloadItemEntity(
            downloadId = "show_1_S1_E1",
            rootSubjectId = "show_1",
            streamSubjectId = "show_1",
            title = "GROTESQQQUE",
            posterUrl = "https://example.com/poster.jpg",
            isSeries = true,
            season = 1,
            episode = 1,
            status = DownloadStatus.COMPLETED,
            downloadedBytes = 15_728_640L,
            totalBytes = 15_728_640L,
            localPath = "file:///tmp/ep1.mp4"
        )
        val ep2 = DownloadItemEntity(
            downloadId = "show_1_S1_E2",
            rootSubjectId = "show_1",
            streamSubjectId = "show_1",
            title = "GROTESQQQUE",
            posterUrl = "https://example.com/poster.jpg",
            isSeries = true,
            season = 1,
            episode = 2,
            status = DownloadStatus.FAILED,
            errorMessage = "Resolve failed"
        )

        dao.upsertDownload(ep1)
        dao.upsertDownload(ep2)

        val all = dao.observeDownloads().first()
        assertEquals(2, all.size)
        assertEquals("E1", ep1.episodeDisplayLabel)
        assertEquals(1f, ep1.progressFraction)
        assertEquals("show_1_S1_E1", dao.getCompletedDownload("show_1", 1, 1)?.downloadId)
        assertEquals(null, dao.getCompletedDownload("show_1", 1, 2))
        assertEquals("0 B", formatDownloadBytes(0L))
        assertEquals("15.0 MB", formatDownloadBytes(15_728_640L))

        dao.deleteDownloadsForSubject("show_1")
        assertTrue(dao.observeDownloads().first().isEmpty())
        db.close()
    }
}
