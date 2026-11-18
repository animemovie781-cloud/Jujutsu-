package com.example.download

import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import com.example.data.local.CineStreamDao
import com.example.data.local.DownloadItemEntity
import com.example.data.local.DownloadStatus
import com.example.data.model.StreamSource
import com.example.data.network.MovieBoxApiClient
import com.example.data.network.MovieBoxNativeResolver
import com.example.data.preferences.SettingsDataStore
import com.example.data.repository.ApiResult
import com.example.data.repository.MovieBoxRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap

class DownloadEngine(
    private val appContext: Context,
    private val dao: CineStreamDao,
    private val repository: MovieBoxRepository,
    private val settingsStore: SettingsDataStore
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val concurrency = Semaphore(2)
    private val activeJobs = ConcurrentHashMap<String, Job>()

    init {
        scope.launch {
            recoverInterruptedDownloads()
        }
    }

    private suspend fun recoverInterruptedDownloads() {
        val all = runCatching { dao.getAllDownloadsOnce() }.getOrDefault(emptyList())
        all.filter { it.status == DownloadStatus.PREPARING || it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.QUEUED }
            .forEach { item ->
                dao.upsertDownload(
                    item.copy(
                        status = DownloadStatus.PAUSED,
                        updatedAt = System.currentTimeMillis()
                    )
                )
            }
    }

    fun buildDownloadId(rootSubjectId: String, season: Int, episode: Int): String =
        "${rootSubjectId}_S${season}_E${episode}"

    fun enqueue(
        rootSubjectId: String,
        streamSubjectId: String,
        title: String,
        posterUrl: String,
        isSeries: Boolean,
        season: Int,
        episode: Int,
        preferredQuality: String
    ) {
        val se = if (isSeries) season.coerceAtLeast(1) else 0
        val ep = if (isSeries) episode.coerceAtLeast(1) else 0
        val id = buildDownloadId(rootSubjectId, se, ep)

        scope.launch {
            val existing = dao.getDownloadById(id)
            if (existing?.status == DownloadStatus.COMPLETED && isLocalTargetValid(existing.localPath)) {
                return@launch
            }
            val now = System.currentTimeMillis()
            val entry = DownloadItemEntity(
                downloadId = id,
                rootSubjectId = rootSubjectId,
                streamSubjectId = streamSubjectId.ifBlank { rootSubjectId },
                title = title.ifBlank { "Untitled" },
                posterUrl = posterUrl,
                isSeries = isSeries,
                season = se,
                episode = ep,
                status = DownloadStatus.QUEUED,
                downloadedBytes = existing?.downloadedBytes ?: 0L,
                totalBytes = existing?.totalBytes ?: 0L,
                qualityLabel = preferredQuality,
                streamUrl = existing?.streamUrl.orEmpty(),
                localPath = existing?.localPath.orEmpty(),
                errorMessage = null,
                addedAt = existing?.addedAt ?: now,
                updatedAt = now
            )
            dao.upsertDownload(entry)
            launchWorker(id)
        }
    }

    fun pause(downloadId: String) {
        activeJobs.remove(downloadId)?.cancel()
        scope.launch {
            val cur = dao.getDownloadById(downloadId) ?: return@launch
            if (cur.status != DownloadStatus.COMPLETED) {
                dao.upsertDownload(
                    cur.copy(
                        status = DownloadStatus.PAUSED,
                        updatedAt = System.currentTimeMillis()
                    )
                )
            }
        }
    }

    fun resumeOrRetry(downloadId: String) {
        scope.launch {
            val cur = dao.getDownloadById(downloadId) ?: return@launch
            if (cur.status == DownloadStatus.COMPLETED && isLocalTargetValid(cur.localPath)) return@launch
            dao.upsertDownload(
                cur.copy(
                    status = DownloadStatus.QUEUED,
                    errorMessage = null,
                    updatedAt = System.currentTimeMillis()
                )
            )
            launchWorker(downloadId)
        }
    }

    fun pauseAllForSubject(rootSubjectId: String) {
        scope.launch {
            dao.getAllDownloadsOnce()
                .filter { it.rootSubjectId == rootSubjectId && it.isActive }
                .forEach { pause(it.downloadId) }
        }
    }

    fun resumeAllForSubject(rootSubjectId: String) {
        scope.launch {
            dao.getAllDownloadsOnce()
                .filter { it.rootSubjectId == rootSubjectId && (it.status == DownloadStatus.PAUSED || it.status == DownloadStatus.FAILED) }
                .forEach { resumeOrRetry(it.downloadId) }
        }
    }

    fun deleteDownload(downloadId: String) {
        activeJobs.remove(downloadId)?.cancel()
        scope.launch {
            val cur = dao.getDownloadById(downloadId)
            if (cur != null) {
                deleteLocalFiles(cur.localPath, cur.downloadId)
                dao.deleteDownloadById(downloadId)
            }
        }
    }

    fun deleteDownloadsForSubject(rootSubjectId: String) {
        scope.launch {
            val items = dao.getAllDownloadsOnce().filter { it.rootSubjectId == rootSubjectId }
            items.forEach { item ->
                activeJobs.remove(item.downloadId)?.cancel()
                deleteLocalFiles(item.localPath, item.downloadId)
            }
            dao.deleteDownloadsForSubject(rootSubjectId)
        }
    }

    fun isLocalTargetValid(localPath: String): Boolean {
        if (localPath.isBlank()) return false
        return if (localPath.startsWith("content://")) {
            runCatching {
                appContext.contentResolver.openAssetFileDescriptor(Uri.parse(localPath), "r")?.use {
                    it.length != 0L
                } ?: false
            }.getOrDefault(false)
        } else {
            val file = File(localPath)
            file.exists() && file.length() > 0L
        }
    }

    private fun launchWorker(downloadId: String) {
        activeJobs[downloadId]?.cancel()
        val job = scope.launch {
            try {
                concurrency.withPermit {
                    runDownload(downloadId)
                }
            } catch (_: CancellationException) {
                // Handled by pause/delete callers
            } finally {
                activeJobs.remove(downloadId)
            }
        }
        activeJobs[downloadId] = job
    }

    private suspend fun runDownload(downloadId: String) {
        var current = dao.getDownloadById(downloadId) ?: return
        current = current.copy(
            status = DownloadStatus.PREPARING,
            errorMessage = null,
            updatedAt = System.currentTimeMillis()
        )
        dao.upsertDownload(current)

        val streamsRes = repository.getStreams(
            subjectId = current.streamSubjectId,
            season = current.season,
            episode = current.episode,
            detailPath = null
        )

        val candidates = when (streamsRes) {
            is ApiResult.Success -> pickDownloadCandidates(streamsRes.data, current.qualityLabel)
            is ApiResult.Error -> emptyList()
            ApiResult.Loading -> emptyList()
        }

        if (candidates.isEmpty()) {
            dao.upsertDownload(
                current.copy(
                    status = DownloadStatus.FAILED,
                    errorMessage = "Resolve failed",
                    updatedAt = System.currentTimeMillis()
                )
            )
            return
        }

        var lastError = "Resolve failed"
        for (source in candidates) {
            val url = source.url?.trim().orEmpty()
            if (url.isBlank()) continue
            val isHls = source.format.equals("HLS", ignoreCase = true) || url.contains(".m3u8", ignoreCase = true)
            val result = runCatching {
                if (isHls) {
                    downloadHlsStream(current, source)
                } else {
                    downloadDirectStream(current, source)
                }
            }
            if (result.isSuccess) {
                return
            } else {
                val err = result.exceptionOrNull()
                if (err is CancellationException) throw err
                lastError = err?.message?.takeIf { it.isNotBlank() } ?: "Download failed"
            }
        }

        val latest = dao.getDownloadById(downloadId) ?: current
        if (latest.status != DownloadStatus.PAUSED) {
            dao.upsertDownload(
                latest.copy(
                    status = DownloadStatus.FAILED,
                    errorMessage = lastError,
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
    }

    private fun pickDownloadCandidates(streams: List<StreamSource>, preferredQuality: String): List<StreamSource> {
        val targetQ = preferredQuality.filter { it.isDigit() }.toIntOrNull() ?: 1080
        val usable = streams.filter { !it.url.isNullOrBlank() && !it.isStubStream }
        val directMp4 = usable
            .filter { s ->
                val u = s.url.orEmpty().lowercase()
                !u.contains(".m3u8") && !u.contains(".mpd")
            }
            .sortedWith(
                compareBy<StreamSource> { kotlin.math.abs(it.qualityValue - targetQ) }
                    .thenByDescending { it.qualityValue }
            )
        val hls = usable
            .filter { s -> s.url.orEmpty().lowercase().contains(".m3u8") }
            .sortedWith(
                compareBy<StreamSource> { kotlin.math.abs(it.qualityValue - targetQ) }
                    .thenByDescending { it.qualityValue }
            )
        return directMp4 + hls
    }

    private suspend fun downloadDirectStream(item: DownloadItemEntity, source: StreamSource) {
        val url = source.url ?: error("Missing stream URL")
        val downloadDir = getAppDownloadsDir()
        val partFile = File(downloadDir, "${safeFileKey(item.downloadId)}.mp4.part")
        val finalFile = File(downloadDir, "${buildReadableFileName(item)}.mp4")

        val existingBytes = if (partFile.exists() && item.streamUrl == url) partFile.length() else 0L
        if (partFile.exists() && item.streamUrl != url) {
            partFile.delete()
        }

        val reqBuilder = buildStreamRequest(url, source)
        if (existingBytes > 0L) {
            reqBuilder.header("Range", "bytes=$existingBytes-")
        }

        var working = item.copy(
            status = DownloadStatus.DOWNLOADING,
            streamUrl = url,
            qualityLabel = source.normalizedQualityLabel,
            downloadedBytes = existingBytes,
            updatedAt = System.currentTimeMillis()
        )
        dao.upsertDownload(working)

        MovieBoxApiClient.streamingOkHttpClient.newCall(reqBuilder.build()).execute().use { resp ->
            if (!resp.isSuccessful && resp.code != 206) {
                error("HTTP ${resp.code}")
            }
            val isPartial = resp.code == 206 && existingBytes > 0L
            val startOffset = if (isPartial) existingBytes else 0L
            val contentLength = resp.body?.contentLength()?.takeIf { it > 0L } ?: 0L
            val totalBytes = if (contentLength > 0L) startOffset + contentLength else (source.sizeMb * 1024 * 1024).toLong()

            val body = resp.body ?: error("Empty stream body")
            var downloaded = startOffset
            var lastDbEmit = 0L

            FileOutputStream(partFile, isPartial).use { fos ->
                body.byteStream().use { input ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        fos.write(buffer, 0, read)
                        downloaded += read
                        val now = System.currentTimeMillis()
                        if (now - lastDbEmit >= 400L) {
                            lastDbEmit = now
                            working = working.copy(
                                downloadedBytes = downloaded,
                                totalBytes = maxOf(totalBytes, downloaded),
                                updatedAt = now
                            )
                            dao.upsertDownload(working)
                        }
                    }
                    fos.flush()
                }
            }

            if (finalFile.exists()) finalFile.delete()
            if (!partFile.renameTo(finalFile)) {
                partFile.copyTo(finalFile, overwrite = true)
                partFile.delete()
            }

            val finalUriOrPath = exportToSafIfConfigured(finalFile, "video/mp4")
                ?: finalFile.absolutePath

            val finalBytes = finalFile.length().coerceAtLeast(downloaded)
            dao.upsertDownload(
                working.copy(
                    status = DownloadStatus.COMPLETED,
                    downloadedBytes = finalBytes,
                    totalBytes = finalBytes,
                    localPath = finalUriOrPath,
                    errorMessage = null,
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
    }

    private suspend fun downloadHlsStream(item: DownloadItemEntity, source: StreamSource) {
        val masterUrl = source.url ?: error("Missing HLS URL")
        val mediaPlaylistUrl = resolveHlsMediaPlaylistUrl(masterUrl, source)
        val playlistText = fetchText(mediaPlaylistUrl, source) ?: error("Resolve failed")
        if (playlistText.contains("#EXT-X-KEY", ignoreCase = true) &&
            !playlistText.contains("METHOD=NONE", ignoreCase = true)
        ) {
            error("Encrypted HLS")
        }

        val baseHttp = mediaPlaylistUrl.toHttpUrlOrNull() ?: error("Resolve failed")
        val segments = playlistText.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .mapNotNull { baseHttp.resolve(it)?.toString() }
            .toList()

        if (segments.isEmpty()) error("Resolve failed")

        val downloadDir = getAppDownloadsDir()
        val partFile = File(downloadDir, "${safeFileKey(item.downloadId)}.ts.part")
        val finalFile = File(downloadDir, "${buildReadableFileName(item)}.ts")
        if (partFile.exists()) partFile.delete()

        var working = item.copy(
            status = DownloadStatus.DOWNLOADING,
            streamUrl = masterUrl,
            qualityLabel = source.normalizedQualityLabel,
            downloadedBytes = 0L,
            totalBytes = segments.size.toLong() * 512L * 1024L,
            updatedAt = System.currentTimeMillis()
        )
        dao.upsertDownload(working)

        var totalWritten = 0L
        var lastEmit = 0L
        FileOutputStream(partFile, false).use { fos ->
            segments.forEachIndexed { idx, segUrl ->
                val segReq = buildStreamRequest(segUrl, source).build()
                MovieBoxApiClient.streamingOkHttpClient.newCall(segReq).execute().use { resp ->
                    if (!resp.isSuccessful) error("HTTP ${resp.code}")
                    val bytes = resp.body?.bytes() ?: error("Empty segment")
                    fos.write(bytes)
                    totalWritten += bytes.size
                }
                val now = System.currentTimeMillis()
                if (now - lastEmit >= 400L || idx == segments.lastIndex) {
                    lastEmit = now
                    val avgPerSeg = totalWritten.toDouble() / (idx + 1).toDouble()
                    val estTotal = (avgPerSeg * segments.size).toLong().coerceAtLeast(totalWritten)
                    working = working.copy(
                        downloadedBytes = totalWritten,
                        totalBytes = estTotal,
                        updatedAt = now
                    )
                    dao.upsertDownload(working)
                }
            }
            fos.flush()
        }

        if (finalFile.exists()) finalFile.delete()
        if (!partFile.renameTo(finalFile)) {
            partFile.copyTo(finalFile, overwrite = true)
            partFile.delete()
        }

        val finalUriOrPath = exportToSafIfConfigured(finalFile, "video/mp2t")
            ?: finalFile.absolutePath

        dao.upsertDownload(
            working.copy(
                status = DownloadStatus.COMPLETED,
                downloadedBytes = totalWritten,
                totalBytes = totalWritten,
                localPath = finalUriOrPath,
                errorMessage = null,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    private fun resolveHlsMediaPlaylistUrl(url: String, source: StreamSource): String {
        val text = fetchText(url, source) ?: return url
        if (!text.contains("#EXT-X-STREAM-INF")) return url
        val base = url.toHttpUrlOrNull() ?: return url
        val lines = text.lines()
        for (i in lines.indices) {
            if (lines[i].startsWith("#EXT-X-STREAM-INF")) {
                val next = lines.getOrNull(i + 1)?.trim().orEmpty()
                if (next.isNotEmpty() && !next.startsWith("#")) {
                    return base.resolve(next)?.toString() ?: url
                }
            }
        }
        return url
    }

    private fun fetchText(url: String, source: StreamSource): String? {
        val req = buildStreamRequest(url, source).build()
        return MovieBoxApiClient.streamingOkHttpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) null else resp.body?.string()
        }
    }

    private fun buildStreamRequest(url: String, source: StreamSource): Request.Builder {
        val b = Request.Builder().url(url).get()
        val headers = source.headers.orEmpty()
        var hasUa = false
        headers.forEach { (k, v) ->
            if (k.equals("User-Agent", ignoreCase = true)) hasUa = true
            b.header(k, v)
        }
        if (!hasUa) {
            b.header("User-Agent", MovieBoxNativeResolver.EXO_NATIVE_UA)
        }
        if (!source.cookie.isNullOrBlank()) {
            b.header("Cookie", source.cookie)
        }
        return b
    }

    private suspend fun exportToSafIfConfigured(localFile: File, mimeType: String): String? {
        val treeUriStr = settingsStore.settingsFlow.first().downloadFolderUri
        if (treeUriStr.isBlank()) return null
        return runCatching {
            val treeUri = Uri.parse(treeUriStr)
            val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(
                treeUri,
                DocumentsContract.getTreeDocumentId(treeUri)
            )
            val createdUri = DocumentsContract.createDocument(
                appContext.contentResolver,
                parentDocUri,
                mimeType,
                localFile.name
            ) ?: return@runCatching null

            appContext.contentResolver.openOutputStream(createdUri, "w")?.use { out ->
                localFile.inputStream().use { input ->
                    input.copyTo(out, 64 * 1024)
                }
                out.flush()
            } ?: return@runCatching null

            localFile.delete()
            createdUri.toString()
        }.getOrNull()
    }

    private fun deleteLocalFiles(localPath: String, downloadId: String) {
        if (localPath.isNotBlank()) {
            if (localPath.startsWith("content://")) {
                runCatching {
                    DocumentsContract.deleteDocument(appContext.contentResolver, Uri.parse(localPath))
                }
            } else {
                runCatching { File(localPath).delete() }
            }
        }
        val dir = getAppDownloadsDir()
        runCatching { File(dir, "${safeFileKey(downloadId)}.mp4.part").delete() }
        runCatching { File(dir, "${safeFileKey(downloadId)}.ts.part").delete() }
    }

    private fun getAppDownloadsDir(): File {
        val base = appContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: appContext.filesDir
        val dir = File(base, "CineStream")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun safeFileKey(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9._-]"), "_")

    private fun buildReadableFileName(item: DownloadItemEntity): String {
        val baseTitle = item.title
            .replace(Regex("[^a-zA-Z0-9._ -]"), "")
            .trim()
            .replace(Regex("\\s+"), "_")
            .take(48)
            .ifBlank { "video" }
        return if (item.isSeries) {
            "${baseTitle}_S${item.season}E${item.episode}_${safeFileKey(item.rootSubjectId).take(12)}"
        } else {
            "${baseTitle}_${safeFileKey(item.rootSubjectId).take(16)}"
        }
    }
}
