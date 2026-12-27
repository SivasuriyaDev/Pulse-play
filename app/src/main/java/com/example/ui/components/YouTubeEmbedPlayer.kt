package com.example.ui.components

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.os.Handler
import android.os.Looper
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
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

private const val MAX_RENDERER_RETRIES = 1

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Stable
class YouTubePlayerController {
    internal var webView: WebView? = null

    var isPlaying by mutableStateOf(false)
        internal set
    var isMuted by mutableStateOf(false)
        internal set
    var isLooping by mutableStateOf(false)
        internal set
    var playbackRate by mutableFloatStateOf(1.0f)
        internal set
    var currentTimeSec by mutableFloatStateOf(0f)
        internal set
    var durationSec by mutableFloatStateOf(0f)
        internal set
    var errorCode by mutableStateOf<Int?>(null)
        internal set

    fun clearError() {
        errorCode = null
    }

    fun togglePlayPause() {
        val script = if (isPlaying) {
            "if(window.ytPlayer && ytPlayer.pauseVideo){ytPlayer.pauseVideo();}"
        } else {
            "if(window.ytPlayer && ytPlayer.playVideo){ytPlayer.playVideo();}"
        }
        exec(script)
        isPlaying = !isPlaying
    }

    fun pause() {
        exec("if(window.ytPlayer && ytPlayer.pauseVideo){ytPlayer.pauseVideo();}")
        isPlaying = false
    }

    fun play() {
        exec("if(window.ytPlayer && ytPlayer.playVideo){ytPlayer.playVideo();}")
        isPlaying = true
    }

    fun seekBy(deltaSeconds: Int) {
        exec(
            """
            (function(){
              if(window.ytPlayer && ytPlayer.getCurrentTime && ytPlayer.seekTo){
                var t = Math.max(0, ytPlayer.getCurrentTime() + ($deltaSeconds));
                ytPlayer.seekTo(t, true);
              }
            })();
            """.trimIndent(),
        )
    }

    fun seekToSeconds(seconds: Float) {
        val safeSec = seconds.coerceAtLeast(0f)
        currentTimeSec = safeSec
        exec(
            """
            (function(){
              if(window.ytPlayer && ytPlayer.seekTo){
                ytPlayer.seekTo($safeSec, true);
              }
            })();
            """.trimIndent(),
        )
    }

    fun seekToFraction(fraction: Float) {
        val clamped = fraction.coerceIn(0f, 1f)
        exec(
            """
            (function(){
              if(window.ytPlayer && ytPlayer.getDuration && ytPlayer.seekTo){
                var d = ytPlayer.getDuration() || 0;
                if(d > 0){ ytPlayer.seekTo(d * $clamped, true); }
              }
            })();
            """.trimIndent(),
        )
    }

    fun setSpeed(rate: Float) {
        playbackRate = rate
        exec("if(window.ytPlayer && ytPlayer.setPlaybackRate){ytPlayer.setPlaybackRate($rate);}")
    }

    fun toggleMute() {
        if (isMuted) {
            exec("if(window.ytPlayer && ytPlayer.unMute){ytPlayer.unMute();}")
            isMuted = false
        } else {
            exec("if(window.ytPlayer && ytPlayer.mute){ytPlayer.mute();}")
            isMuted = true
        }
    }

    fun toggleLoop() {
        val next = !isLooping
        isLooping = next
        exec("window.__pulseLoop = $next;")
    }

    private fun exec(js: String) {
        val target = webView ?: return
        target.post {
            if (target === webView && target.isAttachedToWindow) {
                runCatching { target.evaluateJavascript(js, null) }
            }
        }
    }
}

@Composable
fun rememberYouTubePlayerController(): YouTubePlayerController = remember { YouTubePlayerController() }

/**
 * Official YouTube IFrame embed player configured with:
 * - Valid HTTPS app package baseURL/origin + strict-origin-when-cross-origin referrer (fixes Error 153)
 * - Shared persistent CookieManager session across Web, Player & Comments
 * - Real device WebView User-Agent (avoids UA/TLS mismatch bot flags)
 * - Safe AndroidView onRelease teardown (prevents native aw_browser_terminator crashes)
 * - Bounded renderer crash recovery (max 1 auto-retry, then manual fallback card)
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun YouTubeEmbedPlayer(
    videoId: String,
    autoplay: Boolean,
    modifier: Modifier = Modifier,
    isShortsMode: Boolean = false,
    controller: YouTubePlayerController = rememberYouTubePlayerController(),
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val appOrigin = remember(context) { YouTubeWebSupport.buildAppReferer(context) }
    var customView by remember { mutableStateOf<View?>(null) }
    var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }
    var webViewInstanceKey by remember { mutableIntStateOf(0) }
    var crashCount by remember(videoId) { mutableIntStateOf(0) }
    var showRendererFallback by remember(videoId) { mutableStateOf(false) }

    val embedHtml = remember(videoId, autoplay, isShortsMode, appOrigin) {
        val autoFlag = if (autoplay) 1 else 0
        val loopFlag = if (isShortsMode) 1 else 0
        val safeVideoId = videoId.replace(Regex("[^a-zA-Z0-9_-]"), "")
        val srcUrl = buildString {
            append("https://www.youtube-nocookie.com/embed/")
            append(safeVideoId)
            append("?enablejsapi=1")
            append("&playsinline=1")
            append("&autoplay=$autoFlag")
            append("&rel=0")
            append("&modestbranding=1")
            append("&fs=1")
            append("&iv_load_policy=3")
            append("&controls=1")
            append("&origin=$appOrigin")
            append("&widget_referrer=$appOrigin")
            if (isShortsMode) {
                append("&loop=1&playlist=$safeVideoId")
            }
        }
        """
        <!DOCTYPE html>
        <html>
        <head>
          <meta charset="utf-8" />
          <meta name="referrer" content="strict-origin-when-cross-origin" />
          <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no" />
          <style>
            * { margin: 0; padding: 0; box-sizing: border-box; }
            html, body { width: 100%; height: 100%; background: #000000; overflow: hidden; }
            iframe { width: 100%; height: 100%; border: 0; display: block; }
          </style>
        </head>
        <body>
          <iframe
            id="ytplayer"
            src="$srcUrl"
            title="YouTube video player"
            referrerpolicy="strict-origin-when-cross-origin"
            allow="accelerometer; autoplay; clipboard-write; encrypted-media; gyroscope; picture-in-picture; web-share; fullscreen"
            allowfullscreen>
          </iframe>
          <script src="https://www.youtube.com/iframe_api"></script>
          <script>
            window.__pulseLoop = ${loopFlag == 1};
            var ytPlayer;
            function onYouTubeIframeAPIReady() {
              try {
                ytPlayer = new YT.Player('ytplayer', {
                  events: {
                    'onReady': function(e) {
                      if (window.PulseBridge) {
                        window.PulseBridge.onReady(e.target.getDuration() || 0);
                      }
                      if (window.__pulseTimer) { clearInterval(window.__pulseTimer); }
                      window.__pulseTimer = setInterval(function() {
                        if (ytPlayer && ytPlayer.getCurrentTime && window.PulseBridge) {
                          window.PulseBridge.onProgress(
                            ytPlayer.getCurrentTime() || 0,
                            ytPlayer.getDuration() || 0
                          );
                        }
                      }, 750);
                    },
                    'onStateChange': function(e) {
                      if (e.data === YT.PlayerState.ENDED && window.__pulseLoop) {
                        ytPlayer.seekTo(0, true);
                        ytPlayer.playVideo();
                      }
                      if (window.PulseBridge) {
                        window.PulseBridge.onStateChange(e.data);
                      }
                    },
                    'onError': function(e) {
                      if (window.PulseBridge) {
                        window.PulseBridge.onError(e && e.data ? e.data : 153);
                      }
                    }
                  }
                });
              } catch (err) {
                if (window.PulseBridge) { window.PulseBridge.onError(153); }
              }
            }
          </script>
        </body>
        </html>
        """.trimIndent()
    }

    fun exitFullscreen() {
        customView?.let { view ->
            val decor = activity?.window?.decorView as? FrameLayout
            decor?.removeView(view)
        }
        customViewCallback?.onCustomViewHidden()
        customView = null
        customViewCallback = null
        activity?.let { act ->
            act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            WindowCompat.getInsetsController(act.window, act.window.decorView)
                .show(WindowInsetsCompat.Type.systemBars())
        }
    }

    BackHandler(enabled = customView != null) {
        exitFullscreen()
    }

    LaunchedEffect(videoId, autoplay) {
        controller.isPlaying = autoplay
        controller.currentTimeSec = 0f
        controller.durationSec = 0f
        controller.errorCode = null
        crashCount = 0
        showRendererFallback = false
    }

    DisposableEffect(Unit) {
        onDispose {
            exitFullscreen()
            controller.webView = null
        }
    }

    Box(modifier = modifier.background(Color.Black)) {
        if (showRendererFallback) {
            RendererFallbackCard(
                videoId = videoId,
                onRetry = {
                    crashCount = 0
                    showRendererFallback = false
                    webViewInstanceKey += 1
                },
                onOpenYouTube = { YouTubeWebSupport.openInYouTubeApp(context, videoId) },
            )
        } else {
            key(webViewInstanceKey) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT,
                            )
                            setBackgroundColor(android.graphics.Color.BLACK)
                            YouTubeWebSupport.configurePrivacyCookies(this)
                            YouTubeWebSupport.applyStandardWebSettings(this, autoplayAllowed = true)

                            addJavascriptInterface(
                                object {
                                    @JavascriptInterface
                                    fun onReady(duration: Float) {
                                        post {
                                            controller.errorCode = null
                                            controller.durationSec = duration
                                        }
                                    }

                                    @JavascriptInterface
                                    fun onProgress(current: Float, duration: Float) {
                                        post {
                                            controller.currentTimeSec = current
                                            if (duration > 0f) controller.durationSec = duration
                                        }
                                    }

                                    @JavascriptInterface
                                    fun onStateChange(state: Int) {
                                        post {
                                            if (state == 1) {
                                                controller.errorCode = null
                                                controller.isPlaying = true
                                            } else if (state == 2 || state == 0) {
                                                controller.isPlaying = false
                                            }
                                        }
                                    }

                                    @JavascriptInterface
                                    fun onError(code: Int) {
                                        post {
                                            controller.errorCode = code
                                            controller.isPlaying = false
                                        }
                                    }
                                },
                                "PulseBridge",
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
                                    return !YouTubeWebSupport.isAllowedYouTubeHost(uri.host)
                                }

                                override fun onReceivedError(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                    error: WebResourceError?,
                                ) {
                                    if (request?.isForMainFrame == true) {
                                        controller.errorCode = error?.errorCode ?: 153
                                    }
                                }

                                override fun onRenderProcessGone(
                                    view: WebView?,
                                    detail: RenderProcessGoneDetail?,
                                ): Boolean {
                                    controller.webView = null
                                    controller.isPlaying = false
                                    val shouldRetry = crashCount < MAX_RENDERER_RETRIES
                                    crashCount += 1
                                    Handler(Looper.getMainLooper()).post {
                                        if (shouldRetry) {
                                            webViewInstanceKey += 1
                                        } else {
                                            showRendererFallback = true
                                        }
                                    }
                                    if (view != null) {
                                        YouTubeWebSupport.safeDestroyWebView(view, "PulseBridge")
                                    }
                                    return true
                                }
                            }

                            webChromeClient = object : WebChromeClient() {
                                override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                                    if (view == null) return
                                    if (customView != null) {
                                        callback?.onCustomViewHidden()
                                        return
                                    }
                                    customView = view
                                    customViewCallback = callback
                                    val decor = activity?.window?.decorView as? FrameLayout
                                    decor?.addView(
                                        view,
                                        FrameLayout.LayoutParams(
                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                        ),
                                    )
                                    activity?.let { act ->
                                        act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                                        val insetsController =
                                            WindowCompat.getInsetsController(act.window, act.window.decorView)
                                        insetsController.systemBarsBehavior =
                                            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                                        insetsController.hide(WindowInsetsCompat.Type.systemBars())
                                    }
                                }

                                override fun onHideCustomView() {
                                    exitFullscreen()
                                }
                            }

                            loadDataWithBaseURL(
                                appOrigin,
                                embedHtml,
                                "text/html",
                                "UTF-8",
                                null,
                            )
                            tag = "$videoId-$autoplay-$isShortsMode"
                            controller.webView = this
                        }
                    },
                    update = { webView ->
                        controller.webView = webView
                        val currentTag = webView.tag as? String
                        val desiredTag = "$videoId-$autoplay-$isShortsMode"
                        if (currentTag != desiredTag) {
                            webView.tag = desiredTag
                            webView.loadDataWithBaseURL(
                                appOrigin,
                                embedHtml,
                                "text/html",
                                "UTF-8",
                                null,
                            )
                        }
                    },
                    onRelease = { webView ->
                        if (controller.webView === webView) {
                            controller.webView = null
                        }
                        YouTubeWebSupport.safeDestroyWebView(webView, "PulseBridge")
                    },
                )
            }
        }
    }
}

/**
 * Clean inline mobile YouTube Web watch player used as fallback when YouTube restricts
 * anonymous embedding (Error 150/152/153 or bot verification). Uses bounded recovery
 * and AndroidView onRelease cleanup to prevent renderer crashes.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun YouTubeWebFallbackPlayer(
    videoId: String,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    var webViewKey by remember { mutableIntStateOf(0) }
    var crashCount by remember(videoId) { mutableIntStateOf(0) }
    var showRendererFallback by remember(videoId) { mutableStateOf(false) }
    var customView by remember { mutableStateOf<View?>(null) }
    var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }

    val cleanupJs = remember {
        YouTubeWebSupport.buildCleanupJs(hidePivotBar = true, hideTopBar = true)
    }

    fun exitFullscreen() {
        customView?.let { view ->
            val decor = activity?.window?.decorView as? FrameLayout
            decor?.removeView(view)
        }
        customViewCallback?.onCustomViewHidden()
        customView = null
        customViewCallback = null
        activity?.let { act ->
            act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            WindowCompat.getInsetsController(act.window, act.window.decorView)
                .show(WindowInsetsCompat.Type.systemBars())
        }
    }

    BackHandler(enabled = customView != null) {
        exitFullscreen()
    }

    DisposableEffect(Unit) {
        onDispose { exitFullscreen() }
    }

    Box(modifier = modifier.background(Color.Black)) {
        if (showRendererFallback) {
            RendererFallbackCard(
                videoId = videoId,
                onRetry = {
                    crashCount = 0
                    showRendererFallback = false
                    webViewKey += 1
                },
                onOpenYouTube = { YouTubeWebSupport.openInYouTubeApp(context, videoId) },
            )
        } else {
            key(webViewKey) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT,
                            )
                            setBackgroundColor(android.graphics.Color.BLACK)
                            YouTubeWebSupport.configurePrivacyCookies(this)
                            YouTubeWebSupport.applyStandardWebSettings(this, autoplayAllowed = true)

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
                                    return !YouTubeWebSupport.isAllowedYouTubeHost(uri.host)
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    view?.evaluateJavascript(cleanupJs, null)
                                }

                                override fun onRenderProcessGone(
                                    view: WebView?,
                                    detail: RenderProcessGoneDetail?,
                                ): Boolean {
                                    val shouldRetry = crashCount < MAX_RENDERER_RETRIES
                                    crashCount += 1
                                    Handler(Looper.getMainLooper()).post {
                                        if (shouldRetry) {
                                            webViewKey += 1
                                        } else {
                                            showRendererFallback = true
                                        }
                                    }
                                    if (view != null) {
                                        YouTubeWebSupport.safeDestroyWebView(view)
                                    }
                                    return true
                                }
                            }

                            webChromeClient = object : WebChromeClient() {
                                override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                                    if (view == null) return
                                    if (customView != null) {
                                        callback?.onCustomViewHidden()
                                        return
                                    }
                                    customView = view
                                    customViewCallback = callback
                                    val decor = activity?.window?.decorView as? FrameLayout
                                    decor?.addView(
                                        view,
                                        FrameLayout.LayoutParams(
                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                        ),
                                    )
                                    activity?.let { act ->
                                        act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                                        val insetsController =
                                            WindowCompat.getInsetsController(act.window, act.window.decorView)
                                        insetsController.systemBarsBehavior =
                                            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                                        insetsController.hide(WindowInsetsCompat.Type.systemBars())
                                    }
                                }

                                override fun onHideCustomView() {
                                    exitFullscreen()
                                }
                            }

                            val url = "https://m.youtube.com/watch?v=$videoId"
                            tag = url
                            loadUrl(url)
                        }
                    },
                    update = { webView ->
                        val desiredUrl = "https://m.youtube.com/watch?v=$videoId"
                        if (webView.tag != desiredUrl) {
                            webView.tag = desiredUrl
                            webView.loadUrl(desiredUrl)
                        }
                    },
                    onRelease = { webView ->
                        YouTubeWebSupport.safeDestroyWebView(webView)
                    },
                )
            }
        }
    }
}

@Composable
private fun RendererFallbackCard(
    videoId: String,
    onRetry: () -> Unit,
    onOpenYouTube: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0F0F0F))
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = "Video player reset to free memory",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = Color.White,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Tap Retry to reload or open directly in YouTube.",
            style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = 0.72f),
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = onRetry,
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = Color.White,
                ),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                modifier = Modifier.height(40.dp),
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.size(6.dp))
                Text("Retry", style = MaterialTheme.typography.labelLarge)
            }
            Surface(
                onClick = onOpenYouTube,
                shape = RoundedCornerShape(50),
                color = Color.White.copy(alpha = 0.14f),
            ) {
                Text(
                    text = "Open YT",
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                )
            }
        }
    }
}
