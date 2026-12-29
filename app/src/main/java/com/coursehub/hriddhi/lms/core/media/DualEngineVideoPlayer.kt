package com.coursehub.hriddhi.lms.core.media

import android.annotation.SuppressLint
import android.content.pm.ActivityInfo
import android.os.Build
import android.view.WindowManager
import android.graphics.Color as AndroidColor
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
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
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.coursehub.hriddhi.lms.core.config.AppConfig
import com.coursehub.hriddhi.lms.core.designsystem.CourseHubPalette
import com.coursehub.hriddhi.lms.core.designsystem.GlassBadge
import com.coursehub.hriddhi.lms.core.designsystem.LocalGlassColors
import com.coursehub.hriddhi.lms.core.security.DynamicWatermarkOverlay
import com.coursehub.hriddhi.lms.core.security.findActivity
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
    isFullscreen: Boolean = false,
    onToggleFullscreen: (() -> Unit)? = null,
    onPositionChanged: (Int) -> Unit,
    onLessonCompleted: () -> Unit,
    onPlayingStateChanged: ((Boolean) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    when {
        !youtubeVideoId.isNullOrBlank() -> {
            YouTubeWebViewGlassPlayer(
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
                isFullscreen = isFullscreen,
                onToggleFullscreen = onToggleFullscreen,
                onPositionChanged = onPositionChanged,
                onCompleted = onLessonCompleted,
                onPlayingStateChanged = onPlayingStateChanged,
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
                isFullscreen = isFullscreen,
                onToggleFullscreen = onToggleFullscreen,
                onPositionChanged = onPositionChanged,
                onCompleted = onLessonCompleted,
                onPlayingStateChanged = onPlayingStateChanged,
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

private fun formatYouTubeQualityLabel(code: String): String = when (code.lowercase()) {
    "highres" -> "4K"
    "hd2160" -> "2160p"
    "hd1440" -> "1440p"
    "hd1080" -> "1080p"
    "hd720" -> "720p"
    "large" -> "480p"
    "medium" -> "360p"
    "small" -> "240p"
    "tiny" -> "144p"
    else -> ""
}

private class YouTubeBridge(
    private val mainHandler: Handler,
    private val onReadyCb: () -> Unit,
    private val onStateCb: (Int) -> Unit,
    private val onTimeCb: (Float, Float) -> Unit,
    private val onQualityCb: (String) -> Unit,
    private val onErrorCb: (Int) -> Unit
) {
    @JavascriptInterface
    fun onReady() {
        mainHandler.post { onReadyCb() }
    }

    @JavascriptInterface
    fun onStateChange(state: Int) {
        mainHandler.post { onStateCb(state) }
    }

    @JavascriptInterface
    fun onTimeUpdate(current: Float, duration: Float) {
        mainHandler.post { onTimeCb(current, duration) }
    }

    @JavascriptInterface
    fun onQualityChange(quality: String) {
        mainHandler.post { onQualityCb(quality) }
    }

    @JavascriptInterface
    fun onError(code: Int) {
        mainHandler.post { onErrorCb(code) }
    }
}

private fun buildYouTubeEmbedHtml(videoId: String, startSeconds: Int, origin: String): String {
    val safeOrigin = origin.trimEnd('/')
    return """
<!DOCTYPE html>
<html>
<head>
<meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no">
<style>
  html, body { margin: 0; padding: 0; width: 100%; height: 100%; background: #000000; overflow: hidden; }
  #player, iframe { position: fixed; top: 0; left: 0; width: 100%; height: 100%; border: 0; }
</style>
</head>
<body>
<div id="player"></div>
<script>
  var player = null;
  var pollId = null;
  var captionsEnabled = false;
  var tag = document.createElement('script');
  tag.src = 'https://www.youtube.com/iframe_api';
  var firstScriptTag = document.getElementsByTagName('script')[0];
  firstScriptTag.parentNode.insertBefore(tag, firstScriptTag);

  function applyCaptions(enabled) {
    if (!player) return;
    try {
      if (!enabled) {
        if (player.setOption) {
          player.setOption('captions', 'track', {});
          player.setOption('cc', 'track', {});
        }
        if (player.unloadModule) {
          player.unloadModule('captions');
          player.unloadModule('cc');
        }
      } else {
        if (player.loadModule) {
          player.loadModule('captions');
          player.loadModule('cc');
        }
        var pickTrack = function() {
          try {
            var list = player.getOption ? player.getOption('captions', 'tracklist') : null;
            if (list && list.length > 0 && player.setOption) {
              player.setOption('captions', 'track', list[0]);
            } else if (player.setOption) {
              player.setOption('captions', 'reload', true);
            }
          } catch (err) {}
        };
        pickTrack();
        setTimeout(pickTrack, 350);
      }
    } catch (err) {}
  }

  function emitQuality() {
    try {
      if (player && typeof player.getPlaybackQuality === 'function' && window.AndroidYT) {
        var q = player.getPlaybackQuality();
        if (q) AndroidYT.onQualityChange(String(q));
      }
    } catch (err) {}
  }

  function onYouTubeIframeAPIReady() {
    player = new YT.Player('player', {
      width: '100%',
      height: '100%',
      videoId: '$videoId',
      playerVars: {
        autoplay: 1,
        controls: 0,
        rel: 0,
        modestbranding: 1,
        playsinline: 1,
        fs: 0,
        iv_load_policy: 3,
        cc_load_policy: 0,
        disablekb: 1,
        start: $startSeconds,
        origin: '$safeOrigin'
      },
      events: {
        onReady: function(e) {
          if (window.AndroidYT) AndroidYT.onReady();
          applyCaptions(captionsEnabled);
          emitQuality();
          try { e.target.playVideo(); } catch (err) {}
          if (pollId) clearInterval(pollId);
          pollId = setInterval(function() {
            if (player && typeof player.getCurrentTime === 'function') {
              var cur = player.getCurrentTime() || 0;
              var dur = player.getDuration() || 0;
              if (window.AndroidYT) AndroidYT.onTimeUpdate(cur, dur);
            }
          }, 500);
        },
        onPlaybackQualityChange: function(e) {
          if (e && e.data && window.AndroidYT) AndroidYT.onQualityChange(String(e.data));
        },
        onStateChange: function(e) {
          if (window.AndroidYT) AndroidYT.onStateChange(e.data);
          if (e.data === 1) {
            emitQuality();
            applyCaptions(captionsEnabled);
            setTimeout(function() { applyCaptions(captionsEnabled); emitQuality(); }, 600);
          }
        },
        onError: function(e) {
          if (window.AndroidYT) AndroidYT.onError(e.data);
        }
      }
    });
  }

  window.ytPlay = function() { if (player && player.playVideo) player.playVideo(); };
  window.ytPause = function() { if (player && player.pauseVideo) player.pauseVideo(); };
  window.ytSeek = function(sec) { if (player && player.seekTo) player.seekTo(sec, true); };
  window.ytRate = function(rate) { if (player && player.setPlaybackRate) player.setPlaybackRate(rate); };
  window.ytSetCaptions = function(enabled) {
    captionsEnabled = !!enabled;
    applyCaptions(captionsEnabled);
  };
</script>
</body>
</html>
""".trimIndent()
}

private fun buildDirectIframeFallbackHtml(videoId: String, startSeconds: Int, origin: String): String {
    val safeOrigin = origin.trimEnd('/')
    return """
<!DOCTYPE html>
<html>
<head>
<meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no">
<style>
  html, body { margin: 0; padding: 0; width: 100%; height: 100%; background: #000000; overflow: hidden; }
  iframe { position: fixed; top: 0; left: 0; width: 100%; height: 100%; border: 0; }
</style>
</head>
<body>
<iframe
  id="yt-fallback-frame"
  src="https://www.youtube.com/embed/$videoId?autoplay=1&playsinline=1&rel=0&modestbranding=1&cc_load_policy=0&enablejsapi=1&origin=$safeOrigin&start=$startSeconds"
  allow="accelerometer; autoplay; clipboard-write; encrypted-media; gyroscope; picture-in-picture; web-share"
  referrerpolicy="strict-origin-when-cross-origin"
  allowfullscreen>
</iframe>
<script>
  (function() {
    var frame = document.getElementById('yt-fallback-frame');
    var lastDur = 0;
    var lastCur = $startSeconds;
    function sendListening() {
      try {
        if (frame && frame.contentWindow) {
          frame.contentWindow.postMessage(JSON.stringify({ event: 'listening', id: 'yt-fallback-frame' }), '*');
        }
      } catch (e) {}
    }
    frame.addEventListener('load', function() {
      sendListening();
      setTimeout(sendListening, 800);
      setTimeout(sendListening, 2000);
    });
    window.addEventListener('message', function(ev) {
      try {
        if (!ev || !ev.data) return;
        var msg = typeof ev.data === 'string' ? JSON.parse(ev.data) : ev.data;
        if (!msg) return;
        if (msg.event === 'onReady' && window.AndroidYT) {
          window.AndroidYT.onReady();
        }
        if (msg.event === 'infoDelivery' && msg.info) {
          if (typeof msg.info.duration === 'number' && msg.info.duration > 0) {
            lastDur = msg.info.duration;
          }
          if (typeof msg.info.currentTime === 'number') {
            lastCur = msg.info.currentTime;
            if (window.AndroidYT) window.AndroidYT.onTimeUpdate(lastCur, lastDur);
          }
          if (typeof msg.info.playerState === 'number' && window.AndroidYT) {
            window.AndroidYT.onStateChange(msg.info.playerState);
          }
        }
        if (msg.event === 'onStateChange' && typeof msg.info === 'number' && window.AndroidYT) {
          window.AndroidYT.onStateChange(msg.info);
        }
      } catch (e) {}
    });
  })();
</script>
</body>
</html>
""".trimIndent()
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun YouTubeWebViewGlassPlayer(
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
    isFullscreen: Boolean,
    onToggleFullscreen: (() -> Unit)?,
    onPositionChanged: (Int) -> Unit,
    onCompleted: () -> Unit,
    onPlayingStateChanged: ((Boolean) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val glass = LocalGlassColors.current
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    var retryCounter by remember(videoId) { mutableIntStateOf(0) }
    var useDirectFallback by remember(videoId) { mutableStateOf(false) }
    val webViewHolder = remember(videoId, retryCounter, useDirectFallback) { arrayOfNulls<WebView>(1) }

    var isReady by remember(videoId, retryCounter) { mutableStateOf(false) }
    var playerError by remember(videoId, retryCounter) { mutableStateOf<String?>(null) }
    var isPlaying by remember(videoId, retryCounter) { mutableStateOf(false) }
    var isBuffering by remember(videoId, retryCounter) { mutableStateOf(true) }
    var currentSec by remember(videoId) { mutableFloatStateOf(startPositionSeconds.toFloat()) }
    var scrubbingSec by remember(videoId) { mutableStateOf<Float?>(null) }
    var durationSec by remember(videoId) { mutableFloatStateOf(1f) }
    var showHud by remember(videoId) { mutableStateOf(true) }
    var internalFullscreen by remember { mutableStateOf(false) }
    val activeFullscreen = if (onToggleFullscreen != null) isFullscreen else internalFullscreen
    val toggleFullscreen: () -> Unit = {
        if (onToggleFullscreen != null) onToggleFullscreen() else internalFullscreen = !internalFullscreen
    }
    var lastReportedSec by remember(videoId) { mutableIntStateOf(startPositionSeconds) }
    var speedIndex by remember(videoId) { mutableIntStateOf(2) }
    var subtitlesEnabled by remember(videoId) { mutableStateOf(false) }
    var activeQuality by remember(videoId) { mutableStateOf("default") }

    val speeds = remember { listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f) }

    val lifecycleOwner = LocalLifecycleOwner.current
    val flushPosition: () -> Unit = {
        val secInt = currentSec.toInt()
        if (secInt > 0 && secInt != lastReportedSec) {
            lastReportedSec = secInt
            onPositionChanged(secInt)
        }
    }

    // If JS API doesn't connect within 6 seconds, automatically switch to direct web-style iframe embed!
    // Do NOT blindly emit playing=true here; wait for real playerState=1 from the iframe bridge.
    LaunchedEffect(videoId, retryCounter, useDirectFallback) {
        if (!useDirectFallback) {
            delay(6500)
            if (!isReady && playerError == null) {
                isBuffering = false
                useDirectFallback = true
            }
        }
    }

    DisposableEffect(lifecycleOwner, videoId) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                flushPosition()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(showHud, isPlaying) {
        if (showHud && isPlaying && !useDirectFallback) {
            delay(3500)
            showHud = false
        }
    }

    DisposableEffect(activeFullscreen) {
        val activity = context.findActivity()
        if (activity != null) {
            runCatching {
                val window = activity.window
                val controller = WindowCompat.getInsetsController(window, window.decorView)
                if (activeFullscreen) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        val lp = window.attributes
                        lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                        window.attributes = lp
                    }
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
            if (act != null && activeFullscreen) {
                runCatching {
                    act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                    WindowCompat.getInsetsController(act.window, act.window.decorView)
                        .show(WindowInsetsCompat.Type.systemBars())
                }
            }
        }
    }

    DisposableEffect(videoId, retryCounter, useDirectFallback) {
        onDispose {
            flushPosition()
            runCatching {
                webViewHolder[0]?.apply {
                    stopLoading()
                    loadUrl("about:blank")
                    removeAllViews()
                    destroy()
                }
            }
            webViewHolder[0] = null
        }
    }

    val safeMax = durationSec.coerceAtLeast(1f)
    val displaySec = (scrubbingSec ?: currentSec).coerceIn(0f, safeMax)
    val baseOrigin = AppConfig.apiBaseUrl.ifBlank { "https://course-hub-one-opal.vercel.app/" }

    val containerShape = if (activeFullscreen) RectangleShape else RoundedCornerShape(22.dp)
    Box(
        modifier = modifier
            .then(
                if (activeFullscreen) Modifier.fillMaxSize()
                else Modifier.fillMaxWidth().aspectRatio(16f / 9f)
            )
            .clip(containerShape)
            .background(Color.Black)
            .then(
                if (activeFullscreen) Modifier
                else Modifier.border(1.dp, Color.White.copy(alpha = 0.22f), containerShape)
            )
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
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassBadge(
                        text = "Retry",
                        color = CourseHubPalette.AuroraAqua,
                        modifier = Modifier.clickable {
                            playerError = null
                            isBuffering = true
                            useDirectFallback = false
                            retryCounter++
                        }
                    )
                    GlassBadge(
                        text = "Web Embed Mode",
                        color = CourseHubPalette.AuroraLime,
                        modifier = Modifier.clickable {
                            playerError = null
                            isBuffering = false
                            useDirectFallback = true
                            retryCounter++
                        }
                    )
                }
            }
        } else {
            key(videoId, retryCounter, useDirectFallback) {
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            setBackgroundColor(AndroidColor.BLACK)
                            webViewHolder[0] = this

                            settings.apply {
                                javaScriptEnabled = true
                                domStorageEnabled = true
                                databaseEnabled = true
                                mediaPlaybackRequiresUserGesture = false
                                loadWithOverviewMode = true
                                useWideViewPort = true
                                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                cacheMode = WebSettings.LOAD_DEFAULT
                                userAgentString = userAgentString.replace("; wv", "")
                            }

                            webChromeClient = WebChromeClient()
                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    request: WebResourceRequest?
                                ): Boolean {
                                    val url = request?.url?.toString().orEmpty()
                                    val allow = url.contains("youtube.com/embed") ||
                                        url.contains("youtube-nocookie.com/embed") ||
                                        url.startsWith(baseOrigin)
                                    return !allow
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    super.onPageFinished(view, url)
                                    if (useDirectFallback) {
                                        isBuffering = false
                                    }
                                }
                            }

                            val bridge = YouTubeBridge(
                                mainHandler = mainHandler,
                                onReadyCb = {
                                    isReady = true
                                    isBuffering = false
                                },
                                onStateCb = { state ->
                                    // YT states: -1 unstarted, 0 ended, 1 playing, 2 paused, 3 buffering, 5 cued
                                    val nowPlaying = state == 1
                                    isPlaying = nowPlaying
                                    isBuffering = state == 3
                                    if (state == 1 || state == 2 || state == 0) {
                                        onPlayingStateChanged?.invoke(nowPlaying)
                                    }
                                    if (state == 2) {
                                        flushPosition()
                                    }
                                    if (state == 0) {
                                        isBuffering = false
                                        val endSec = durationSec.toInt().coerceAtLeast(currentSec.toInt())
                                        lastReportedSec = endSec
                                        onPositionChanged(endSec)
                                        onCompleted()
                                    }
                                },
                                onTimeCb = { cur, dur ->
                                    if (dur > 0f) durationSec = dur
                                    currentSec = cur
                                    if (isBuffering && cur > 0f) isBuffering = false
                                    val secInt = cur.toInt()
                                    val interval = if (lastReportedSec <= startPositionSeconds) 10 else 30
                                    if (secInt - lastReportedSec >= interval || (secInt > 0 && secInt < lastReportedSec)) {
                                        lastReportedSec = secInt
                                        onPositionChanged(secInt)
                                    }
                                },
                                onQualityCb = { q ->
                                    if (q.isNotBlank()) activeQuality = q
                                },
                                onErrorCb = { code ->
                                    isBuffering = false
                                    if (code == 101 || code == 150) {
                                        playerError = "Embedding is disabled on this video in YouTube Studio."
                                    } else {
                                        // Switch seamlessly to direct iframe embed on JS API error
                                        useDirectFallback = true
                                    }
                                }
                            )
                            addJavascriptInterface(bridge, "AndroidYT")
                            if (!useDirectFallback) {
                                val html = buildYouTubeEmbedHtml(videoId, startPositionSeconds, baseOrigin)
                                loadDataWithBaseURL(baseOrigin, html, "text/html", "UTF-8", null)
                            } else {
                                val html = buildDirectIframeFallbackHtml(videoId, startPositionSeconds, baseOrigin)
                                loadDataWithBaseURL(baseOrigin, html, "text/html", "UTF-8", null)
                            }
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        // Gesture Shield & Custom Liquid Glass HUD (active in JS API mode; direct fallback uses native YouTube controls)
        if (playerError == null && !useDirectFallback) {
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
                                webViewHolder[0]?.evaluateJavascript("window.ytSeek($target);", null)
                                showHud = true
                            }
                        )
                    }
            )
        }

        // Dynamic Moving Anti-Piracy Watermark over Video
        if (showWatermark && (watermarkUserId.isNotBlank() || watermarkName.isNotBlank())) {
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

        // Fullscreen / Focus mini bar when in Direct Fallback Mode
        if (useDirectFallback && playerError == null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)
            ) {
                if (onToggleFocusMode != null) {
                    IconButton(onClick = onToggleFocusMode, modifier = Modifier.size(32.dp)) {
                        Icon(
                            if (focusMode) Icons.Rounded.CenterFocusStrong else Icons.Rounded.CenterFocusWeak,
                            contentDescription = "Focus Mode",
                            tint = if (focusMode) CourseHubPalette.AuroraAqua else Color.White
                        )
                    }
                }
                IconButton(onClick = toggleFullscreen, modifier = Modifier.size(32.dp)) {
                    Icon(
                        if (activeFullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                        contentDescription = "Fullscreen",
                        tint = Color.White
                    )
                }
            }
        }

        // Floating Liquid Glass HUD Overlay
        AnimatedVisibility(
            visible = showHud && playerError == null && !useDirectFallback,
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
                        text = if (subtitlesEnabled) "CC ON" else "CC OFF",
                        color = if (subtitlesEnabled) glass.accentPrimary else Color.White.copy(alpha = 0.72f),
                        modifier = Modifier.clickable {
                            val next = !subtitlesEnabled
                            subtitlesEnabled = next
                            webViewHolder[0]?.evaluateJavascript("window.ytSetCaptions($next);", null)
                        }
                    )
                    Spacer(Modifier.width(6.dp))
                    GlassBadge(
                        text = "${speeds[speedIndex]}x",
                        color = glass.accentSecondary,
                        modifier = Modifier.clickable {
                            speedIndex = (speedIndex + 1) % speeds.size
                            webViewHolder[0]?.evaluateJavascript("window.ytRate(${speeds[speedIndex]});", null)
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
                    IconButton(onClick = toggleFullscreen, modifier = Modifier.size(34.dp)) {
                        Icon(
                            if (activeFullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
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
                        webViewHolder[0]?.evaluateJavascript("window.ytSeek($t);", null)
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
                                val cmd = if (isPlaying) "window.ytPause();" else "window.ytPlay();"
                                webViewHolder[0]?.evaluateJavascript(cmd, null)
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
                        webViewHolder[0]?.evaluateJavascript("window.ytSeek($t);", null)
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
                            webViewHolder[0]?.evaluateJavascript("window.ytSeek($finalSec);", null)
                            onPositionChanged(finalSec.toInt())
                        },
                        valueRange = 0f..safeMax,
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = glass.accentPrimary,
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
                        val qualityLabel = formatYouTubeQualityLabel(activeQuality)
                        Text(
                            text = if (qualityLabel.isNotBlank()) "Auto • $qualityLabel" else "Auto",
                            color = glass.accentPrimary,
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
    isFullscreen: Boolean = false,
    onToggleFullscreen: (() -> Unit)? = null,
    onPositionChanged: (Int) -> Unit,
    onCompleted: () -> Unit,
    onPlayingStateChanged: ((Boolean) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val glass = LocalGlassColors.current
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
                    onPlayingStateChanged?.invoke(false)
                    onCompleted()
                }
            }

            override fun onIsPlayingChanged(isPlayingNow: Boolean) {
                onPlayingStateChanged?.invoke(isPlayingNow)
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

    Column(modifier = if (isFullscreen) modifier.fillMaxSize().background(Color.Black) else modifier.fillMaxWidth()) {
        Box(
            modifier = if (isFullscreen) {
                Modifier.fillMaxSize().background(Color.Black)
            } else {
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color.Black)
            }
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
            if (showWatermark && (watermarkUserId.isNotBlank() || watermarkName.isNotBlank())) {
                DynamicWatermarkOverlay(
                    email = watermarkEmail,
                    userId = watermarkUserId,
                    fullName = watermarkName
                )
            }
        }
        if (!isFullscreen) {
            Spacer(Modifier.height(6.dp))
            Row(
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (onToggleFullscreen != null) {
                    IconButton(onClick = onToggleFullscreen, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Rounded.Fullscreen, contentDescription = "Fullscreen", tint = Color.White)
                    }
                    Spacer(Modifier.width(6.dp))
                }
                GlassBadge(
                    text = "Media3 • ${playbackSpeed}x",
                color = glass.accentPrimary,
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
}
