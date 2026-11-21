package com.example.update

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.example.BuildConfig
import com.example.data.network.MovieBoxApiClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.util.Locale

data class GitHubReleaseInfo(
    val tagName: String,
    val versionName: String,
    val releaseTitle: String,
    val changelog: String,
    val htmlUrl: String,
    val apkDownloadUrl: String?,
    val apkFileName: String?,
    val apkSizeBytes: Long = 0L
)

sealed interface AppUpdateDownloadState {
    data object Idle : AppUpdateDownloadState
    data class Downloading(
        val progressPercent: Int,
        val downloadedBytes: Long,
        val totalBytes: Long
    ) : AppUpdateDownloadState
    data class Completed(
        val savedFileName: String,
        val savedLocationLabel: String,
        val localUri: Uri?,
        val releaseHtmlUrl: String
    ) : AppUpdateDownloadState
    data class Error(val message: String) : AppUpdateDownloadState
}

data class AppUpdateUiState(
    val isChecking: Boolean = false,
    val availableRelease: GitHubReleaseInfo? = null,
    val showDialog: Boolean = false,
    val downloadState: AppUpdateDownloadState = AppUpdateDownloadState.Idle,
    val statusMessage: String? = null,
    val configuredRepo: String = ""
)

object AppUpdateManager {

    /**
     * Public GitHub repository hosting official CineStream Releases & APK assets (`owner/repo`).
     * Takes precedence over private source CI repos, and can be overridden anytime in Settings -> App Updates.
     */
    const val DEFAULT_GITHUB_REPO: String = "animemovie781-cloud/CineStream-Releases"

    fun resolveEffectiveRepo(userOverride: String): String {
        val fromUser = normalizeGitHubRepo(userOverride)
        if (!fromUser.isNullOrBlank()) return fromUser
        val fromDefault = normalizeGitHubRepo(DEFAULT_GITHUB_REPO)
        if (!fromDefault.isNullOrBlank()) return fromDefault
        return normalizeGitHubRepo(BuildConfig.GITHUB_UPDATE_REPO).orEmpty()
    }

    /**
     * Accepts `owner/repo`, `https://github.com/owner/repo`, `github.com/owner/repo.git`, etc.
     * Returns normalized `owner/repo` or null if invalid.
     */
    fun normalizeGitHubRepo(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return null
        val stripped = trimmed
            .removePrefix("https://")
            .removePrefix("http://")
            .removePrefix("www.")
            .removePrefix("github.com/")
            .removeSuffix("/")
            .removeSuffix(".git")
        val parts = stripped.split("/").filter { it.isNotBlank() }
        if (parts.size < 2) return null
        val owner = parts[0]
        val repo = parts[1]
        val validSegment = Regex("^[A-Za-z0-9_.-]+$")
        if (!validSegment.matches(owner) || !validSegment.matches(repo)) return null
        return "$owner/$repo"
    }

    fun normalizeVersion(raw: String): String {
        return raw.trim()
            .removePrefix("v")
            .removePrefix("V")
            .trim()
    }

    /**
     * Semantic version comparator (e.g. `2.3.6` > `1.0`, `1.10` > `1.9`, `1.0.1` > `1.0`).
     */
    fun isNewerVersion(remoteVersion: String, currentVersion: String): Boolean {
        val remoteParts = parseNumericVersionParts(remoteVersion)
        val currentParts = parseNumericVersionParts(currentVersion)
        if (remoteParts.isEmpty()) return false
        val maxLen = maxOf(remoteParts.size, currentParts.size)
        for (i in 0 until maxLen) {
            val r = remoteParts.getOrElse(i) { 0 }
            val c = currentParts.getOrElse(i) { 0 }
            if (r != c) return r > c
        }
        return false
    }

    private fun parseNumericVersionParts(version: String): List<Int> {
        val core = normalizeVersion(version)
            .substringBefore('-')
            .substringBefore('+')
        return core.split('.')
            .mapNotNull { seg -> seg.filter { it.isDigit() }.toIntOrNull() }
    }

    suspend fun fetchLatestRelease(repoSlug: String): Result<GitHubReleaseInfo> = withContext(Dispatchers.IO) {
        val normalizedRepo = normalizeGitHubRepo(repoSlug)
            ?: return@withContext Result.failure(IllegalArgumentException("Invalid GitHub repository. Use owner/repo."))

        try {
            val latestJson = requestJson("https://api.github.com/repos/$normalizedRepo/releases/latest")
            val releaseObj: JSONObject = if (latestJson != null) {
                JSONObject(latestJson)
            } else {
                // Fallback to /releases list if only pre-releases exist
                val listJson = requestJson("https://api.github.com/repos/$normalizedRepo/releases?per_page=5")
                    ?: return@withContext Result.failure(IllegalStateException("No GitHub Releases found for $normalizedRepo."))
                val arr = JSONArray(listJson)
                var chosen: JSONObject? = null
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    if (!item.optBoolean("draft", false)) {
                        chosen = item
                        break
                    }
                }
                chosen ?: return@withContext Result.failure(IllegalStateException("No published release found for $normalizedRepo."))
            }

            val tagName = releaseObj.optString("tag_name").trim()
            if (tagName.isBlank()) {
                return@withContext Result.failure(IllegalStateException("Release tag is missing."))
            }
            val versionName = normalizeVersion(tagName)
            val releaseTitle = releaseObj.optString("name").takeUnless { it.isBlank() || it == "null" }?.trim()
                ?: "CineStream $versionName"
            val body = releaseObj.optString("body").takeUnless { it == "null" }.orEmpty().trim()
            val htmlUrl = releaseObj.optString("html_url").takeUnless { it.isBlank() || it == "null" }
                ?: "https://github.com/$normalizedRepo/releases/latest"

            // Pick the best APK asset from GitHub Release assets
            val assets = releaseObj.optJSONArray("assets")
            var bestApkUrl: String? = null
            var bestApkName: String? = null
            var bestApkSize = 0L
            var bestScore = -1

            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val name = asset.optString("name").trim()
                    val dlUrl = asset.optString("browser_download_url").trim()
                    if (!name.lowercase(Locale.US).endsWith(".apk") || dlUrl.isBlank()) continue
                    val lower = name.lowercase(Locale.US)
                    var score = 10
                    if (lower.contains("release")) score += 8
                    if (lower.contains("universal") || lower.contains("arm64")) score += 5
                    if (lower.contains("debug")) score -= 2
                    if (score > bestScore) {
                        bestScore = score
                        bestApkUrl = dlUrl
                        bestApkName = name
                        bestApkSize = asset.optLong("size", 0L)
                    }
                }
            }

            Result.success(
                GitHubReleaseInfo(
                    tagName = tagName,
                    versionName = versionName,
                    releaseTitle = releaseTitle,
                    changelog = body,
                    htmlUrl = htmlUrl,
                    apkDownloadUrl = bestApkUrl,
                    apkFileName = bestApkName,
                    apkSizeBytes = bestApkSize
                )
            )
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    private fun requestJson(url: String): String? {
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .header("User-Agent", "CineStream-Android/${BuildConfig.VERSION_NAME}")
            .build()
        MovieBoxApiClient.okHttpClient.newCall(req).execute().use { resp ->
            if (resp.code == 404) return null
            if (!resp.isSuccessful) {
                val hint = when (resp.code) {
                    403 -> "GitHub API rate limit reached. Try again shortly."
                    else -> "GitHub returned HTTP ${resp.code}."
                }
                throw IllegalStateException(hint)
            }
            return resp.body?.string()
        }
    }

    /**
     * Downloads the release APK into the device Downloads folder without requiring
     * broad storage or REQUEST_INSTALL_PACKAGES permissions.
     */
    suspend fun downloadReleaseApk(
        context: Context,
        release: GitHubReleaseInfo,
        onProgress: (percent: Int, downloaded: Long, total: Long) -> Unit
    ): Result<AppUpdateDownloadState.Completed> = withContext(Dispatchers.IO) {
        val downloadUrl = release.apkDownloadUrl
            ?: return@withContext Result.failure(IllegalStateException("No APK asset attached to this release."))

        val safeFileName = (release.apkFileName ?: "CineStream-v${release.versionName}.apk")
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .let { if (it.endsWith(".apk", ignoreCase = true)) it else "$it.apk" }

        var insertedMediaUri: Uri? = null
        var outputStream: OutputStream? = null

        try {
            val req = Request.Builder()
                .url(downloadUrl)
                .header("Accept", "application/octet-stream")
                .header("User-Agent", "CineStream-Android/${BuildConfig.VERSION_NAME}")
                .build()

            MovieBoxApiClient.okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("Download failed (HTTP ${resp.code})."))
                }
                val body = resp.body
                    ?: return@withContext Result.failure(IllegalStateException("Empty download response."))
                val totalBytes = body.contentLength().takeIf { it > 0L } ?: release.apkSizeBytes

                val locationLabel: String
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.Downloads.DISPLAY_NAME, safeFileName)
                        put(MediaStore.Downloads.MIME_TYPE, "application/vnd.android.package-archive")
                        put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                        put(MediaStore.Downloads.IS_PENDING, 1)
                    }
                    val resolver = context.contentResolver
                    val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                        ?: return@withContext Result.failure(IllegalStateException("Unable to create file in Downloads."))
                    insertedMediaUri = uri
                    outputStream = resolver.openOutputStream(uri)
                        ?: return@withContext Result.failure(IllegalStateException("Unable to open Downloads output stream."))
                    locationLabel = "Downloads/$safeFileName"
                } else {
                    val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                        ?: File(context.cacheDir, "updates").apply { mkdirs() }
                    val outFile = File(dir, safeFileName)
                    outputStream = FileOutputStream(outFile)
                    insertedMediaUri = Uri.fromFile(outFile)
                    locationLabel = "Downloads/$safeFileName"
                }

                val buffer = ByteArray(16 * 1024)
                var downloaded = 0L
                var lastReportedPct = -1

                body.byteStream().use { input ->
                    outputStream!!.use { out ->
                        while (true) {
                            if (!isActive) {
                                throw java.util.concurrent.CancellationException("Download cancelled")
                            }
                            val read = input.read(buffer)
                            if (read == -1) break
                            out.write(buffer, 0, read)
                            downloaded += read
                            val pct = if (totalBytes > 0L) {
                                ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 100)
                            } else {
                                0
                            }
                            if (pct != lastReportedPct) {
                                lastReportedPct = pct
                                onProgress(pct, downloaded, totalBytes)
                            }
                        }
                        out.flush()
                    }
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && insertedMediaUri != null) {
                    val doneValues = ContentValues().apply {
                        put(MediaStore.Downloads.IS_PENDING, 0)
                    }
                    context.contentResolver.update(insertedMediaUri!!, doneValues, null, null)
                }

                onProgress(100, downloaded, totalBytes.coerceAtLeast(downloaded))

                Result.success(
                    AppUpdateDownloadState.Completed(
                        savedFileName = safeFileName,
                        savedLocationLabel = locationLabel,
                        localUri = insertedMediaUri,
                        releaseHtmlUrl = release.htmlUrl
                    )
                )
            }
        } catch (t: Throwable) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && insertedMediaUri != null) {
                runCatching { context.contentResolver.delete(insertedMediaUri!!, null, null) }
            }
            Result.failure(t)
        }
    }
}
