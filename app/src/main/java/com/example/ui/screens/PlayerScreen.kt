package com.example.ui.screens

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.util.Rational
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import android.app.ActivityManager
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.media3.common.AudioAttributes
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.mediacodec.MediaCodecUtil
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultAllocator
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import androidx.media3.ui.SubtitleView
import com.example.R
import com.example.data.model.StreamSource
import com.example.data.network.MovieBoxApiClient
import com.example.data.network.MovieBoxNativeResolver
import com.example.data.repository.ApiResult
import com.example.player.VideoCacheManager
import com.example.ui.components.formatTimeMs
import com.example.ui.theme.CinemaEmerald
import com.example.ui.theme.CinemaRed
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianCardBorder
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.PlayerDialogAccent
import com.example.ui.theme.PlayerDialogBadgeBg
import com.example.ui.theme.PlayerDialogBg
import com.example.ui.theme.PlayerDialogItemBg
import com.example.ui.theme.PlayerDialogSelectedBg
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.MovieBoxViewModel
import kotlinx.coroutines.delay

private enum class PlayerSheetType {
    QUALITY,
    AUDIO,
    SUBTITLES,
    SPEED,
    DIAGNOSTICS,
    VLC
}

private data class EmbeddedTrackOption(
    val groupIndex: Int,
    val trackIndex: Int,
    val label: String,
    val language: String,
    val isSelected: Boolean,
    val trackGroup: Tracks.Group
)

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
    subjectId: String,
    season: Int,
    episode: Int,
    viewModel: MovieBoxViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val lifecycleOwner = LocalLifecycleOwner.current
    val config = LocalConfiguration.current

    val playerState by viewModel.playerState.collectAsStateWithLifecycle()
    val settings by viewModel.appSettings.collectAsStateWithLifecycle()

    var playerInitializedForEntry by remember(subjectId, season, episode) { mutableStateOf(false) }

    LaunchedEffect(subjectId, season, episode) {
        playerInitializedForEntry = false
        viewModel.openPlayer(subjectId = subjectId, season = season, episode = episode)
        playerInitializedForEntry = true
    }

    var isFullscreen by remember { mutableStateOf(true) }
    var isZoomed by remember { mutableStateOf(false) }
    var controlsVisible by remember { mutableStateOf(true) }
    var activeSheet by remember { mutableStateOf<PlayerSheetType?>(null) }

    var isPlaying by remember { mutableStateOf(true) }
    var isBuffering by remember { mutableStateOf(false) }
    var currentPosMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubPosMs by remember { mutableLongStateOf(0L) }
    var playbackErrorText by remember { mutableStateOf<String?>(null) }

    var embeddedAudioTracks by remember { mutableStateOf<List<EmbeddedTrackOption>>(emptyList()) }
    var embeddedTextTracks by remember { mutableStateOf<List<EmbeddedTrackOption>>(emptyList()) }
    var selectedEmbeddedTextKey by remember { mutableStateOf<String?>(null) }

    val isInPip = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
        activity?.isInPictureInPictureMode == true
    } else false

    BackHandler {
        if (activeSheet != null) {
            activeSheet = null
        } else {
            onBack()
        }
    }

    val exoPlayer = remember {
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

        val renderersFactory = DefaultRenderersFactory(context).apply {
            setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER)
            setEnableDecoderFallback(true)
            setMediaCodecSelector { mimeType, requiresSecure, requiresTunneling ->
                val decoders = MediaCodecUtil.getDecoderInfos(mimeType, requiresSecure, requiresTunneling)
                if (mimeType.startsWith("video/")) {
                    decoders.sortedWith { d1, d2 ->
                        val n1 = d1.name.lowercase()
                        val n2 = d2.name.lowercase()
                        val sw1 = n1.contains("google") || n1.contains("c2.android") || n1.contains("sw")
                        val sw2 = n2.contains("google") || n2.contains("c2.android") || n2.contains("sw")
                        when {
                            !sw1 && sw2 -> -1
                            sw1 && !sw2 -> 1
                            else -> 0
                        }
                    }
                } else {
                    decoders
                }
            }
        }

        val activityManager = context.getSystemService(android.content.Context.ACTIVITY_SERVICE) as? ActivityManager
        val memoryInfo = ActivityManager.MemoryInfo()
        activityManager?.getMemoryInfo(memoryInfo)
        val totalRamBytes = memoryInfo.totalMem.takeIf { it > 0L } ?: (2L * 1024L * 1024L * 1024L)
        val heapLimitBytes = (activityManager?.memoryClass ?: 256) * 1024L * 1024L
        val targetBufferBytes = minOf((heapLimitBytes * 0.35).toLong(), totalRamBytes / 32)
            .toInt()
            .coerceAtLeast(32 * 1024 * 1024)

        val loadControl = DefaultLoadControl.Builder()
            .setAllocator(DefaultAllocator(true, C.DEFAULT_BUFFER_SEGMENT_SIZE))
            .setBufferDurationsMs(25_000, 120_000, 500, 1_500)
            .setTargetBufferBytes(targetBufferBytes)
            .setPrioritizeTimeOverSizeThresholds(true)
            .setBackBuffer(30_000, true)
            .build()

        ExoPlayer.Builder(context)
            .setRenderersFactory(renderersFactory)
            .setLoadControl(loadControl)
            .setAudioAttributes(audioAttributes, true)
            .build()
            .apply {
                playWhenReady = true
            }
    }

    // Track which episode is currently loaded in ExoPlayer so only same-episode swaps
    // (quality, dub, subtitle) retain live playback position, while episode changes reset cleanly.
    var hasLoadedAnySource by remember { mutableStateOf(false) }
    var loadedEpisodeKey by remember { mutableStateOf<String?>(null) }
    var lastLoadedUrl by remember { mutableStateOf<String?>(null) }
    var lastLoadedSubUri by remember { mutableStateOf<Uri?>(null) }

    val activeEpisodeKey = "${playerState.rootSubjectId}_S${playerState.season}_E${playerState.episode}"

    val switchToEpisode: (Int, Int) -> Unit = { targetSeason, targetEpisode ->
        val curLoadedKey = loadedEpisodeKey
        val curState = viewModel.playerState.value
        val curStateKey = "${curState.rootSubjectId}_S${curState.season}_E${curState.episode}"
        if (curLoadedKey != null && curLoadedKey == curStateKey && exoPlayer.currentPosition > 0L) {
            viewModel.persistPlaybackProgress(
                positionMs = exoPlayer.currentPosition,
                durationMs = exoPlayer.duration.coerceAtLeast(0L),
                expectedEpisodeKey = curLoadedKey
            )
        }
        exoPlayer.stop()
        exoPlayer.clearMediaItems()
        hasLoadedAnySource = false
        loadedEpisodeKey = null
        lastLoadedUrl = null
        lastLoadedSubUri = null
        currentPosMs = 0L
        durationMs = 0L
        isScrubbing = false
        playbackErrorText = null
        viewModel.switchEpisode(targetSeason, targetEpisode)
    }

    LaunchedEffect(activeEpisodeKey) {
        if (loadedEpisodeKey != null && loadedEpisodeKey != activeEpisodeKey) {
            exoPlayer.stop()
            exoPlayer.clearMediaItems()
            hasLoadedAnySource = false
            loadedEpisodeKey = null
            lastLoadedUrl = null
            lastLoadedSubUri = null
            currentPosMs = 0L
            durationMs = 0L
            isScrubbing = false
            playbackErrorText = null
        }
    }

    // Manage system bars & orientation for fullscreen cinema playback
    LaunchedEffect(isFullscreen) {
        val window = activity?.window ?: return@LaunchedEffect
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        if (isFullscreen) {
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            val pos = exoPlayer.currentPosition
            val dur = exoPlayer.duration
            val curLoadedKey = loadedEpisodeKey
            if (curLoadedKey != null && pos > 0L) {
                viewModel.persistPlaybackProgress(pos, dur, expectedEpisodeKey = curLoadedKey)
            }
            exoPlayer.release()
            activity?.let { act ->
                act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                val controller = WindowCompat.getInsetsController(act.window, act.window.decorView)
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    // Pause on background unless entering PiP
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) {
                val inPip = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
                    activity?.isInPictureInPictureMode == true
                if (!inPip) {
                    exoPlayer.pause()
                    val pos = exoPlayer.currentPosition
                    val dur = exoPlayer.duration
                    val curLoadedKey = loadedEpisodeKey
                    if (curLoadedKey != null && pos > 0L) {
                        viewModel.persistPlaybackProgress(pos, dur, expectedEpisodeKey = curLoadedKey)
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // ExoPlayer listener for state, tracks, auto-next, and detailed playback errors
    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_READY) {
                    durationMs = exoPlayer.duration.coerceAtLeast(0L)
                    playbackErrorText = null
                } else if (playbackState == Player.STATE_ENDED) {
                    val s = viewModel.playerState.value
                    val curLoadedKey = loadedEpisodeKey
                    val stateKey = "${s.rootSubjectId}_S${s.season}_E${s.episode}"
                    if (curLoadedKey != null && curLoadedKey == stateKey) {
                        val endedDur = exoPlayer.duration.coerceAtLeast(0L)
                        viewModel.persistPlaybackProgress(endedDur, endedDur, expectedEpisodeKey = curLoadedKey)
                        if (s.isSeries && settings.autoPlayNextEpisode && s.episode < s.totalEpisodesInSeason) {
                            exoPlayer.stop()
                            exoPlayer.clearMediaItems()
                            hasLoadedAnySource = false
                            loadedEpisodeKey = null
                            lastLoadedUrl = null
                            lastLoadedSubUri = null
                            currentPosMs = 0L
                            durationMs = 0L
                            isScrubbing = false
                            viewModel.switchEpisode(s.season, s.episode + 1)
                        }
                    }
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                val audioOpts = mutableListOf<EmbeddedTrackOption>()
                val textOpts = mutableListOf<EmbeddedTrackOption>()
                tracks.groups.forEachIndexed { gIdx, group ->
                    if (group.type == C.TRACK_TYPE_AUDIO) {
                        for (tIdx in 0 until group.length) {
                            if (group.isTrackSupported(tIdx)) {
                                val fmt = group.getTrackFormat(tIdx)
                                val lang = fmt.language ?: "und"
                                val label = fmt.label ?: "${lang.uppercase()} Audio ${audioOpts.size + 1}"
                                audioOpts.add(
                                    EmbeddedTrackOption(
                                        groupIndex = gIdx,
                                        trackIndex = tIdx,
                                        label = label,
                                        language = lang,
                                        isSelected = group.isTrackSelected(tIdx),
                                        trackGroup = group
                                    )
                                )
                            }
                        }
                    } else if (group.type == C.TRACK_TYPE_TEXT) {
                        for (tIdx in 0 until group.length) {
                            if (group.isTrackSupported(tIdx)) {
                                val fmt = group.getTrackFormat(tIdx)
                                val lang = fmt.language ?: "und"
                                val label = fmt.label ?: "Track ${textOpts.size + 1} (${lang.uppercase()})"
                                textOpts.add(
                                    EmbeddedTrackOption(
                                        groupIndex = gIdx,
                                        trackIndex = tIdx,
                                        label = label,
                                        language = lang,
                                        isSelected = group.isTrackSelected(tIdx),
                                        trackGroup = group
                                    )
                                )
                            }
                        }
                    }
                }
                embeddedAudioTracks = audioOpts
                embeddedTextTracks = textOpts
            }

            override fun onPlayerError(error: PlaybackException) {
                val httpEx = findHttpResponseCodeException(error)
                val shouldTryFallback = (httpEx != null && httpEx.responseCode in listOf(403, 404, 426, 429)) ||
                    error.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ||
                    error.errorCode == PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED ||
                    error.errorCode == PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED
                if (shouldTryFallback) {
                    val switched = viewModel.tryFallbackStreamOnError(lastLoadedUrl, exoPlayer.currentPosition)
                    if (switched) {
                        playbackErrorText = null
                        isBuffering = true
                        return
                    }
                }
                playbackErrorText = classifyExoPlayerError(error)
                isBuffering = false
            }
        }
        exoPlayer.addListener(listener)
        onDispose { exoPlayer.removeListener(listener) }
    }

    /**
     * Manual Quality / Source / Subtitle Loader:
     * 1. Save current playback position & playWhenReady state.
     * 2. Stop & clear previous media source safely.
     * 3. Load the selected stream source with exact CDN headers & cookies.
     * 4. Restore playback position.
     * 5. Resume playback if previously playing.
     */
    LaunchedEffect(playerInitializedForEntry, playerState.selectedStream, playerState.preparedSubtitleUri, activeEpisodeKey) {
        if (!playerInitializedForEntry) return@LaunchedEffect
        val stream = playerState.selectedStream ?: return@LaunchedEffect
        val streamUrl = stream.url ?: return@LaunchedEffect
        val subUri = playerState.preparedSubtitleUri

        if (loadedEpisodeKey == activeEpisodeKey && streamUrl == lastLoadedUrl && subUri == lastLoadedSubUri) {
            return@LaunchedEffect
        }

        // Step 1: Only preserve live ExoPlayer position for same-episode swaps (quality/dub/subtitle).
        // When switching to a new episode, always use that episode's own resumePositionMs (0 for unwatched).
        val isSameEpisodeSwap = hasLoadedAnySource && loadedEpisodeKey == activeEpisodeKey
        val savedPos = if (isSameEpisodeSwap && exoPlayer.currentPosition > 0L) {
            exoPlayer.currentPosition
        } else {
            playerState.resumePositionMs
        }
        val wasPlaying = if (isSameEpisodeSwap) exoPlayer.playWhenReady else true

        // Step 2: Release/clear previous media source safely
        exoPlayer.stop()
        exoPlayer.clearMediaItems()
        playbackErrorText = null
        isBuffering = true

        val isLocalOffline = streamUrl.startsWith("file://") || streamUrl.startsWith("content://")
        val dataSourceFactory: androidx.media3.datasource.DataSource.Factory = if (isLocalOffline) {
            DefaultDataSource.Factory(context)
        } else {
            // Step 3: Build OkHttpDataSource (HTTP/2 + TLS 1.3) with exact CDN headers + cookie
            val extraHeaders = mutableMapOf<String, String>()
            var userAgent = MovieBoxNativeResolver.EXO_NATIVE_UA
            stream.headers?.forEach { (k, v) ->
                if (k.equals("User-Agent", ignoreCase = true)) {
                    userAgent = v
                } else {
                    extraHeaders[k] = v
                }
            }
            if (!stream.cookie.isNullOrBlank()) {
                extraHeaders["Cookie"] = stream.cookie
            }

            val httpFactory = OkHttpDataSource.Factory(MovieBoxApiClient.streamingOkHttpClient)
                .setUserAgent(userAgent)
            if (extraHeaders.isNotEmpty()) {
                httpFactory.setDefaultRequestProperties(extraHeaders)
            }

            CacheDataSource.Factory()
                .setCache(VideoCacheManager.getCache(context))
                .setUpstreamDataSourceFactory(httpFactory)
                .setCacheKeyFactory { VideoCacheManager.getCacheKey(it.uri) }
                .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        }

        val mediaItemBuilder = MediaItem.Builder().setUri(Uri.parse(streamUrl))
        when {
            isLocalOffline && streamUrl.endsWith(".ts", ignoreCase = true) -> Unit
            stream.isDash -> mediaItemBuilder.setMimeType(MimeTypes.APPLICATION_MPD)
            stream.isHls -> mediaItemBuilder.setMimeType(MimeTypes.APPLICATION_M3U8)
            else -> mediaItemBuilder.setMimeType(MimeTypes.VIDEO_MP4)
        }

        if (subUri != null) {
            val subMime = if (playerState.preparedSubtitleIsVtt) MimeTypes.TEXT_VTT else MimeTypes.APPLICATION_SUBRIP
            val subConfig = MediaItem.SubtitleConfiguration.Builder(subUri)
                .setMimeType(subMime)
                .setLanguage(playerState.selectedCaption?.code ?: "en")
                .setLabel(playerState.selectedCaption?.language ?: "Subtitle")
                .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                .build()
            mediaItemBuilder.setSubtitleConfigurations(listOf(subConfig))
        }

        val mediaSourceFactory = DefaultMediaSourceFactory(
            dataSourceFactory,
            DefaultExtractorsFactory()
        )
        val mediaSource = mediaSourceFactory.createMediaSource(mediaItemBuilder.build())

        // Step 4 & 5: Load source, restore position, and resume if previously playing
        val startPosition = savedPos.coerceAtLeast(0L)
        exoPlayer.setMediaSource(mediaSource, startPosition)
        exoPlayer.prepare()
        exoPlayer.setPlaybackSpeed(playerState.playbackSpeed)
        exoPlayer.playWhenReady = wasPlaying

        currentPosMs = startPosition
        hasLoadedAnySource = true
        loadedEpisodeKey = activeEpisodeKey
        lastLoadedUrl = streamUrl
        lastLoadedSubUri = subUri
    }

    LaunchedEffect(playerState.playbackSpeed) {
        exoPlayer.setPlaybackSpeed(playerState.playbackSpeed)
    }

    // Periodic progress ticker & Room persistence (strictly scoped to the currently loaded episode)
    LaunchedEffect(exoPlayer) {
        var tickCount = 0
        while (true) {
            val curLoadedKey = loadedEpisodeKey
            val curState = viewModel.playerState.value
            val curStateKey = "${curState.rootSubjectId}_S${curState.season}_E${curState.episode}"
            if (!isScrubbing &&
                curLoadedKey != null &&
                curLoadedKey == curStateKey &&
                !curState.isLoadingStreams &&
                exoPlayer.playbackState == Player.STATE_READY
            ) {
                currentPosMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                durationMs = exoPlayer.duration.coerceAtLeast(0L)
                tickCount++
                if (tickCount % 3 == 0 && currentPosMs > 0L) {
                    viewModel.persistPlaybackProgress(
                        positionMs = currentPosMs,
                        durationMs = durationMs,
                        expectedEpisodeKey = curLoadedKey
                    )
                }
            }
            delay(500)
        }
    }

    // Auto-hide controls while playing
    LaunchedEffect(controlsVisible, isPlaying, activeSheet, isScrubbing) {
        if (controlsVisible && isPlaying && activeSheet == null && !isScrubbing) {
            delay(4000)
            controlsVisible = false
        }
    }

    var playerViewRef by remember { mutableStateOf<PlayerView?>(null) }
    LaunchedEffect(isZoomed, settings.subtitleTextScale, playerViewRef) {
        playerViewRef?.let { pv ->
            pv.resizeMode = if (isZoomed) AspectRatioFrameLayout.RESIZE_MODE_ZOOM else AspectRatioFrameLayout.RESIZE_MODE_FIT
            pv.subtitleView?.setFractionalTextSize(SubtitleView.DEFAULT_TEXT_SIZE_FRACTION * settings.subtitleTextScale)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .testTag("player_screen")
    ) {
        // Media3 Video Surface
        AndroidView(
            factory = { ctx ->
                (LayoutInflater.from(ctx).inflate(R.layout.texture_player_view, null) as PlayerView).apply {
                    keepScreenOn = true
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    subtitleView?.setViewType(SubtitleView.VIEW_TYPE_CANVAS)
                    subtitleView?.setStyle(
                        CaptionStyleCompat(
                            android.graphics.Color.WHITE,
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT,
                            CaptionStyleCompat.EDGE_TYPE_OUTLINE,
                            android.graphics.Color.BLACK,
                            null
                        )
                    )
                    player = exoPlayer
                    playerViewRef = this
                }
            },
            update = { pv ->
                if (pv.player != exoPlayer) pv.player = exoPlayer
                playerViewRef = pv
            },
            onRelease = { pv -> pv.player = null },
            modifier = Modifier.fillMaxSize()
        )

        // Tap / Double-tap Gesture Layer
        if (!isInPip) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onTap = { controlsVisible = !controlsVisible },
                            onDoubleTap = { offset ->
                                val third = size.width / 3f
                                when {
                                    offset.x < third -> {
                                        exoPlayer.seekTo((exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L))
                                    }
                                    offset.x > third * 2f -> {
                                        val maxDur = exoPlayer.duration.takeIf { it > 0 } ?: Long.MAX_VALUE
                                        exoPlayer.seekTo((exoPlayer.currentPosition + 10_000L).coerceAtMost(maxDur))
                                    }
                                    else -> {
                                        if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                                    }
                                }
                            }
                        )
                    }
            )
        }

        // Loading / Buffering Spinner
        if ((playerState.isLoadingStreams || isBuffering) && playbackErrorText == null && playerState.streamError == null) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                CircularProgressIndicator(color = CinemaRed)
                if (playerState.isLoadingStreams) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text("Resolving streams…", style = MaterialTheme.typography.bodyMedium, color = Color.White)
                }
            }
        }

        // Real Error Overlay (API error or PlaybackException)
        val combinedError = playerState.streamError?.message ?: playbackErrorText
        if (combinedError != null && !isInPip) {
            Surface(
                color = ObsidianBg.copy(alpha = 0.94f),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, CinemaRed.copy(alpha = 0.5f)),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp)
                    .fillMaxWidth(0.88f)
            ) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(Icons.Filled.ErrorOutline, contentDescription = null, tint = CinemaRed, modifier = Modifier.size(40.dp))
                    Spacer(modifier = Modifier.height(10.dp))
                    Text("Playback Unavailable", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = combinedError,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = {
                                playbackErrorText = null
                                lastLoadedUrl = null
                                viewModel.retryPlayerStreams()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = CinemaRed)
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Retry")
                        }
                        if (playerState.streams.size > 1) {
                            OutlinedButton(
                                onClick = { activeSheet = PlayerSheetType.QUALITY },
                                border = BorderStroke(1.dp, ObsidianCardBorder)
                            ) {
                                Text("Switch Quality", color = TextPrimary)
                            }
                        }
                    }
                }
            }
        }

        // Controls Overlay
        AnimatedVisibility(
            visible = controlsVisible && !isInPip && combinedError == null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.72f),
                                Color.Transparent,
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.85f)
                            )
                        )
                    )
            ) {
                // Top Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                        .align(Alignment.TopCenter),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("player_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = playerState.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val subInfo = buildString {
                            if (playerState.isSeries) {
                                append("S${playerState.season} • E${playerState.episode}")
                            }
                            playerState.selectedStream?.let { s ->
                                if (isNotEmpty()) append(" • ")
                                append("${s.normalizedQualityLabel} ${s.format.orEmpty()}")
                            }
                        }
                        if (subInfo.isNotEmpty()) {
                            Text(
                                text = subInfo,
                                style = MaterialTheme.typography.labelMedium,
                                color = TextSecondary,
                                maxLines = 1
                            )
                        }
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && activity != null) {
                        IconButton(
                            onClick = {
                                val params = PictureInPictureParams.Builder()
                                    .setAspectRatio(Rational(16, 9))
                                    .build()
                                activity.enterPictureInPictureMode(params)
                            },
                            modifier = Modifier.testTag("player_pip_button")
                        ) {
                            Icon(Icons.Filled.PictureInPictureAlt, contentDescription = "Picture in Picture", tint = Color.White)
                        }
                    }
                    IconButton(
                        onClick = { isZoomed = !isZoomed },
                        modifier = Modifier.testTag("player_aspect_button")
                    ) {
                        Icon(Icons.Filled.AspectRatio, contentDescription = "Toggle Aspect Ratio", tint = Color.White)
                    }
                    IconButton(
                        onClick = { isFullscreen = !isFullscreen },
                        modifier = Modifier.testTag("player_fullscreen_button")
                    ) {
                        Icon(
                            imageVector = if (isFullscreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                            contentDescription = "Toggle Fullscreen",
                            tint = Color.White
                        )
                    }
                }

                // Center Transport Controls
                Row(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (playerState.isSeries && playerState.episode > 1) {
                        IconButton(
                            onClick = { switchToEpisode(playerState.season, playerState.episode - 1) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Filled.SkipPrevious, contentDescription = "Previous Episode", tint = Color.White, modifier = Modifier.size(32.dp))
                        }
                    }
                    IconButton(
                        onClick = { exoPlayer.seekTo((exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L)) },
                        modifier = Modifier
                            .size(54.dp)
                            .background(Color.Black.copy(alpha = 0.4f), CircleShape)
                            .testTag("player_rewind_button")
                    ) {
                        Icon(Icons.Filled.Replay10, contentDescription = "Rewind 10s", tint = Color.White, modifier = Modifier.size(30.dp))
                    }
                    IconButton(
                        onClick = { if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play() },
                        modifier = Modifier
                            .size(68.dp)
                            .background(CinemaRed.copy(alpha = 0.92f), CircleShape)
                            .testTag("player_play_pause_button")
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = Color.White,
                            modifier = Modifier.size(38.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            val maxDur = exoPlayer.duration.takeIf { it > 0 } ?: Long.MAX_VALUE
                            exoPlayer.seekTo((exoPlayer.currentPosition + 10_000L).coerceAtMost(maxDur))
                        },
                        modifier = Modifier
                            .size(54.dp)
                            .background(Color.Black.copy(alpha = 0.4f), CircleShape)
                            .testTag("player_forward_button")
                    ) {
                        Icon(Icons.Filled.Forward10, contentDescription = "Forward 10s", tint = Color.White, modifier = Modifier.size(30.dp))
                    }
                    if (playerState.isSeries && playerState.episode < playerState.totalEpisodesInSeason) {
                        IconButton(
                            onClick = { switchToEpisode(playerState.season, playerState.episode + 1) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Filled.SkipNext, contentDescription = "Next Episode", tint = Color.White, modifier = Modifier.size(32.dp))
                        }
                    }
                }

                // Bottom Seekbar & Feature Toolbar
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    val displayPos = if (isScrubbing) scrubPosMs else currentPosMs
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = formatTimeMs(displayPos),
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White
                        )
                        Slider(
                            value = if (durationMs > 0L) (displayPos.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f,
                            onValueChange = { frac ->
                                isScrubbing = true
                                scrubPosMs = (frac * durationMs).toLong()
                            },
                            onValueChangeFinished = {
                                exoPlayer.seekTo(scrubPosMs)
                                currentPosMs = scrubPosMs
                                isScrubbing = false
                            },
                            colors = SliderDefaults.colors(
                                thumbColor = CinemaRed,
                                activeTrackColor = CinemaRed,
                                inactiveTrackColor = Color.White.copy(alpha = 0.25f)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 10.dp)
                                .testTag("player_seek_slider")
                        )
                        Text(
                            text = formatTimeMs(durationMs),
                            style = MaterialTheme.typography.labelMedium,
                            color = TextSecondary
                        )
                    }

                    // Bottom control pills
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        PlayerToolPill(
                            icon = Icons.Filled.HighQuality,
                            label = playerState.selectedStream?.normalizedQualityLabel ?: "Quality",
                            onClick = { activeSheet = PlayerSheetType.QUALITY },
                            tag = "player_quality_button"
                        )
                        PlayerToolPill(
                            icon = Icons.Filled.AudioFile,
                            label = "Audio",
                            onClick = { activeSheet = PlayerSheetType.AUDIO },
                            tag = "player_audio_button"
                        )
                        PlayerToolPill(
                            icon = Icons.Filled.Subtitles,
                            label = playerState.selectedCaption?.code?.uppercase() ?: "Subtitles",
                            onClick = { activeSheet = PlayerSheetType.SUBTITLES },
                            tag = "player_subtitles_button"
                        )
                        PlayerToolPill(
                            icon = Icons.Filled.Speed,
                            label = "${playerState.playbackSpeed}x",
                            onClick = { activeSheet = PlayerSheetType.SPEED },
                            tag = "player_speed_button"
                        )
                    }
                }
            }
        }

        // Video Quality Floating Dialog (matching Audio Track Dialog design)
        if (activeSheet == PlayerSheetType.QUALITY) {
            VideoQualityDialog(
                streams = playerState.streams,
                selectedStream = playerState.selectedStream,
                onSelect = { stream ->
                    viewModel.selectManualQuality(stream, exoPlayer.currentPosition)
                    activeSheet = null
                },
                onDismiss = { activeSheet = null }
            )
        }

        // Audio Track Floating Dialog (styled with headphones header, crimson selection & equalizer)
        if (activeSheet == PlayerSheetType.AUDIO) {
            AudioTrackDialog(
                embeddedTracks = embeddedAudioTracks,
                apiDubs = playerState.availableDubs,
                activeDubSubjectId = playerState.activeStreamSubjectId,
                onSelectEmbedded = { opt ->
                    val builder = exoPlayer.trackSelectionParameters.buildUpon()
                    builder.setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
                    builder.setOverrideForType(TrackSelectionOverride(opt.trackGroup.mediaTrackGroup, opt.trackIndex))
                    exoPlayer.trackSelectionParameters = builder.build()
                    activeSheet = null
                },
                onSelectDub = { dub ->
                    viewModel.switchDubTrack(dub, exoPlayer.currentPosition)
                    activeSheet = null
                },
                onDismiss = { activeSheet = null }
            )
        }

        // Bottom Sheets (Subtitles, Speed)
        if (activeSheet != null && activeSheet != PlayerSheetType.AUDIO && activeSheet != PlayerSheetType.QUALITY) {
            ModalBottomSheet(
                onDismissRequest = { activeSheet = null },
                containerColor = ObsidianSurface,
                contentColor = TextPrimary
            ) {
                when (activeSheet!!) {
                    PlayerSheetType.QUALITY -> Unit
                    PlayerSheetType.AUDIO -> Unit
                    PlayerSheetType.SUBTITLES -> {
                        SubtitleSelectorSheet(
                            captions = playerState.captions,
                            selectedCaption = playerState.selectedCaption,
                            embeddedTextTracks = embeddedTextTracks,
                            selectedEmbeddedKey = selectedEmbeddedTextKey,
                            subtitleDelayMs = playerState.subtitleDelayMs,
                            subtitleError = playerState.subtitleErrorMessage,
                            onSelectOff = {
                                selectedEmbeddedTextKey = null
                                viewModel.selectExternalCaption(null)
                                val b = exoPlayer.trackSelectionParameters.buildUpon()
                                b.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                                exoPlayer.trackSelectionParameters = b.build()
                                activeSheet = null
                            },
                            onSelectCaption = { caption ->
                                selectedEmbeddedTextKey = null
                                val b = exoPlayer.trackSelectionParameters.buildUpon()
                                b.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                                exoPlayer.trackSelectionParameters = b.build()
                                viewModel.selectExternalCaption(caption)
                                activeSheet = null
                            },
                            onSelectEmbeddedText = { opt ->
                                viewModel.selectExternalCaption(null)
                                selectedEmbeddedTextKey = "${opt.groupIndex}_${opt.trackIndex}"
                                val b = exoPlayer.trackSelectionParameters.buildUpon()
                                b.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                                b.setOverrideForType(TrackSelectionOverride(opt.trackGroup.mediaTrackGroup, opt.trackIndex))
                                exoPlayer.trackSelectionParameters = b.build()
                                activeSheet = null
                            },
                            onAdjustDelay = { newDelay -> viewModel.setSubtitleDelayMs(newDelay) }
                        )
                    }
                    PlayerSheetType.SPEED -> {
                        SpeedSelectorSheet(
                            currentSpeed = playerState.playbackSpeed,
                            onSelectSpeed = { speed ->
                                viewModel.setPlaybackSpeed(speed)
                                activeSheet = null
                            }
                        )
                    }
                    PlayerSheetType.DIAGNOSTICS -> {
                        DiagnosticsSheet(state = playerState.diagnosticsState)
                    }
                    PlayerSheetType.VLC -> {
                        VlcExternalSheet(
                            sources = playerState.vlcSources,
                            error = playerState.vlcError,
                            onOpenExternal = { url ->
                                runCatching {
                                    val intent = Intent(Intent.ACTION_VIEW).apply {
                                        setDataAndType(Uri.parse(url), "video/*")
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                    context.startActivity(Intent.createChooser(intent, "Open stream with"))
                                }
                                activeSheet = null
                            }
                        )
                    }
                }
            }
        }
    }
}

private fun findHttpResponseCodeException(error: Throwable?): HttpDataSource.InvalidResponseCodeException? {
    var cursor: Throwable? = error
    var depth = 0
    while (cursor != null && depth < 10) {
        if (cursor is HttpDataSource.InvalidResponseCodeException) return cursor
        cursor = cursor.cause
        depth++
    }
    return null
}

private fun classifyExoPlayerError(error: PlaybackException): String {
    val httpEx = findHttpResponseCodeException(error)
    return when {
        httpEx != null -> when (httpEx.responseCode) {
            401 -> "Stream unauthorized (HTTP 401)."
            403 -> "Stream URL expired or blocked by CDN (HTTP 403). Tap Retry to fetch a fresh signed URL."
            404 -> "Stream media segment not found on CDN (HTTP 404)."
            426 -> "CDN rejected this network or IP (HTTP 426). CineStream's upstream CDN blocks cloud/emulator IPs and certain regions — try Switch Quality, Retry, or test on a real device/different network."
            429 -> "CDN rate limit reached (HTTP 429). Please wait and retry."
            in 500..599 -> "CDN server error (HTTP ${httpEx.responseCode})."
            else -> "Stream HTTP error ${httpEx.responseCode}."
        }
        error.errorCode == PlaybackException.ERROR_CODE_DECODING_FAILED ||
            error.errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ->
            "Unsupported video/audio codec on this device (try switching to a 720p/1080p H.264 MP4 stream)."
        error.errorCode == PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED ||
            error.errorCode == PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED ->
            "DASH/HLS manifest error. Try selecting a direct MP4 quality source."
        error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
            error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ->
            "Network connection dropped or timed out during streaming."
        else -> error.localizedMessage ?: "Playback failed (code ${error.errorCode})."
    }
}

@Composable
private fun PlayerToolPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    tag: String
) {
    TextButton(
        onClick = onClick,
        modifier = Modifier.testTag(tag)
    ) {
        Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(5.dp))
        Text(text = label, style = MaterialTheme.typography.labelLarge, color = Color.White)
    }
}

@Composable
private fun PlayerSelectionDialogContainer(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    dialogTestTag: String,
    closeTestTag: String,
    closeContentDescription: String,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BoxWithConstraints(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.48f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
        ) {
            val isLandscape = maxWidth > maxHeight
            val dialogWidth = if (isLandscape) {
                (maxWidth * 0.60f).coerceAtMost(480.dp)
            } else {
                (maxWidth * 0.90f).coerceAtMost(420.dp)
            }
            val maxDialogHeight = maxHeight * 0.65f

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = PlayerDialogBg,
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                shadowElevation = 24.dp,
                modifier = Modifier
                    .width(dialogWidth)
                    .wrapContentHeight()
                    .heightIn(max = maxDialogHeight)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .testTag(dialogTestTag)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .wrapContentHeight()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .padding(start = 16.dp, end = 4.dp)
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = PlayerDialogAccent,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 17.sp
                            ),
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag(closeTestTag)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = closeContentDescription,
                                tint = TextPrimary.copy(alpha = 0.88f),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    HorizontalDivider(color = Color.White.copy(alpha = 0.07f))

                    content()
                }
            }
        }
    }
}

@Composable
private fun VideoQualityDialog(
    streams: List<StreamSource>,
    selectedStream: StreamSource?,
    onSelect: (StreamSource) -> Unit,
    onDismiss: () -> Unit
) {
    PlayerSelectionDialogContainer(
        title = "Video Quality",
        icon = Icons.Filled.HighQuality,
        dialogTestTag = "player_quality_dialog",
        closeTestTag = "quality_dialog_close",
        closeContentDescription = "Close Video Quality",
        onDismiss = onDismiss
    ) {
        LazyColumn(
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
        ) {
            if (streams.isEmpty()) {
                item {
                    Text(
                        text = "No quality sources available for this title.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 12.dp)
                    )
                }
            } else {
                items(streams.size, key = { idx -> "q_${idx}_${streams[idx].normalizedQualityLabel}" }) { idx ->
                    val stream = streams[idx]
                    val isSelected = stream.url == selectedStream?.url
                    val qLabel = stream.normalizedQualityLabel
                    val tierName = when {
                        qLabel.startsWith("2160") || qLabel.contains("4K", true) -> "$qLabel (Ultra HD)"
                        qLabel.startsWith("1080") -> "$qLabel (Full HD)"
                        qLabel.startsWith("720") -> "$qLabel (HD)"
                        qLabel.startsWith("480") || qLabel.startsWith("360") -> "$qLabel (SD)"
                        else -> qLabel
                    }
                    val subMeta = buildString {
                        stream.codec?.takeIf { it.isNotBlank() }?.let { append(it.uppercase()) }
                        if (stream.sizeMb > 0) {
                            if (isNotEmpty()) append(" • ")
                            append("${stream.sizeMb} MB")
                        }
                    }.takeIf { it.isNotEmpty() }
                    val formatBadge = stream.format?.takeIf { it.isNotBlank() }?.uppercase() ?: "MP4"

                    PlayerSelectionRow(
                        title = tierName,
                        subtitle = subMeta,
                        badge = formatBadge,
                        isSelected = isSelected,
                        onClick = { onSelect(stream) },
                        modifier = Modifier.testTag("player_quality_option_$qLabel")
                    )
                }
            }
        }
    }
}

@Composable
private fun AudioTrackDialog(
    embeddedTracks: List<EmbeddedTrackOption>,
    apiDubs: List<com.example.data.model.DubOption>,
    activeDubSubjectId: String,
    onSelectEmbedded: (EmbeddedTrackOption) -> Unit,
    onSelectDub: (com.example.data.model.DubOption) -> Unit,
    onDismiss: () -> Unit
) {
    PlayerSelectionDialogContainer(
        title = "Audio Track",
        icon = Icons.Filled.Headphones,
        dialogTestTag = "player_audio_dialog",
        closeTestTag = "audio_dialog_close",
        closeContentDescription = "Close Audio Track",
        onDismiss = onDismiss
    ) {
        LazyColumn(
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
        ) {
            if (apiDubs.isEmpty() && embeddedTracks.isEmpty()) {
                item {
                    Text(
                        text = "Default stream audio is active for this source.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 12.dp)
                    )
                }
            }

            if (apiDubs.isNotEmpty()) {
                items(apiDubs.size, key = { idx -> "dub_${idx}_${apiDubs[idx].subjectId.orEmpty()}" }) { idx ->
                    val dub = apiDubs[idx]
                    val isSel = dub.subjectId == activeDubSubjectId
                    val shortCode = deriveAudioShortCode(dub.language, dub.displayName)
                    PlayerSelectionRow(
                        title = dub.displayName,
                        subtitle = null,
                        badge = shortCode,
                        isSelected = isSel,
                        onClick = { onSelectDub(dub) },
                        modifier = Modifier.testTag("player_dub_${dub.subjectId.orEmpty()}")
                    )
                }
            }

            if (embeddedTracks.isNotEmpty() && (apiDubs.isEmpty() || embeddedTracks.size > 1)) {
                if (apiDubs.isNotEmpty()) {
                    item {
                        HorizontalDivider(
                            color = Color.White.copy(alpha = 0.08f),
                            modifier = Modifier.padding(vertical = 2.dp)
                        )
                    }
                }
                items(
                    items = embeddedTracks,
                    key = { track -> "emb_${track.groupIndex}_${track.trackIndex}" }
                ) { track ->
                    val shortCode = deriveAudioShortCode(track.language, track.label)
                    PlayerSelectionRow(
                        title = track.label,
                        subtitle = null,
                        badge = shortCode,
                        isSelected = track.isSelected,
                        onClick = { onSelectEmbedded(track) },
                        modifier = Modifier.testTag("player_embedded_audio_${track.groupIndex}_${track.trackIndex}")
                    )
                }
            }
        }
    }
}

@Composable
private fun PlayerSelectionRow(
    title: String,
    subtitle: String?,
    badge: String?,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (isSelected) PlayerDialogSelectedBg else PlayerDialogItemBg,
        border = if (isSelected) BorderStroke(1.2.dp, PlayerDialogAccent) else null,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp, max = 64.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(20.dp)
                    .border(
                        width = if (isSelected) 2.dp else 1.6.dp,
                        color = if (isSelected) PlayerDialogAccent else Color.White.copy(alpha = 0.45f),
                        shape = CircleShape
                    )
            ) {
                if (isSelected) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(PlayerDialogAccent)
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 14.5.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                    ),
                    color = if (isSelected) TextPrimary else TextPrimary.copy(alpha = 0.90f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (badge != null) {
                Spacer(modifier = Modifier.width(10.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (isSelected) PlayerDialogAccent else PlayerDialogBadgeBg
                ) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.5.sp,
                            letterSpacing = 0.3.sp
                        ),
                        color = if (isSelected) TextPrimary else TextPrimary.copy(alpha = 0.85f),
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                    )
                }
            }

            Box(
                contentAlignment = Alignment.CenterEnd,
                modifier = Modifier.width(26.dp)
            ) {
                if (isSelected) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = "Selected",
                        tint = PlayerDialogAccent,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

private fun deriveAudioShortCode(rawCode: String?, displayName: String): String? {
    val cleanCode = rawCode
        ?.trim()
        ?.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) && !it.equals("und", ignoreCase = true) }
        ?.substringBefore('-')
        ?.substringBefore('_')
        ?.uppercase()
    if (cleanCode != null) {
        return when (cleanCode) {
            "JPN" -> "JA"
            "ENG" -> "EN"
            "HIN" -> "HI"
            "TAM" -> "TA"
            "TEL" -> "TE"
            else -> cleanCode.take(3)
        }
    }
    val lower = displayName.lowercase()
    return when {
        "japanese" in lower || "jap" in lower -> "JA"
        "english" in lower || "eng" in lower -> "EN"
        "hindi" in lower -> "HI"
        "tamil" in lower -> "TA"
        "telugu" in lower -> "TE"
        "malayalam" in lower -> "ML"
        "kannada" in lower -> "KN"
        "bengali" in lower -> "BN"
        "punjabi" in lower -> "PA"
        "marathi" in lower -> "MR"
        "korean" in lower -> "KO"
        "chinese" in lower || "mandarin" in lower || "cantonese" in lower -> "ZH"
        "spanish" in lower -> "ES"
        "french" in lower -> "FR"
        "german" in lower -> "DE"
        "arabic" in lower -> "AR"
        "indonesian" in lower -> "ID"
        "thai" in lower -> "TH"
        "russian" in lower -> "RU"
        "portuguese" in lower -> "PT"
        "italian" in lower -> "IT"
        "turkish" in lower -> "TR"
        "original" in lower -> "OG"
        displayName.isNotBlank() -> displayName.take(2).uppercase()
        else -> null
    }
}

@Composable
private fun SubtitleSelectorSheet(
    captions: List<com.example.data.model.CaptionTrack>,
    selectedCaption: com.example.data.model.CaptionTrack?,
    embeddedTextTracks: List<EmbeddedTrackOption>,
    selectedEmbeddedKey: String?,
    subtitleDelayMs: Long,
    subtitleError: String?,
    onSelectOff: () -> Unit,
    onSelectCaption: (com.example.data.model.CaptionTrack) -> Unit,
    onSelectEmbeddedText: (EmbeddedTrackOption) -> Unit,
    onAdjustDelay: (Long) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Text("Subtitles & Timing", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
            if (subtitleError != null) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(subtitleError, style = MaterialTheme.typography.bodyMedium, color = CinemaRed)
            }
            Spacer(modifier = Modifier.height(10.dp))
            // Subtitle Delay Controls
            Surface(
                color = ObsidianElevated,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Subtitle Delay", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton(onClick = { onAdjustDelay(subtitleDelayMs - 500L) }) { Text("-0.5s") }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "${subtitleDelayMs / 1000.0}s",
                            style = MaterialTheme.typography.labelLarge,
                            color = CinemaRed
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        OutlinedButton(onClick = { onAdjustDelay(subtitleDelayMs + 500L) }) { Text("+0.5s") }
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        }
        item {
            val isOff = selectedCaption == null && selectedEmbeddedKey == null
            Surface(
                color = if (isOff) CinemaRed.copy(alpha = 0.16f) else ObsidianElevated,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onSelectOff)
            ) {
                Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Off", color = TextPrimary, modifier = Modifier.weight(1f))
                    if (isOff) Icon(Icons.Filled.Check, contentDescription = null, tint = CinemaRed)
                }
            }
        }
        if (embeddedTextTracks.isNotEmpty()) {
            item {
                Text("Embedded Subtitles", style = MaterialTheme.typography.labelLarge, color = CinemaRed)
            }
            items(embeddedTextTracks) { track ->
                val key = "${track.groupIndex}_${track.trackIndex}"
                val isSel = key == selectedEmbeddedKey
                Surface(
                    color = if (isSel) CinemaRed.copy(alpha = 0.16f) else ObsidianElevated,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectEmbeddedText(track) }
                ) {
                    Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(track.label, color = TextPrimary, modifier = Modifier.weight(1f))
                        if (isSel) Icon(Icons.Filled.Check, contentDescription = null, tint = CinemaRed)
                    }
                }
            }
        }
        if (captions.isNotEmpty()) {
            item {
                Text("External Captions (CineStream)", style = MaterialTheme.typography.labelLarge, color = CinemaRed)
            }
            items(captions) { caption ->
                val isSel = selectedCaption?.url == caption.url && selectedEmbeddedKey == null
                Surface(
                    color = if (isSel) CinemaRed.copy(alpha = 0.16f) else ObsidianElevated,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectCaption(caption) }
                ) {
                    Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(caption.language ?: "Subtitle", color = TextPrimary)
                            if (!caption.code.isNullOrBlank()) {
                                Text(caption.code.uppercase(), style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                            }
                        }
                        if (isSel) Icon(Icons.Filled.Check, contentDescription = null, tint = CinemaRed)
                    }
                }
            }
        }
    }
}

@Composable
private fun SpeedSelectorSheet(
    currentSpeed: Float,
    onSelectSpeed: (Float) -> Unit
) {
    val speeds = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
    Column(modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 28.dp)) {
        Text("Playback Speed", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
        Spacer(modifier = Modifier.height(12.dp))
        speeds.forEach { spd ->
            val isSel = currentSpeed == spd
            Surface(
                color = if (isSel) CinemaRed.copy(alpha = 0.16f) else ObsidianElevated,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
                    .clickable { onSelectSpeed(spd) }
            ) {
                Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${spd}x", color = TextPrimary, modifier = Modifier.weight(1f))
                    if (isSel) Icon(Icons.Filled.Check, contentDescription = null, tint = CinemaRed)
                }
            }
        }
    }
}

@Composable
private fun DiagnosticsSheet(state: ApiResult<com.example.data.model.DiagnosticsResponse>?) {
    Column(modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 28.dp)) {
        Text("Stream Diagnostics", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            "Server probe output for inspection only; does not guarantee client playback.",
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary
        )
        Spacer(modifier = Modifier.height(12.dp))
        when (state) {
            is ApiResult.Loading, null -> {
                Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = CinemaRed)
                }
            }
            is ApiResult.Error -> {
                Text(state.message, color = CinemaRed)
            }
            is ApiResult.Success -> {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(state.data.results) { item ->
                        Surface(
                            color = ObsidianElevated,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("${item.quality} (${item.format})", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                    Text(
                                        text = "HTTP ${item.status ?: "ERR"}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (item.playableCandidate) CinemaEmerald else CinemaRed
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text("Host: ${item.host.orEmpty()}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                Text(
                                    "Type: ${item.contentType ?: "-"} • Range: ${item.rangeSupported} • CORS: ${item.cors ?: "-"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VlcExternalSheet(
    sources: List<com.example.data.model.NormalizedStreamSource>,
    error: String?,
    onOpenExternal: (String) -> Unit
) {
    Column(modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 28.dp)) {
        Text("External Player (VLC / Direct MP4)", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
        Spacer(modifier = Modifier.height(8.dp))
        if (error != null) {
            Text(error, color = CinemaRed)
        } else if (sources.isEmpty()) {
            CircularProgressIndicator(color = CinemaRed)
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(sources) { src ->
                    Surface(
                        color = ObsidianElevated,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { src.url?.let(onOpenExternal) }
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${src.quality} (${src.format})", color = TextPrimary)
                                Text("${src.sizeMb} MB • ${src.codec ?: "h264"}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                            }
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "Open external player", tint = CinemaRed)
                        }
                    }
                }
            }
        }
    }
}
