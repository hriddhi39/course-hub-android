package com.coursehub.hriddhi.lms.core.media

import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.coursehub.hriddhi.lms.core.designsystem.CourseHubPalette
import com.coursehub.hriddhi.lms.core.designsystem.GlassBadge
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.PlayerConstants
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.YouTubePlayer
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.listeners.AbstractYouTubePlayerListener
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.options.IFramePlayerOptions
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.views.YouTubePlayerView
import kotlinx.coroutines.delay

/**
 * Dual-Engine Video Player:
 * 1. Compliant YouTube Unlisted Player (for current Course Hub YouTube lessons) with custom Liquid Glass controls.
 * 2. Native Android Media3 (ExoPlayer) ready for future direct MP4/HLS streams & offline video playback.
 */
@Composable
fun CourseVideoPlayer(
    youtubeVideoId: String?,
    directStreamUrl: String?,
    startPositionSeconds: Int,
    onPositionChanged: (Int) -> Unit,
    onLessonCompleted: () -> Unit,
    modifier: Modifier = Modifier
) {
    when {
        !youtubeVideoId.isNullOrBlank() -> {
            YouTubeGlassPlayer(
                videoId = youtubeVideoId,
                startPositionSeconds = startPositionSeconds,
                onPositionChanged = onPositionChanged,
                onCompleted = onLessonCompleted,
                modifier = modifier
            )
        }
        !directStreamUrl.isNullOrBlank() -> {
            Media3DirectPlayer(
                streamUrl = directStreamUrl,
                startPositionSeconds = startPositionSeconds,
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
                    .background(Color.Black.copy(alpha = 0.7f))
            ) {
                Text("No video source attached to this lesson.", color = Color.White.copy(alpha = 0.75f))
            }
        }
    }
}

@Composable
private fun YouTubeGlassPlayer(
    videoId: String,
    startPositionSeconds: Int,
    onPositionChanged: (Int) -> Unit,
    onCompleted: () -> Unit,
    modifier: Modifier = Modifier
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    var playerRef by remember(videoId) { mutableStateOf<YouTubePlayer?>(null) }
    var isPlaying by remember(videoId) { mutableStateOf(false) }
    var isBuffering by remember(videoId) { mutableStateOf(true) }
    var currentSec by remember(videoId) { mutableFloatStateOf(startPositionSeconds.toFloat()) }
    var durationSec by remember(videoId) { mutableFloatStateOf(1f) }
    var speedIndex by remember(videoId) { mutableIntStateOf(1) }
    val speeds = listOf(
        0.75f to PlayerConstants.PlaybackRate.RATE_0_75,
        1.0f to PlayerConstants.PlaybackRate.RATE_1,
        1.25f to PlayerConstants.PlaybackRate.RATE_1_25,
        1.5f to PlayerConstants.PlaybackRate.RATE_1_5,
        2.0f to PlayerConstants.PlaybackRate.RATE_2
    )

    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(22.dp))
                .background(Color.Black)
        ) {
            AndroidView(
                factory = { ctx ->
                    YouTubePlayerView(ctx).apply {
                        enableAutomaticInitialization = false
                        lifecycleOwner.lifecycle.addObserver(this)
                        val options = IFramePlayerOptions.Builder()
                            .controls(0)
                            .rel(0)
                            .ivLoadPolicy(3)
                            .ccLoadPolicy(0)
                            .build()
                        initialize(object : AbstractYouTubePlayerListener() {
                            override fun onReady(youTubePlayer: YouTubePlayer) {
                                playerRef = youTubePlayer
                                youTubePlayer.loadVideo(videoId, startPositionSeconds.toFloat())
                                isBuffering = false
                            }

                            override fun onCurrentSecond(youTubePlayer: YouTubePlayer, second: Float) {
                                currentSec = second
                                if (second.toInt() % 10 == 0 && second > 0f) {
                                    onPositionChanged(second.toInt())
                                }
                            }

                            override fun onVideoDuration(youTubePlayer: YouTubePlayer, duration: Float) {
                                if (duration > 0f) durationSec = duration
                            }

                            override fun onStateChange(
                                youTubePlayer: YouTubePlayer,
                                state: PlayerConstants.PlayerState
                            ) {
                                isPlaying = state == PlayerConstants.PlayerState.PLAYING
                                isBuffering = state == PlayerConstants.PlayerState.BUFFERING
                                if (state == PlayerConstants.PlayerState.ENDED) {
                                    onPositionChanged(durationSec.toInt())
                                    onCompleted()
                                }
                            }
                        }, options)
                    }
                },
                update = { /* Video changes handled via key(videoId) by caller */ },
                modifier = Modifier.fillMaxSize()
            )

            if (isBuffering) {
                CircularProgressIndicator(
                    color = CourseHubPalette.AuroraAqua,
                    modifier = Modifier.align(Alignment.Center)
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        // Custom Liquid Glass Playback Controls Bar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(Color.Black.copy(alpha = 0.45f))
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Slider(
                value = currentSec.coerceIn(0f, durationSec.coerceAtLeast(1f)),
                onValueChange = { target ->
                    currentSec = target
                    playerRef?.seekTo(target)
                    onPositionChanged(target.toInt())
                },
                valueRange = 0f..durationSec.coerceAtLeast(1f),
                colors = SliderDefaults.colors(
                    thumbColor = CourseHubPalette.AuroraAqua,
                    activeTrackColor = CourseHubPalette.AuroraAqua,
                    inactiveTrackColor = Color.White.copy(alpha = 0.25f)
                )
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "${YouTubeUtils.formatDuration(currentSec.toInt())} / ${YouTubeUtils.formatDuration(durationSec.toInt())}",
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 12.sp
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = {
                        val t = (currentSec - 10f).coerceAtLeast(0f)
                        playerRef?.seekTo(t)
                    }) {
                        Icon(Icons.Rounded.Replay10, contentDescription = "Back 10s", tint = Color.White)
                    }
                    IconButton(onClick = {
                        if (isPlaying) playerRef?.pause() else playerRef?.play()
                    }) {
                        Icon(
                            if (isPlaying) Icons.Rounded.PauseCircle else Icons.Rounded.PlayCircle,
                            contentDescription = "Play/Pause",
                            tint = CourseHubPalette.AuroraAqua,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                    IconButton(onClick = {
                        val t = (currentSec + 10f).coerceAtMost(durationSec)
                        playerRef?.seekTo(t)
                    }) {
                        Icon(Icons.Rounded.Forward10, contentDescription = "Forward 10s", tint = Color.White)
                    }
                }
                GlassBadge(
                    text = "${speeds[speedIndex].first}x",
                    color = CourseHubPalette.AuroraLime,
                    modifier = Modifier.clickable {
                        speedIndex = (speedIndex + 1) % speeds.size
                        playerRef?.setPlaybackRate(speeds[speedIndex].second)
                    }
                )
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun Media3DirectPlayer(
    streamUrl: String,
    startPositionSeconds: Int,
    onPositionChanged: (Int) -> Unit,
    onCompleted: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var playbackSpeed by remember { mutableFloatStateOf(1f) }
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
        }
        exoPlayer.addListener(listener)
        onDispose {
            onPositionChanged((exoPlayer.currentPosition / 1000L).toInt())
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
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = exoPlayer
                    useController = true
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(22.dp))
                .background(Color.Black)
        )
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
