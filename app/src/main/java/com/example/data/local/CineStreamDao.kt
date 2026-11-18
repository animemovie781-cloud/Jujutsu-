package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface CineStreamDao {

    // Watchlist
    @Query("SELECT * FROM watchlist ORDER BY addedAt DESC")
    fun observeWatchlist(): Flow<List<WatchlistEntity>>

    @Query("SELECT EXISTS(SELECT 1 FROM watchlist WHERE subjectId = :subjectId)")
    fun observeIsInWatchlist(subjectId: String): Flow<Boolean>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWatchlist(item: WatchlistEntity)

    @Query("DELETE FROM watchlist WHERE subjectId = :subjectId")
    suspend fun deleteFromWatchlist(subjectId: String)

    // Watch History & Playback Progress
    @Query("SELECT * FROM watch_history ORDER BY lastWatchedAt DESC")
    fun observeWatchHistory(): Flow<List<WatchHistoryEntity>>

    @Query("SELECT * FROM watch_history WHERE subjectId = :subjectId ORDER BY lastWatchedAt DESC LIMIT 1")
    suspend fun getLatestHistoryForSubject(subjectId: String): WatchHistoryEntity?

    @Query("SELECT * FROM watch_history WHERE historyId = :historyId LIMIT 1")
    suspend fun getHistoryById(historyId: String): WatchHistoryEntity?

    @Query("SELECT * FROM watch_history WHERE subjectId = :subjectId")
    fun observeSubjectHistory(subjectId: String): Flow<List<WatchHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWatchHistory(entry: WatchHistoryEntity)

    @Query("DELETE FROM watch_history WHERE historyId = :historyId")
    suspend fun deleteWatchHistoryById(historyId: String)

    @Query("DELETE FROM watch_history")
    suspend fun clearWatchHistory()

    // Search History
    @Query("SELECT * FROM search_history ORDER BY timestamp DESC LIMIT 20")
    fun observeSearchHistory(): Flow<List<SearchHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSearchQuery(entry: SearchHistoryEntity)

    @Query("DELETE FROM search_history WHERE query = :query")
    suspend fun deleteSearchQuery(query: String)

    @Query("DELETE FROM search_history")
    suspend fun clearSearchHistory()

    // Per-title user preferences
    @Query("SELECT * FROM user_preferences WHERE subjectId = :subjectId LIMIT 1")
    suspend fun getUserPreference(subjectId: String): UserPreferenceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertUserPreference(pref: UserPreferenceEntity)

    // Offline Downloads
    @Query("SELECT * FROM downloads ORDER BY addedAt DESC")
    fun observeDownloads(): Flow<List<DownloadItemEntity>>

    @Query("SELECT * FROM downloads WHERE rootSubjectId = :rootSubjectId ORDER BY season ASC, episode ASC")
    fun observeDownloadsForSubject(rootSubjectId: String): Flow<List<DownloadItemEntity>>

    @Query("SELECT * FROM downloads")
    suspend fun getAllDownloadsOnce(): List<DownloadItemEntity>

    @Query("SELECT * FROM downloads WHERE downloadId = :downloadId LIMIT 1")
    suspend fun getDownloadById(downloadId: String): DownloadItemEntity?

    @Query(
        "SELECT * FROM downloads WHERE (rootSubjectId = :subjectId OR streamSubjectId = :subjectId) " +
            "AND season = :season AND episode = :episode AND status = 'COMPLETED' LIMIT 1"
    )
    suspend fun getCompletedDownload(subjectId: String, season: Int, episode: Int): DownloadItemEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDownload(item: DownloadItemEntity)

    @Query("DELETE FROM downloads WHERE downloadId = :downloadId")
    suspend fun deleteDownloadById(downloadId: String)

    @Query("DELETE FROM downloads WHERE rootSubjectId = :rootSubjectId")
    suspend fun deleteDownloadsForSubject(rootSubjectId: String)
}
