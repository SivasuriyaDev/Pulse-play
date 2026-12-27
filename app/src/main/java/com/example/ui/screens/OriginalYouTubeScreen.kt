package com.example.ui.screens

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.graphics.Color as AndroidColor
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.FormatUtils
import com.example.ui.components.YouTubeWebSupport

private tailrec fun Context.findActivityForYt(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivityForYt()
    else -> null
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun OriginalYouTubeScreen(
    requestedUrl: String?,
    onConsumeRequestedUrl: () -> Unit,
    onImportToCleanPlayer: (String) -> Unit,
    modifier: Modifier = Modifier,
    initialUrl: String = YouTubeWebSupport.YOUTUBE_DEFAULT_FEED,
    hidePivotBar: Boolean = true,
    hideTopBar: Boolean = true,
    autoplayAllowed: Boolean = true,
    allowBackgroundPlay: Boolean = false,
    allowAutoPip: Boolean = true,
    autoUnmute: Boolean = true,
    compactPipMode: Boolean = false,
    isOccluded: Boolean = false,
    interceptWatchNavigation: Boolean = false,
    interceptShortsNavigation: Boolean = false,
    redirectSignedOutEmptyHome: Boolean = false,
    backEnabled: Boolean = true,
    onWatchVideoDetected: ((videoId: String, watchUrl: String) -> Unit)? = null,
    onShortsDetected: ((videoId: String?, shortsUrl: String) -> Unit)? = null,
    onCurrentUrlChanged: ((String) -> Unit)? = null,
    pauseTrigger: Int = 0,
    playPauseTrigger: Int = 0,
    desiredPaused: Boolean? = null,
    scrollCommentsTrigger: Int = 0,
    playbackSpeed: Float = 1.0f,
    loopEnabled: Boolean = false,
    seekTrigger: Int = 0,
    seekDeltaSeconds: Int = 0,
    resumeAtSeconds: Long = 0L,
    isAudioMuted: Boolean = false,
    zoomToFit: Boolean = false,
    onToggleZoomToFit: (() -> Unit)? = null,
    adBlockerEnabled: Boolean = YouTubeWebSupport.adBlockerEnabled,
    onVideoEnded: (() -> Unit)? = null,
    onPlaybackStateChanged: ((Boolean) -> Unit)? = null,
    onPlaybackProgress: ((positionSeconds: Long, durationSeconds: Long) -> Unit)? = null,
    onWebAudioMuteChanged: ((Boolean) -> Unit)? = null,
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivityForYt() }
    val lifecycleOwner = LocalLifecycleOwner.current
    val mainHandler = remember { Handler(Looper.getMainLooper()) }

    val latestBackgroundPlay by rememberUpdatedState(allowBackgroundPlay)
    val latestAutoPip by rememberUpdatedState(allowAutoPip)
    val latestCompactPip by rememberUpdatedState(compactPipMode)
    val latestOccluded by rememberUpdatedState(isOccluded)
    val latestSpeed by rememberUpdatedState(playbackSpeed)
    val latestLoop by rememberUpdatedState(loopEnabled)
    val latestResumeAtSeconds by rememberUpdatedState(resumeAtSeconds)
    val latestAudioMuted by rememberUpdatedState(isAudioMuted)
    val latestZoomToFit by rememberUpdatedState(zoomToFit)
    val latestOnToggleZoomToFit by rememberUpdatedState(onToggleZoomToFit)
    val latestAdBlockerEnabled by rememberUpdatedState(adBlockerEnabled)
    val latestOnVideoEnded by rememberUpdatedState(onVideoEnded)
    val latestOnPlaybackStateChanged by rememberUpdatedState(onPlaybackStateChanged)
    val latestOnPlaybackProgress by rememberUpdatedState(onPlaybackProgress)
    val latestOnWebAudioMuteChanged by rememberUpdatedState(onWebAudioMuteChanged)
    val latestRedirectEmptyHome by rememberUpdatedState(redirectSignedOutEmptyHome)

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var currentUrl by remember {
        mutableStateOf(
            requestedUrl?.takeIf { it.isNotBlank() }
                ?: initialUrl.takeIf { it.isNotBlank() }
                ?: YouTubeWebSupport.YOUTUBE_DEFAULT_FEED,
        )
    }
    var lastDispatchedUrl by remember { mutableStateOf<String?>(null) }
    var canGoBack by remember { mutableStateOf(false) }
    var progress by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(true) }
    var hasLoadError by remember { mutableStateOf(false) }
    var webViewInstanceKey by remember { mutableIntStateOf(0) }
    var rendererCrashCount by remember { mutableIntStateOf(0) }

    var customView by remember { mutableStateOf<View?>(null) }
    var customVideoChild by remember { mutableStateOf<View?>(null) }
    var customZoomButton by remember { mutableStateOf<ImageButton?>(null) }
    var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }

    fun createZoomIconDrawable(filled: Boolean, density: Float): Drawable = object : Drawable() {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 2.0f * density
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        override fun draw(canvas: Canvas) {
            val b = bounds
            val cx = b.exactCenterX()
            val cy = b.exactCenterY()
            val half = minOf(b.width(), b.height()) * 0.34f
            val arm = half * 0.56f
            if (!filled) {
                // Outward expand brackets (tap to zoom to fill)
                // Top-left
                canvas.drawLine(cx - half, cy - half + arm, cx - half, cy - half, paint)
                canvas.drawLine(cx - half, cy - half, cx - half + arm, cy - half, paint)
                // Top-right
                canvas.drawLine(cx + half - arm, cy - half, cx + half, cy - half, paint)
                canvas.drawLine(cx + half, cy - half, cx + half, cy - half + arm, paint)
                // Bottom-left
                canvas.drawLine(cx - half, cy + half - arm, cx - half, cy + half, paint)
                canvas.drawLine(cx - half, cy + half, cx - half + arm, cy + half, paint)
                // Bottom-right
                canvas.drawLine(cx + half - arm, cy + half, cx + half, cy + half, paint)
                canvas.drawLine(cx + half, cy + half, cx + half, cy + half - arm, paint)
            } else {
                // Inward fit brackets (tap to switch back to fit)
                val inner = half * 0.28f
                // Top-left
                canvas.drawLine(cx - half, cy - inner, cx - inner, cy - inner, paint)
                canvas.drawLine(cx - inner, cy - inner, cx - inner, cy - half, paint)
                // Top-right
                canvas.drawLine(cx + half, cy - inner, cx + inner, cy - inner, paint)
                canvas.drawLine(cx + inner, cy - inner, cx + inner, cy - half, paint)
                // Bottom-left
                canvas.drawLine(cx - half, cy + inner, cx - inner, cy + inner, paint)
                canvas.drawLine(cx - inner, cy + inner, cx - inner, cy + half, paint)
                // Bottom-right
                canvas.drawLine(cx + half, cy + inner, cx + inner, cy + inner, paint)
                canvas.drawLine(cx + inner, cy + inner, cx + inner, cy + half, paint)
            }
        }

        override fun setAlpha(alpha: Int) { paint.alpha = alpha }
        override fun setColorFilter(colorFilter: ColorFilter?) { paint.colorFilter = colorFilter }
        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }

    fun applyZoomToFullscreenViews(enabled: Boolean) {
        val videoChild = customVideoChild
        val btn = customZoomButton
        val wrapper = customView
        if (videoChild != null && wrapper != null) {
            val w = wrapper.width.toFloat()
            val h = wrapper.height.toFloat()
            val targetScale = if (enabled && w > 0f && h > 0f) {
                val screenAspect = maxOf(w, h) / minOf(w, h).coerceAtLeast(1f)
                val videoAspect = 16f / 9f
                (screenAspect / videoAspect).coerceIn(1.0f, 1.45f)
            } else {
                1.0f
            }
            videoChild.animate()
                .scaleX(targetScale)
                .scaleY(targetScale)
                .setDuration(180L)
                .start()
        }
        if (btn != null) {
            val density = btn.resources.displayMetrics.density
            btn.setImageDrawable(createZoomIconDrawable(enabled, density))
            btn.contentDescription = if (enabled) "Switch video to fit" else "Zoom video to fill screen"
        }
    }

    val cleanupJs = remember(hidePivotBar, hideTopBar, autoplayAllowed, autoUnmute, compactPipMode, allowBackgroundPlay, adBlockerEnabled) {
        YouTubeWebSupport.buildCleanupJs(
            hidePivotBar = hidePivotBar,
            hideTopBar = hideTopBar,
            disableInlinePreviews = !autoplayAllowed,
            autoUnmute = autoUnmute,
            compactPipMode = compactPipMode,
            allowBackgroundPlay = allowBackgroundPlay || compactPipMode,
            enableAdBlock = adBlockerEnabled,
        )
    }

    LaunchedEffect(allowBackgroundPlay, allowAutoPip, compactPipMode, webViewRef) {
        (webViewRef as? com.example.ui.components.BackgroundPlayWebView)?.allowBackgroundPlayback =
            allowBackgroundPlay || allowAutoPip || compactPipMode
    }

    fun applyPlaybackStateJs(
        view: WebView?,
        speed: Float,
        loop: Boolean,
        resumeSeconds: Long = latestResumeAtSeconds,
        deviceMuted: Boolean = latestAudioMuted,
    ) {
        view ?: return
        view.evaluateJavascript(
            """
            (function(){
              window.__pulseResumeTarget = $resumeSeconds;
              window.__pulseDeviceMuted = $deviceMuted;
              window.__pulseDesiredSpeed = $speed;
              if (!window.__pulseResumeAppliedMap) window.__pulseResumeAppliedMap = {};
              function tryApplyResume(v) {
                try {
                  var target = window.__pulseResumeTarget || 0;
                  if (target < 5) return;
                  var isAd = !!document.querySelector('.html5-video-player.ad-showing');
                  if (isAd) return;
                  var qs = new URLSearchParams(location.search || '');
                  var vid = qs.get('v') || location.pathname;
                  var key = vid + '@' + target;
                  if (window.__pulseResumeAppliedMap[key]) return;
                  if (isFinite(v.duration) && v.duration > 10 && target < (v.duration - 6)) {
                    if ((v.currentTime || 0) < 12 && Math.abs((v.currentTime || 0) - target) > 4) {
                      v.currentTime = target;
                    }
                    window.__pulseResumeAppliedMap[key] = true;
                  }
                } catch(e){}
              }
              function reportProgress(v) {
                try {
                  var isAd = !!document.querySelector('.html5-video-player.ad-showing');
                  if (isAd) return;
                  if (window.PulseWatchEvents && window.PulseWatchEvents.onProgress && isFinite(v.duration) && v.duration > 10) {
                    window.PulseWatchEvents.onProgress(Math.floor(v.currentTime || 0), Math.floor(v.duration || 0));
                  }
                } catch(e){}
              }
              window.__pulseSyncingMute = true;
              document.querySelectorAll('video').forEach(function(v){
                try {
                  v.playbackRate = $speed;
                  v.loop = $loop;
                  v.muted = $deviceMuted;
                  if (!$deviceMuted && v.volume < 0.1) v.volume = 1.0;
                  tryApplyResume(v);
                  if (!v.__pulseEndHook) {
                    v.__pulseEndHook = true;
                    v.__pulseLastReportMs = 0;
                    v.__pulseAudioReadyAt = Date.now() + 1400;
                    v.addEventListener('loadedmetadata', function() { tryApplyResume(v); });
                    v.addEventListener('canplay', function() { tryApplyResume(v); });
                    v.addEventListener('playing', function() {
                      v.__pulseAudioReadyAt = Math.min(v.__pulseAudioReadyAt || (Date.now() + 400), Date.now() + 400);
                      tryApplyResume(v);
                    });
                    v.addEventListener('volumechange', function() {
                      if (window.__pulseSyncingMute) return;
                      if (Date.now() < (v.__pulseAudioReadyAt || 0)) return;
                      var isAd = !!document.querySelector('.html5-video-player.ad-showing');
                      if (isAd) return;
                      if (window.PulseWatchEvents && window.PulseWatchEvents.onWebMuteChanged) {
                        window.PulseWatchEvents.onWebMuteChanged(!!v.muted || v.volume < 0.02);
                      }
                    });
                    v.addEventListener('timeupdate', function() {
                      var now = Date.now();
                      if (now - (v.__pulseLastReportMs || 0) >= 6000) {
                        v.__pulseLastReportMs = now;
                        reportProgress(v);
                      }
                    });
                    v.addEventListener('ended', function() {
                      if (window.PulseWatchEvents && window.PulseWatchEvents.onProgress && isFinite(v.duration) && v.duration > 10) {
                        window.PulseWatchEvents.onProgress(Math.floor(v.duration), Math.floor(v.duration));
                      }
                      if (window.PulseWatchEvents && window.PulseWatchEvents.onEnded && !v.loop) {
                        window.PulseWatchEvents.onEnded();
                      }
                    });
                    v.addEventListener('play', function() {
                      v.__pulsePipResumeCount = 0;
                      tryApplyResume(v);
                      if (window.PulseWatchEvents && window.PulseWatchEvents.onPlayState) {
                        window.PulseWatchEvents.onPlayState(false);
                      }
                    });
                    v.addEventListener('pause', function() {
                      reportProgress(v);
                      var autoGuard = (window.__pulsePipMode || window.__pulseBackgroundPlay) &&
                        !window.__pulseUserPaused &&
                        !v.ended &&
                        v.readyState >= 2;
                      if (autoGuard) {
                        var now = Date.now();
                        if (!v.__pulsePipWindowStart || now - v.__pulsePipWindowStart > 3500) {
                          v.__pulsePipWindowStart = now;
                          v.__pulsePipResumeCount = 0;
                        }
                        if ((v.__pulsePipResumeCount || 0) < 4) {
                          v.__pulsePipResumeCount = (v.__pulsePipResumeCount || 0) + 1;
                          setTimeout(function() {
                            try {
                              if ((window.__pulsePipMode || window.__pulseBackgroundPlay) && !window.__pulseUserPaused && v.paused && !v.ended) {
                                if (!window.__pulseDeviceMuted) v.muted = false;
                                var p = v.play();
                                if (p && p.catch) {
                                  p.catch(function() {
                                    if (window.PulseWatchEvents && window.PulseWatchEvents.onPlayState) {
                                      window.PulseWatchEvents.onPlayState(true);
                                    }
                                  });
                                }
                              }
                            } catch(e){}
                          }, 120);
                          return;
                        }
                      }
                      if (window.PulseWatchEvents && window.PulseWatchEvents.onPlayState) {
                        window.PulseWatchEvents.onPlayState(true);
                      }
                    });
                  }
                } catch(e){}
              });
              setTimeout(function(){ window.__pulseSyncingMute = false; }, 140);
            })();
            """.trimIndent(),
            null,
        )
    }

    fun exitFullscreen() {
        customView?.let { view ->
            val decor = activity?.window?.decorView as? FrameLayout
            decor?.removeView(view)
        }
        customViewCallback?.onCustomViewHidden()
        customView = null
        customVideoChild = null
        customZoomButton = null
        customViewCallback = null
        activity?.let { act ->
            act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            WindowCompat.getInsetsController(act.window, act.window.decorView)
                .show(WindowInsetsCompat.Type.systemBars())
        }
    }

    LaunchedEffect(requestedUrl) {
        val url = requestedUrl?.takeIf { it.isNotBlank() } ?: return@LaunchedEffect
        hasLoadError = false
        val wv = webViewRef
        if (wv != null && wv.url != url) {
            lastDispatchedUrl = url
            wv.evaluateJavascript("window.__pulseUserPaused = false;", null)
            wv.loadUrl(url)
        }
        currentUrl = url
        onConsumeRequestedUrl()
    }

    LaunchedEffect(pauseTrigger) {
        if (pauseTrigger > 0) {
            webViewRef?.evaluateJavascript(
                "window.__pulseUserPaused = true; document.querySelectorAll('video').forEach(function(v){try{v.pause();}catch(e){}});",
                null,
            )
        }
    }

    LaunchedEffect(playPauseTrigger) {
        if (playPauseTrigger > 0) {
            val js = when (desiredPaused) {
                true -> "window.__pulseUserPaused = true; document.querySelectorAll('video').forEach(function(v){try{v.pause();}catch(e){}});"
                false -> "window.__pulseUserPaused = false; document.querySelectorAll('video').forEach(function(v){try{v.__pulsePipResumeCount=0;if(!window.__pulseDeviceMuted)v.muted=false;var p=v.play();if(p&&p.catch)p.catch(function(){});}catch(e){}});"
                null -> "document.querySelectorAll('video').forEach(function(v){try{if(v.paused){window.__pulseUserPaused=false;v.__pulsePipResumeCount=0;if(!window.__pulseDeviceMuted)v.muted=false;var p=v.play();if(p&&p.catch)p.catch(function(){});}else{window.__pulseUserPaused=true;v.pause();}}catch(e){}});"
            }
            webViewRef?.evaluateJavascript(js, null)
        }
    }

    LaunchedEffect(playbackSpeed, loopEnabled, resumeAtSeconds, isAudioMuted) {
        applyPlaybackStateJs(webViewRef, playbackSpeed, loopEnabled, resumeAtSeconds, isAudioMuted)
    }

    LaunchedEffect(zoomToFit) {
        webViewRef?.evaluateJavascript(YouTubeWebSupport.buildZoomToFitJs(zoomToFit), null)
        applyZoomToFullscreenViews(zoomToFit)
    }

    LaunchedEffect(seekTrigger) {
        if (seekTrigger > 0 && seekDeltaSeconds != 0) {
            webViewRef?.evaluateJavascript(
                "document.querySelectorAll('video').forEach(function(v){try{if(isFinite(v.duration)){v.currentTime=Math.max(0,Math.min(v.duration,(v.currentTime||0)+($seekDeltaSeconds)));}}catch(e){}});",
                null,
            )
        }
    }

    LaunchedEffect(scrollCommentsTrigger) {
        if (scrollCommentsTrigger > 0) {
            webViewRef?.evaluateJavascript(
                """
                (function(){
                  const el = document.querySelector('ytm-item-section-renderer[section-identifier="comment-item-section"], ytm-comments-entry-point-header-renderer, ytm-engagement-panel-section-list-renderer');
                  if (el) { el.scrollIntoView({behavior:'smooth', block:'start'}); el.click && el.click(); }
                })();
                """.trimIndent(),
                null,
            )
        }
    }

    BackHandler(enabled = backEnabled && (customView != null || canGoBack)) {
        if (customView != null) {
            exitFullscreen()
        } else {
            webViewRef?.goBack()
        }
    }

    var lastCleanedUrl by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(cleanupJs, compactPipMode) {
        val wv = webViewRef ?: return@LaunchedEffect
        if (!isSignInUrl(wv.url ?: currentUrl)) {
            runCatching {
                if (compactPipMode) {
                    wv.setBackgroundColor(AndroidColor.BLACK)
                    wv.scrollTo(0, 0)
                    wv.requestLayout()
                    wv.invalidate()
                } else {
                    wv.setBackgroundColor(AndroidColor.parseColor("#0F0F0F"))
                    wv.requestLayout()
                    wv.invalidate()
                }
                wv.evaluateJavascript(cleanupJs, null)
                if (!isOccluded) {
                    wv.onResume()
                    val shouldResumeInPip = compactPipMode && desiredPaused != true
                    val pipSyncJs = """
                        (function(){
                          try {
                            window.__pulsePipMode = $compactPipMode;
                            if ($compactPipMode) {
                              window.__pulseUserPaused = ${desiredPaused == true};
                              try { window.scrollTo(0, 0); } catch(e){}
                            }
                            if ($shouldResumeInPip) {
                              document.querySelectorAll('video').forEach(function(v){
                                try {
                                  v.style.opacity = '1';
                                  v.style.visibility = 'visible';
                                  v.style.transform = 'none';
                                  v.__pulsePipResumeCount = 0;
                                  if (v.paused && v.readyState >= 1 && !v.ended) {
                                    if (!window.__pulseDeviceMuted) v.muted = false;
                                    var p = v.play();
                                    if (p && p.catch) p.catch(function(){});
                                  }
                                } catch(e){}
                              });
                            }
                          } catch(e){}
                        })();
                    """.trimIndent()
                    wv.evaluateJavascript(pipSyncJs, null)
                    if (compactPipMode && shouldResumeInPip) {
                        var keepAliveTicks = 0
                        while (keepAliveTicks < 10) {
                            kotlinx.coroutines.delay(if (keepAliveTicks == 0) 280L else 1200L)
                            val activeWv = webViewRef ?: break
                            if (activeWv !== wv || !activeWv.isAttachedToWindow || latestOccluded || !latestCompactPip) break
                            if (keepAliveTicks == 0) {
                                activeWv.scrollTo(0, 0)
                                activeWv.requestLayout()
                                activeWv.invalidate()
                            }
                            activeWv.onResume()
                            activeWv.evaluateJavascript(
                                """
                                (function(){
                                  try {
                                    window.__pulsePipMode = true;
                                    if ((window.scrollY || 0) !== 0) window.scrollTo(0, 0);
                                    var oldW = document.getElementById('__pulsePlayWatchCss');
                                    if (oldW && oldW.textContent !== '') { oldW.dataset.pulseKey = ''; oldW.textContent = ''; }
                                    document.querySelectorAll('video').forEach(function(v){
                                      try {
                                        v.style.opacity = '1';
                                        v.style.visibility = 'visible';
                                        v.style.transform = 'none';
                                        if (!window.__pulseUserPaused && v.paused && v.readyState >= 1 && !v.ended) {
                                          if (!window.__pulseDeviceMuted) v.muted = false;
                                          var p = v.play();
                                          if (p && p.catch) p.catch(function(){});
                                        }
                                      } catch(e){}
                                    });
                                  } catch(e){}
                                })();
                                """.trimIndent(),
                                null,
                            )
                            keepAliveTicks++
                        }
                    }
                }
            }
        }
    }

    LaunchedEffect(isOccluded) {
        val wv = webViewRef ?: return@LaunchedEffect
        if (isOccluded) {
            runCatching {
                if (wv.isAttachedToWindow) {
                    wv.evaluateJavascript("window.__pulseUserPaused = true; document.querySelectorAll('video').forEach(function(v){try{v.pause();}catch(e){}});", null)
                }
                wv.onPause()
            }
        } else {
            runCatching { wv.onResume() }
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            val wv = webViewRef ?: return@LifecycleEventObserver
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    if (latestOnPlaybackProgress != null && wv.isAttachedToWindow) {
                        runCatching {
                            wv.evaluateJavascript(
                                "(function(){var v=document.querySelector('video');if(v&&window.PulseWatchEvents&&window.PulseWatchEvents.onProgress&&isFinite(v.duration)&&v.duration>10){window.PulseWatchEvents.onProgress(Math.floor(v.currentTime||0),Math.floor(v.duration||0));}})();",
                                null,
                            )
                        }
                    }
                }
                Lifecycle.Event.ON_STOP -> {
                    val inPip = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
                        activity?.isInPictureInPictureMode == true
                    if (!inPip && !latestCompactPip && !latestBackgroundPlay && !latestAutoPip) {
                        runCatching { wv.onPause() }
                    }
                }
                Lifecycle.Event.ON_START,
                Lifecycle.Event.ON_RESUME -> {
                    if (!latestOccluded) {
                        runCatching { wv.onResume() }
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mainHandler.removeCallbacksAndMessages(null)
            exitFullscreen()
            webViewRef = null
        }
    }

    fun tryInterceptNavigation(url: String?, view: WebView?): Boolean {
        if (url.isNullOrBlank()) return false
        if (interceptWatchNavigation && YouTubeWebSupport.isWatchPageUrl(url)) {
            val videoId = FormatUtils.extractYouTubeVideoId(url)
            if (videoId != null && onWatchVideoDetected != null) {
                view?.stopLoading()
                onWatchVideoDetected.invoke(videoId, url)
                return true
            }
        }
        if (interceptShortsNavigation && YouTubeWebSupport.isShortsPageUrl(url)) {
            val shortId = FormatUtils.extractYouTubeVideoId(url)
            if (onShortsDetected != null) {
                view?.stopLoading()
                onShortsDetected.invoke(shortId, url)
                return true
            }
        }
        return false
    }

    var registeredJsInterface by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("original_youtube_screen"),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            key(webViewInstanceKey) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        com.example.ui.components.BackgroundPlayWebView(ctx).apply {
                            allowBackgroundPlayback = latestBackgroundPlay || latestAutoPip || latestCompactPip
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT,
                            )
                            setBackgroundColor(android.graphics.Color.parseColor("#0F0F0F"))

                            YouTubeWebSupport.configurePrivacyCookies(this)
                            YouTubeWebSupport.applyStandardWebSettings(
                                this,
                                autoplayAllowed = autoplayAllowed,
                                useSoftwareLayer = false,
                            )
                            registeredJsInterface = true
                            addJavascriptInterface(
                                object {
                                    @JavascriptInterface
                                    fun onEnded() {
                                        mainHandler.post {
                                            latestOnVideoEnded?.invoke()
                                        }
                                    }

                                    @JavascriptInterface
                                    fun onPlayState(paused: Boolean) {
                                        mainHandler.post {
                                            latestOnPlaybackStateChanged?.invoke(paused)
                                        }
                                    }

                                    @JavascriptInterface
                                    fun onProgress(positionSeconds: Long, durationSeconds: Long) {
                                        mainHandler.post {
                                            latestOnPlaybackProgress?.invoke(positionSeconds, durationSeconds)
                                        }
                                    }

                                    @JavascriptInterface
                                    fun onWebMuteChanged(muted: Boolean) {
                                        mainHandler.post {
                                            latestOnWebAudioMuteChanged?.invoke(muted)
                                        }
                                    }

                                    @JavascriptInterface
                                    fun onAdBlocked() {
                                        mainHandler.post {
                                            YouTubeWebSupport.recordBlockedAd()
                                        }
                                    }
                                },
                                "PulseWatchEvents",
                            )

                            webViewClient = object : WebViewClient() {
                                override fun shouldInterceptRequest(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                ): WebResourceResponse? {
                                    if (YouTubeWebSupport.shouldBlockRequest(request?.url)) {
                                        return YouTubeWebSupport.emptyAdResponse()
                                    }
                                    return super.shouldInterceptRequest(view, request)
                                }

                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                ): Boolean {
                                    val uri = request?.url ?: return true
                                    val scheme = uri.scheme?.lowercase() ?: return true
                                    if (scheme != "https" && scheme != "http") return true
                                    if (!YouTubeWebSupport.isAllowedYouTubeHost(uri.host)) return true
                                    return tryInterceptNavigation(uri.toString(), view)
                                }

                                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                    isLoading = true
                                    hasLoadError = false
                                    if (url != null) {
                                        currentUrl = url
                                        onCurrentUrlChanged?.invoke(url)
                                    }
                                    canGoBack = view?.canGoBack() == true
                                    lastCleanedUrl = null
                                    if (!isSignInUrl(url)) {
                                        view?.evaluateJavascript(
                                            YouTubeWebSupport.buildEarlyAdBlockJs(latestAdBlockerEnabled),
                                            null,
                                        )
                                    }
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    isLoading = false
                                    if (url != null) {
                                        currentUrl = url
                                        onCurrentUrlChanged?.invoke(url)
                                    }
                                    canGoBack = view?.canGoBack() == true
                                    if (!isSignInUrl(url)) {
                                        view?.evaluateJavascript(cleanupJs, null)
                                        view?.evaluateJavascript(YouTubeWebSupport.buildZoomToFitJs(latestZoomToFit), null)
                                        applyPlaybackStateJs(view, latestSpeed, latestLoop)
                                        if (latestRedirectEmptyHome) {
                                            view?.evaluateJavascript(emptyHomeGuardJs(), null)
                                        }
                                        lastCleanedUrl = url
                                    }
                                }

                                override fun doUpdateVisitedHistory(
                                    view: WebView?,
                                    url: String?,
                                    isReload: Boolean,
                                ) {
                                    if (tryInterceptNavigation(url, view)) {
                                        return
                                    }
                                    if (url != null) {
                                        currentUrl = url
                                        onCurrentUrlChanged?.invoke(url)
                                    }
                                    canGoBack = view?.canGoBack() == true
                                    if (!isSignInUrl(url) && url != null && url != lastCleanedUrl) {
                                        lastCleanedUrl = url
                                        view?.evaluateJavascript(cleanupJs, null)
                                        view?.evaluateJavascript(YouTubeWebSupport.buildZoomToFitJs(latestZoomToFit), null)
                                        applyPlaybackStateJs(view, latestSpeed, latestLoop)
                                        if (latestRedirectEmptyHome) {
                                            view?.evaluateJavascript(emptyHomeGuardJs(), null)
                                        }
                                    }
                                }

                                override fun onReceivedError(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                    error: WebResourceError?,
                                ) {
                                    if (request?.isForMainFrame == true) {
                                        hasLoadError = true
                                        isLoading = false
                                    }
                                }

                                override fun onRenderProcessGone(
                                    view: WebView?,
                                    detail: RenderProcessGoneDetail?,
                                ): Boolean {
                                    if (webViewRef === view) {
                                        webViewRef = null
                                    }
                                    if (view != null) {
                                        YouTubeWebSupport.safeDestroyWebView(
                                            view,
                                            jsInterfaceName = if (registeredJsInterface) "PulseWatchEvents" else null,
                                            rendererAlreadyDead = true,
                                        )
                                    }
                                    val shouldAutoRetry = rendererCrashCount < 2
                                    rendererCrashCount += 1
                                    lastDispatchedUrl = null
                                    mainHandler.postDelayed(
                                        {
                                            if (shouldAutoRetry) {
                                                webViewInstanceKey += 1
                                            } else {
                                                hasLoadError = true
                                                isLoading = false
                                            }
                                        },
                                        150L,
                                    )
                                    return true
                                }
                            }

                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    progress = newProgress
                                }

                                override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                                    if (view == null) return
                                    if (customView != null) {
                                        callback?.onCustomViewHidden()
                                        return
                                    }
                                    val density = ctx.resources.displayMetrics.density
                                    val minTouchPx = (48f * density).toInt()
                                    val padHPx = (14f * density).toInt()
                                    val padVPx = (8f * density).toInt()
                                    val marginPx = (16f * density).toInt()

                                    var localZoomEnabled = latestZoomToFit
                                    val scaleDetector = ScaleGestureDetector(
                                        ctx,
                                        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
                                            override fun onScale(detector: ScaleGestureDetector): Boolean {
                                                val factor = detector.scaleFactor
                                                if (factor > 1.06f && !localZoomEnabled) {
                                                    localZoomEnabled = true
                                                    applyZoomToFullscreenViews(true)
                                                    webViewRef?.evaluateJavascript(
                                                        YouTubeWebSupport.buildZoomToFitJs(true),
                                                        null,
                                                    )
                                                    latestOnToggleZoomToFit?.invoke()
                                                    return true
                                                } else if (factor < 0.94f && localZoomEnabled) {
                                                    localZoomEnabled = false
                                                    applyZoomToFullscreenViews(false)
                                                    webViewRef?.evaluateJavascript(
                                                        YouTubeWebSupport.buildZoomToFitJs(false),
                                                        null,
                                                    )
                                                    latestOnToggleZoomToFit?.invoke()
                                                    return true
                                                }
                                                return false
                                            }
                                        },
                                    )

                                    val wrapper = object : FrameLayout(ctx) {
                                        override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
                                            if (ev.pointerCount >= 2) {
                                                scaleDetector.onTouchEvent(ev)
                                            }
                                            return super.dispatchTouchEvent(ev)
                                        }
                                    }.apply {
                                        setBackgroundColor(AndroidColor.BLACK)
                                        clipChildren = true
                                        clipToPadding = true
                                    }
                                    wrapper.addView(
                                        view,
                                        FrameLayout.LayoutParams(
                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                        ),
                                    )

                                    val zoomBtn = ImageButton(ctx).apply {
                                        scaleType = ImageView.ScaleType.CENTER_INSIDE
                                        setImageDrawable(createZoomIconDrawable(localZoomEnabled, density))
                                        contentDescription = if (localZoomEnabled) "Switch video to fit" else "Zoom video to fill screen"
                                        val iconPad = (12f * density).toInt()
                                        setPadding(iconPad, iconPad, iconPad, iconPad)
                                        background = GradientDrawable().apply {
                                            shape = GradientDrawable.OVAL
                                            setColor(AndroidColor.argb(140, 18, 18, 18))
                                            setStroke((1f * density).toInt().coerceAtLeast(1), AndroidColor.argb(72, 255, 255, 255))
                                        }
                                        setOnClickListener {
                                            localZoomEnabled = !localZoomEnabled
                                            applyZoomToFullscreenViews(localZoomEnabled)
                                            webViewRef?.evaluateJavascript(
                                                YouTubeWebSupport.buildZoomToFitJs(localZoomEnabled),
                                                null,
                                            )
                                            latestOnToggleZoomToFit?.invoke()
                                        }
                                    }
                                    val zoomBtnParams = FrameLayout.LayoutParams(
                                        minTouchPx,
                                        minTouchPx,
                                        Gravity.TOP or Gravity.END,
                                    ).apply {
                                        topMargin = marginPx
                                        marginEnd = marginPx
                                    }
                                    wrapper.addView(zoomBtn, zoomBtnParams)

                                    customView = wrapper
                                    customVideoChild = view
                                    customZoomButton = zoomBtn
                                    customViewCallback = callback
                                    val decor = activity?.window?.decorView as? FrameLayout
                                    decor?.addView(
                                        wrapper,
                                        FrameLayout.LayoutParams(
                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                        ),
                                    )
                                    wrapper.post {
                                        applyZoomToFullscreenViews(localZoomEnabled)
                                        webViewRef?.evaluateJavascript(
                                            YouTubeWebSupport.buildZoomToFitJs(localZoomEnabled),
                                            null,
                                        )
                                    }
                                    activity?.let { act ->
                                        act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                                        val controller =
                                            WindowCompat.getInsetsController(act.window, act.window.decorView)
                                        controller.systemBarsBehavior =
                                            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                                        controller.hide(WindowInsetsCompat.Type.systemBars())
                                    }
                                }

                                override fun onHideCustomView() {
                                    exitFullscreen()
                                }
                            }

                            val startUrl = requestedUrl?.takeIf { it.isNotBlank() }
                                ?: currentUrl.takeIf { it.isNotBlank() }
                                ?: initialUrl.takeIf { it.isNotBlank() }
                                ?: YouTubeWebSupport.YOUTUBE_DEFAULT_FEED
                            currentUrl = startUrl
                            lastDispatchedUrl = startUrl
                            loadUrl(startUrl)
                            webViewRef = this
                        }
                    },
                    onRelease = { webView ->
                        if (webViewRef === webView) {
                            webViewRef = null
                        }
                        YouTubeWebSupport.safeDestroyWebView(
                            webView,
                            jsInterfaceName = if (registeredJsInterface) "PulseWatchEvents" else null,
                        )
                    },
                )
            }

            if (isLoading && progress in 1..99) {
                LinearProgressIndicator(
                    progress = { progress / 100f },
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.5.dp)
                        .align(Alignment.TopCenter),
                )
            }
        }

        if (hasLoadError) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(48.dp),
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Couldn't connect",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Check your connection and tap Retry.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(18.dp))
                Button(
                    onClick = {
                        hasLoadError = false
                        rendererCrashCount = 0
                        val target = Uri.parse(currentUrl).takeIf { it.scheme?.startsWith("http") == true }
                            ?.toString() ?: YouTubeWebSupport.YOUTUBE_MOBILE_HOME
                        val activeWebView = webViewRef
                        if (activeWebView == null) {
                            currentUrl = target
                            webViewInstanceKey += 1
                        } else {
                            activeWebView.loadUrl(target)
                        }
                    },
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    modifier = Modifier.height(48.dp),
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Retry")
                }
            }
        }
    }
}

private fun isSignInUrl(url: String?): Boolean {
    if (url == null) return false
    return url.contains("accounts.google.com", ignoreCase = true) ||
        url.contains("myaccount.google.com", ignoreCase = true)
}

private fun emptyHomeGuardJs(): String = """
    (function(){
      function checkEmptyHome(){
        try {
          var p = location.pathname || '/';
          if (p !== '/' && p.indexOf('/feed/trending') !== 0 && p.indexOf('/feed/explore') !== 0) return;
          if (location.href.indexOf('search_query=') !== -1) return;
          var nudge = document.querySelector('ytm-feed-nudge-renderer');
          var txt = (document.body && document.body.innerText) ? document.body.innerText.toLowerCase() : '';
          if (nudge || txt.indexOf('try searching to get started') !== -1 || txt.indexOf('start watching videos') !== -1) {
            location.replace('${YouTubeWebSupport.YOUTUBE_FALLBACK_FEED}');
          }
        } catch(e){}
      }
      checkEmptyHome();
      setTimeout(checkEmptyHome, 750);
    })();
""".trimIndent()
