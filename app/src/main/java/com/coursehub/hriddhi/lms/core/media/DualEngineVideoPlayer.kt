package com.coursehub.hriddhi.lms.core.media

import android.content.pm.ActivityInfo
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.coursehub.hriddhi.lms.core.designsystem.CourseHubPalette
import com.coursehub.hriddhi.lms.core.designsystem.GlassBadge
import com.coursehub.hriddhi.lms.core.security.DynamicWatermarkOverlay
import com.coursehub.hriddhi.lms.core.security.findActivity
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.PlayerConstants
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.YouTubePlayer
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.listeners.AbstractYouTubePlayerListener
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.options.IFramePlayerOptions
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.views.YouTubePlayerView
import kotlinx.coroutines.delay

@Composable
fun CourseVideoPlayer(
    youtubeVideoId: String?,
    directStreamUrl: String?,
    startPositionSeconds: Int,
    watermarkName: String = "",
    watermarkEmail: String = "",
    watermarkUserId: String = "",
    showWatermark: Boolean = true,
    hasPrevious: Boolean = false,
    hasNext: Boolean = false,
    onPrevious: (() -> Unit)? = null,
    onNext: (() -> Unit)? = null,
    focusMode: Boolean = false,
    onToggleFocusMode: (() -> Unit)? = null,
    onPositionChanged: (Int) -> Unit,
    onLessonCompleted: () -> Unit,
    modifier: Modifier = Modifier
) {
    when {
        !youtubeVideoId.isNullOrBlank() -> {
            YouTubeProGlassPlayer(
                videoId = youtubeVideoId,
                startPositionSeconds = startPositionSeconds.coerceAtLeast(0),
                watermarkName = watermarkName,
                watermarkEmail = watermarkEmail,
                watermarkUserId = watermarkUserId,
                showWatermark = showWatermark,
                hasPrevious = hasPrevious,
                hasNext = hasNext,
                onPrevious = onPrevious,
                onNext = onNext,
                focusMode = focusMode,
                onToggleFocusMode = onToggleFocusMode,
                onPositionChanged = onPositionChanged,
                onCompleted = onLessonCompleted,
                modifier = modifier
            )
        }
        !directStreamUrl.isNullOrBlank() -> {
            Media3DirectPlayer(
                streamUrl = directStreamUrl,
                startPositionSeconds = startPositionSeconds.coerceAtLeast(0),
                watermarkName = watermarkName,
                watermarkEmail = watermarkEmail,
                watermarkUserId = watermarkUserId,
                showWatermark = showWatermark,
                onPositionChanged = onPositionChanged,
                onCompleted = onLessonCompleted,
                modifier = modifier
            )
        }
        else -> {
            Box(
                contentAlignment = Alignment.Center,
                modifier = modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color.Black.copy(alpha = 0.72f))
                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(22.dp))
            ) {
                Text("No video source attached to this lesson.", color = Color.White.copy(alpha = 0.75f))
            }
        }
    }
}

@Composable
private fun YouTubeProGlassPlayer(
    videoId: String,
    startPositionSeconds: Int,
    watermarkName: String,
    watermarkEmail: String,
    watermarkUserId: String,
    showWatermark: Boolean,
    hasPrevious: Boolean,
    hasNext: Boolean,
    onPrevious: (() -> Unit)?,
    onNext: (() -> Unit)?,
    focusMode: Boolean,
    onToggleFocusMode: (() -> Unit)?,
    onPositionChanged: (Int) -> Unit,
    onCompleted: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var retryCounter by remember(videoId) { mutableIntStateOf(0) }
    var playerRef by remember(videoId, retryCounter) { mutableStateOf<YouTubePlayer?>(null) }
    val playerViewHolder = remember(videoId, retryCounter) { arrayOfNulls<YouTubePlayerView>(1) }
    var isReady by remember(videoId, retryCounter) { mutableStateOf(false) }
    var playerError by remember(videoId, retryCounter) { mutableStateOf<String?>(null) }
    var isPlaying by remember(videoId, retryCounter) { mutableStateOf(false) }
    var isBuffering by remember(videoId, retryCounter) { mutableStateOf(true) }
    var currentSec by remember(videoId) { mutableFloatStateOf(startPositionSeconds.toFloat()) }
    var scrubbingSec by remember(videoId) { mutableStateOf<Float?>(null) }
    var durationSec by remember(videoId) { mutableFloatStateOf(1f) }
    var showHud by remember(videoId) { mutableStateOf(true) }
    var isFullscreen by remember { mutableStateOf(false) }
    var lastReportedSec by remember(videoId) { mutableIntStateOf(startPositionSeconds) }
    var speedIndex by remember(videoId) { mutableIntStateOf(2) }

    val speeds = remember {
        listOf(
            0.5f to PlayerConstants.PlaybackRate.RATE_0_5,
            0.75f to PlayerConstants.PlaybackRate.RATE_0_75,
            1.0f to PlayerConstants.PlaybackRate.RATE_1,
            1.25f to PlayerConstants.PlaybackRate.RATE_1_25,
            1.5f to PlayerConstants.PlaybackRate.RATE_1_5,
            2.0f to PlayerConstants.PlaybackRate.RATE_2
        )
    }

    // Timeout safety: never spin forever if WebView/YouTube fails to initialize
    LaunchedEffect(videoId, retryCounter) {
        delay(12_000)
        if (!isReady && playerError == null) {
            isBuffering = false
            playerError = "Video took too long to load. Tap Retry or check your internet connection."
        }
    }

    LaunchedEffect(showHud, isPlaying) {
        if (showHud && isPlaying) {
            delay(3500)
            showHud = false
        }
    }

    DisposableEffect(isFullscreen) {
        val activity = context.findActivity()
        if (activity != null) {
            runCatching {
                val controller = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
                if (isFullscreen) {
                    activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                    controller.hide(WindowInsetsCompat.Type.systemBars())
                    controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                } else {
                    activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                    controller.show(WindowInsetsCompat.Type.systemBars())
                }
            }
        }
        onDispose {
            val act = context.findActivity()
            if (act != null && isFullscreen) {
                runCatching {
                    act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                    WindowCompat.getInsetsController(act.window, act.window.decorView)
                        .show(WindowInsetsCompat.Type.systemBars())
                }
            }
        }
    }

    DisposableEffect(videoId, retryCounter) {
        onDispose {
            runCatching {
                playerViewHolder[0]?.let { view ->
                    lifecycleOwner.lifecycle.removeObserver(view)
                    view.release()
                }
            }
            playerViewHolder[0] = null
            playerRef = null
        }
    }

    val safeMax = durationSec.coerceAtLeast(1f)
    val displaySec = (scrubbingSec ?: currentSec).coerceIn(0f, safeMax)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (isFullscreen) Modifier.height(290.dp)
                else Modifier.aspectRatio(16f / 9f)
            )
            .clip(RoundedCornerShape(if (isFullscreen) 12.dp else 22.dp))
            .background(Color.Black)
            .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(if (isFullscreen) 12.dp else 22.dp))
    ) {
        if (playerError != null) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.fillMaxSize().padding(16.dp)
            ) {
                Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = CourseHubPalette.AuroraCoral, modifier = Modifier.size(34.dp))
                Spacer(Modifier.height(6.dp))
                Text(
                    text = playerError.orEmpty(),
                    color = Color.White,
                    fontSize = 12.5.sp,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(10.dp))
                GlassBadge(
                    text = "Tap to Retry",
                    color = CourseHubPalette.AuroraAqua,
                    modifier = Modifier.clickable {
                        playerError = null
                        isBuffering = true
                        retryCounter++
                    }
                )
            }
        } else {
            key(videoId, retryCounter) {
                AndroidView(
                    factory = { ctx ->
                        YouTubePlayerView(ctx).apply {
                            playerViewHolder[0] = this
                            enableAutomaticInitialization = false
                            runCatching {
                                lifecycleOwner.lifecycle.addObserver(this)
                                val options = IFramePlayerOptions.Builder()
                                    .controls(0)
                                    .rel(0)
                                    .ivLoadPolicy(3)
                                    .ccLoadPolicy(0)
                                    .origin("https://www.youtube.com")
                                    .build()
                                // handleNetworkEvents = false prevents hanging on Android 13-15 network observer!
                                initialize(
                                    object : AbstractYouTubePlayerListener() {
                                        override fun onReady(youTubePlayer: YouTubePlayer) {
                                            playerRef = youTubePlayer
                                            isReady = true
                                            youTubePlayer.loadVideo(videoId, startPositionSeconds.toFloat())
                                            isBuffering = false
                                        }

                                        override fun onCurrentSecond(youTubePlayer: YouTubePlayer, second: Float) {
                                            currentSec = second
                                            if (isBuffering && second > 0f) isBuffering = false
                                            val secInt = second.toInt()
                                            if (secInt - lastReportedSec >= 10 || (secInt > 0 && secInt < lastReportedSec)) {
                                                lastReportedSec = secInt
                                                onPositionChanged(secInt)
                                            }
                                        }

                                        override fun onVideoDuration(youTubePlayer: YouTubePlayer, duration: Float) {
                                            if (duration > 0f) durationSec = duration
                                        }

                                        override fun onError(
                                            youTubePlayer: YouTubePlayer,
                                            error: PlayerConstants.PlayerError
                                        ) {
                                            isBuffering = false
                                            playerError = when (error) {
                                                PlayerConstants.PlayerError.VIDEO_NOT_PLAYABLE_IN_EMBEDDED_PLAYER ->
                                                    "Embedding is disabled on this YouTube video. Enable 'Allow embedding' in YouTube Studio."
                                                PlayerConstants.PlayerError.VIDEO_NOT_FOUND ->
                                                    "YouTube video not found or set to Private (use Unlisted)."
                                                else -> "Video playback error: ${error.name}"
                                            }
                                        }

                                        override fun onStateChange(
                                            youTubePlayer: YouTubePlayer,
                                            state: PlayerConstants.PlayerState
                                        ) {
                                            isPlaying = state == PlayerConstants.PlayerState.PLAYING
                                            isBuffering = state == PlayerConstants.PlayerState.BUFFERING
                                            if (state == PlayerConstants.PlayerState.VIDEO_CUED ||
                                                state == PlayerConstants.PlayerState.UNSTARTED ||
                                                state == PlayerConstants.PlayerState.PAUSED
                                            ) {
                                                isBuffering = false
                                            }
                                            if (state == PlayerConstants.PlayerState.ENDED) {
                                                isBuffering = false
                                                onPositionChanged(durationSec.toInt())
                                                onCompleted()
                                            }
                                        }
                                    },
                                    false,
                                    options
                                )
                            }.onFailure { err ->
                                isBuffering = false
                                playerError = err.message ?: "Unable to initialize video player."
                            }
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        // Transparent Gesture Shield
        if (playerError == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(videoId) {
                        detectTapGestures(
                            onTap = { showHud = !showHud },
                            onDoubleTap = { offset ->
                                val isRightSide = offset.x > size.width / 2f
                                val target = if (isRightSide) {
                                    (currentSec + 10f).coerceAtMost(safeMax)
                                } else {
                                    (currentSec - 10f).coerceAtLeast(0f)
                                }
                                currentSec = target
                                playerRef?.seekTo(target)
                                showHud = true
                            }
                        )
                    }
            )
        }

        // Dynamic Moving Anti-Piracy Watermark over Video
        if (showWatermark && watermarkEmail.isNotBlank()) {
            DynamicWatermarkOverlay(
                email = watermarkEmail,
                userId = watermarkUserId,
                fullName = watermarkName
            )
        }

        if (isBuffering && playerError == null) {
            CircularProgressIndicator(
                color = CourseHubPalette.AuroraAqua,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        // Floating Liquid Glass HUD Overlay
        AnimatedVisibility(
            visible = showHud && playerError == null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.Black.copy(alpha = 0.55f),
                                Color.Black.copy(alpha = 0.15f),
                                Color.Black.copy(alpha = 0.78f)
                            )
                        )
                    )
                    .padding(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier.align(Alignment.TopEnd)
                ) {
                    GlassBadge(
                        text = "${speeds[speedIndex].first}x",
                        color = CourseHubPalette.AuroraLime,
                        modifier = Modifier.clickable {
                            speedIndex = (speedIndex + 1) % speeds.size
                            playerRef?.setPlaybackRate(speeds[speedIndex].second)
                        }
                    )
                    if (onToggleFocusMode != null) {
                        Spacer(Modifier.width(6.dp))
                        IconButton(onClick = onToggleFocusMode, modifier = Modifier.size(34.dp)) {
                            Icon(
                                if (focusMode) Icons.Rounded.CenterFocusStrong else Icons.Rounded.CenterFocusWeak,
                                contentDescription = "Focus Mode",
                                tint = if (focusMode) CourseHubPalette.AuroraAqua else Color.White
                            )
                        }
                    }
                    Spacer(Modifier.width(4.dp))
                    IconButton(onClick = { isFullscreen = !isFullscreen }, modifier = Modifier.size(34.dp)) {
                        Icon(
                            if (isFullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                            contentDescription = "Fullscreen",
                            tint = Color.White
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.align(Alignment.Center)
                ) {
                    if (hasPrevious && onPrevious != null) {
                        IconButton(onClick = onPrevious) {
                            Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous", tint = Color.White)
                        }
                    }
                    IconButton(onClick = {
                        val t = (currentSec - 10f).coerceAtLeast(0f)
                        currentSec = t
                        playerRef?.seekTo(t)
                    }) {
                        Icon(Icons.Rounded.Replay10, contentDescription = "Back 10s", tint = Color.White)
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(54.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.22f))
                            .border(1.dp, Color.White.copy(alpha = 0.55f), CircleShape)
                            .clickable {
                                val p = playerRef
                                if (p != null) {
                                    if (isPlaying) p.pause() else p.play()
                                } else {
                                    isBuffering = true
                                    retryCounter++
                                }
                            }
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = "Play/Pause",
                            tint = Color.White,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                    IconButton(onClick = {
                        val t = (currentSec + 10f).coerceAtMost(safeMax)
                        currentSec = t
                        playerRef?.seekTo(t)
                    }) {
                        Icon(Icons.Rounded.Forward10, contentDescription = "Forward 10s", tint = Color.White)
                    }
                    if (hasNext && onNext != null) {
                        IconButton(onClick = onNext) {
                            Icon(Icons.Rounded.SkipNext, contentDescription = "Next", tint = Color.White)
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                ) {
                    Slider(
                        value = displaySec,
                        onValueChange = { target -> scrubbingSec = target },
                        onValueChangeFinished = {
                            val finalSec = (scrubbingSec ?: currentSec).coerceIn(0f, safeMax)
                            currentSec = finalSec
                            scrubbingSec = null
                            playerRef?.seekTo(finalSec)
                            onPositionChanged(finalSec.toInt())
                        },
                        valueRange = 0f..safeMax,
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = CourseHubPalette.AuroraAqua,
                            inactiveTrackColor = Color.White.copy(alpha = 0.28f)
                        ),
                        modifier = Modifier.height(26.dp)
                    )
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)
                    ) {
                        Text(
                            text = "${YouTubeUtils.formatDuration(displaySec.toInt())} / ${YouTubeUtils.formatDuration(safeMax.toInt())}",
                            color = Color.White.copy(alpha = 0.9f),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "Protected Stream",
                            color = CourseHubPalette.AuroraAqua,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun Media3DirectPlayer(
    streamUrl: String,
    startPositionSeconds: Int,
    watermarkName: String,
    watermarkEmail: String,
    watermarkUserId: String,
    showWatermark: Boolean,
    onPositionChanged: (Int) -> Unit,
    onCompleted: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var playbackSpeed by remember { mutableFloatStateOf(1f) }
    var streamError by remember(streamUrl) { mutableStateOf<String?>(null) }

    val exoPlayer = remember(streamUrl) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(streamUrl))
            prepare()
            if (startPositionSeconds > 0) seekTo(startPositionSeconds * 1000L)
            playWhenReady = true
        }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) {
                    onCompleted()
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                streamError = error.localizedMessage ?: "Direct stream playback failed."
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            runCatching { onPositionChanged((exoPlayer.currentPosition / 1000L).toInt()) }
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    LaunchedEffect(exoPlayer) {
        while (true) {
            delay(10_000)
            if (exoPlayer.isPlaying) {
                onPositionChanged((exoPlayer.currentPosition / 1000L).toInt())
            }
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(22.dp))
                .background(Color.Black)
        ) {
            if (streamError != null) {
                Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
                    Text(streamError.orEmpty(), color = CourseHubPalette.AuroraCoral, textAlign = TextAlign.Center)
                }
            } else {
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            player = exoPlayer
                            useController = true
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
            if (showWatermark && watermarkEmail.isNotBlank()) {
                DynamicWatermarkOverlay(
                    email = watermarkEmail,
                    userId = watermarkUserId,
                    fullName = watermarkName
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(
            horizontalArrangement = Arrangement.End,
            modifier = Modifier.fillMaxWidth()
        ) {
            GlassBadge(
                text = "Media3 • ${playbackSpeed}x",
                color = CourseHubPalette.AuroraAqua,
                modifier = Modifier.clickable {
                    playbackSpeed = when (playbackSpeed) {
                        1f -> 1.25f
                        1.25f -> 1.5f
                        1.5f -> 2f
                        else -> 1f
                    }
                    exoPlayer.playbackParameters = PlaybackParameters(playbackSpeed)
                }
            )
        }
    }
}
