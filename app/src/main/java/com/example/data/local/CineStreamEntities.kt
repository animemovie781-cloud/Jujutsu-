package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "watchlist")
data class WatchlistEntity(
    @PrimaryKey val subjectId: String,
    val title: String,
    val posterUrl: String,
    val rating: String = "",
    val year: String = "",
    val isSeries: Boolean = false,
    val genre: String = "",
    val addedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "watch_history")
data class WatchHistoryEntity(
    @PrimaryKey val historyId: String, // subjectId or "${subjectId}_S${season}_E${episode}"
    val subjectId: String,
    val title: String,
    val posterUrl: String,
    val isSeries: Boolean,
    val season: Int,
    val episode: Int,
    val positionMs: Long,
    val durationMs: Long,
    val lastWatchedAt: Long = System.currentTimeMillis()
) {
    val progressFraction: Float
        get() = if (durationMs > 0L) {
            (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
}

@Entity(tableName = "search_history")
data class SearchHistoryEntity(
    @PrimaryKey val query: String,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "user_preferences")
data class UserPreferenceEntity(
    @PrimaryKey val subjectId: String,
    val preferredQuality: String? = null,
    val preferredAudioSubjectId: String? = null,
    val preferredSubtitleCode: String? = null,
    val updatedAt: Long = System.currentTimeMillis()
)

object DownloadStatus {
    const val QUEUED = "QUEUED"
    const val PREPARING = "PREPARING"
    const val DOWNLOADING = "DOWNLOADING"
    const val PAUSED = "PAUSED"
    const val COMPLETED = "COMPLETED"
    const val FAILED = "FAILED"
}

@Entity(tableName = "downloads")
data class DownloadItemEntity(
    @PrimaryKey val downloadId: String,
    val rootSubjectId: String,
    val streamSubjectId: String,
    val title: String,
    val posterUrl: String,
    val isSeries: Boolean,
    val season: Int,
    val episode: Int,
    val status: String = DownloadStatus.QUEUED,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val qualityLabel: String = "1080p",
    val streamUrl: String = "",
    val localPath: String = "",
    val errorMessage: String? = null,
    val addedAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    val progressFraction: Float
        get() = when {
            status == DownloadStatus.COMPLETED -> 1f
            totalBytes > 0L -> (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
            else -> 0f
        }

    val isActive: Boolean
        get() = status == DownloadStatus.QUEUED ||
            status == DownloadStatus.PREPARING ||
            status == DownloadStatus.DOWNLOADING

    val episodeDisplayLabel: String
        get() = when {
            !isSeries -> "Movie"
            season > 1 -> "S${season} E${episode}"
            else -> "E${episode}"
        }
}
