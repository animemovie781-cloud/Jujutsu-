package com.example.player

import android.content.Context
import android.net.Uri
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import java.io.File

@UnstableApi
object VideoCacheManager {
    private const val MAX_CACHE_BYTES = 300L * 1024 * 1024

    @Volatile
    private var simpleCache: SimpleCache? = null

    @Synchronized
    fun getCache(context: Context): SimpleCache {
        if (simpleCache == null) {
            val cacheDir = File(context.cacheDir, "media_video_cache")
            val evictor = LeastRecentlyUsedCacheEvictor(MAX_CACHE_BYTES)
            val databaseProvider = StandaloneDatabaseProvider(context.applicationContext)
            simpleCache = SimpleCache(cacheDir, evictor, databaseProvider)
        }
        return simpleCache!!
    }

    /**
     * Token-agnostic cache key matching Anime- reference architecture:
     * strips signed query tokens (?sign=, ?t=, ?Policy=) so seeks and reloads hit cache.
     */
    fun getCacheKey(uri: Uri): String {
        val path = uri.path ?: ""
        return if (uri.scheme != null && uri.authority != null && path.isNotEmpty()) {
            "${uri.scheme}://${uri.authority}$path"
        } else {
            uri.toString()
        }
    }

    @Synchronized
    fun getCacheSizeMb(context: Context): Double {
        val dir = File(context.cacheDir, "media_video_cache")
        if (!dir.exists()) return 0.0
        val bytes = dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        return bytes / (1024.0 * 1024.0)
    }

    @Synchronized
    fun clearVideoCache(context: Context) {
        try {
            simpleCache?.release()
            simpleCache = null
            File(context.cacheDir, "media_video_cache").deleteRecursively()
        } catch (_: Throwable) {
        }
    }
}
