package com.example.player

import android.content.Context
import android.net.Uri
import com.example.data.network.MovieBoxApiClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.util.Locale
import java.util.regex.Pattern

object SubtitleDelayProcessor {

    private val SRT_TIMESTAMP_PATTERN = Pattern.compile(
        "(\\d{2}):(\\d{2}):(\\d{2})[,.](\\d{3})\\s*-->\\s*(\\d{2}):(\\d{2}):(\\d{2})[,.](\\d{3})"
    )

    /**
     * Downloads and validates an external subtitle file via OkHttp (even when [delayMs] == 0)
     * and applies [delayMs] offset when non-zero, returning a local cached file Uri.
     * Pre-validating prevents HTTP 404/426 subtitle URLs from failing ExoPlayer's MergingMediaSource.
     */
    suspend fun prepareSubtitleUri(
        context: Context,
        remoteUrl: String,
        delayMs: Long
    ): Result<Pair<Uri, Boolean>> = withContext(Dispatchers.IO) {
        val isVtt = remoteUrl.contains(".vtt", ignoreCase = true)
        try {
            val request = Request.Builder()
                .url(remoteUrl)
                .header("User-Agent", "Mozilla/5.0")
                .header("Referer", "https://123moviesfree.club/")
                .build()
            MovieBoxApiClient.streamingOkHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("Subtitle HTTP ${response.code}"))
                }
                val rawText = response.body?.string().orEmpty()
                if (rawText.isBlank()) {
                    return@withContext Result.failure(IllegalStateException("Subtitle file was empty"))
                }
                val detectedVtt = isVtt || rawText.trimStart().startsWith("WEBVTT")
                val outputText = if (delayMs == 0L) {
                    rawText
                } else {
                    shiftTimestamps(rawText, delayMs, isVtt = detectedVtt)
                }
                val subDir = File(context.cacheDir, "subs_shifted").apply { mkdirs() }
                subDir.listFiles()?.forEach { if (System.currentTimeMillis() - it.lastModified() > 3600_000L) it.delete() }
                val ext = if (detectedVtt) "vtt" else "srt"
                val outFile = File(subDir, "sub_${remoteUrl.hashCode()}_${delayMs}.$ext")
                outFile.writeText(outputText)
                Result.success(Uri.fromFile(outFile) to detectedVtt)
            }
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    internal fun shiftTimestamps(content: String, delayMs: Long, isVtt: Boolean): String {
        val sep = if (isVtt) '.' else ','
        val matcher = SRT_TIMESTAMP_PATTERN.matcher(content)
        val sb = StringBuffer()
        while (matcher.find()) {
            val startMs = toMillis(
                matcher.group(1)!!.toLong(),
                matcher.group(2)!!.toLong(),
                matcher.group(3)!!.toLong(),
                matcher.group(4)!!.toLong()
            ) + delayMs
            val endMs = toMillis(
                matcher.group(5)!!.toLong(),
                matcher.group(6)!!.toLong(),
                matcher.group(7)!!.toLong(),
                matcher.group(8)!!.toLong()
            ) + delayMs
            val replacement = "${formatMillis(startMs.coerceAtLeast(0L), sep)} --> ${formatMillis(endMs.coerceAtLeast(0L), sep)}"
            matcher.appendReplacement(sb, replacement)
        }
        matcher.appendTail(sb)
        return sb.toString()
    }

    private fun toMillis(h: Long, m: Long, s: Long, ms: Long): Long =
        ((h * 3600L) + (m * 60L) + s) * 1000L + ms

    private fun formatMillis(totalMs: Long, msSep: Char): String {
        val h = totalMs / 3_600_000L
        val m = (totalMs % 3_600_000L) / 60_000L
        val s = (totalMs % 60_000L) / 1_000L
        val ms = totalMs % 1_000L
        return String.format(Locale.US, "%02d:%02d:%02d%c%03d", h, m, s, msSep, ms)
    }
}
