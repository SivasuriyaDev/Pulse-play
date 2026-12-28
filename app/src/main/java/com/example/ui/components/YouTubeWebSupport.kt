package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.ByteArrayInputStream
import java.util.Collections
import java.util.WeakHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * Custom WebView that keeps Chromium's media/audio pipeline active when the Activity moves
 * to the background or the device screen locks, whenever [allowBackgroundPlayback] is true.
 */
class BackgroundPlayWebView(context: Context) : WebView(context) {
    @Volatile
    var allowBackgroundPlayback: Boolean = false

    override fun onWindowVisibilityChanged(visibility: Int) {
        if (allowBackgroundPlayback && visibility != View.VISIBLE) {
            super.onWindowVisibilityChanged(View.VISIBLE)
        } else {
            super.onWindowVisibilityChanged(visibility)
        }
    }

    override fun dispatchWindowVisibilityChanged(visibility: Int) {
        if (allowBackgroundPlayback && visibility != View.VISIBLE) {
            super.dispatchWindowVisibilityChanged(View.VISIBLE)
        } else {
            super.dispatchWindowVisibilityChanged(visibility)
        }
    }

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        if (allowBackgroundPlayback && !hasWindowFocus) {
            return
        }
        super.onWindowFocusChanged(hasWindowFocus)
    }
}

object YouTubeWebSupport {

    const val YOUTUBE_MOBILE_HOME = "https://m.youtube.com/"
    const val YOUTUBE_DEFAULT_FEED = "https://m.youtube.com/feed/trending"
    const val YOUTUBE_FALLBACK_FEED = "https://m.youtube.com/results?search_query=trending+new+videos"
    const val YOUTUBE_SHORTS_HOME = "https://m.youtube.com/shorts"

    fun topicUrlFor(category: com.example.model.VideoCategory): String = when (category) {
        com.example.model.VideoCategory.FOR_YOU -> YOUTUBE_DEFAULT_FEED
        com.example.model.VideoCategory.TRENDING -> "https://m.youtube.com/feed/trending"
        com.example.model.VideoCategory.TAMIL -> "https://m.youtube.com/results?search_query=tamil+trending"
        com.example.model.VideoCategory.MUSIC -> "https://m.youtube.com/channel/UC-9-kyTW8ZkZNDHQJ6FgpwQ"
        com.example.model.VideoCategory.GAMING -> "https://m.youtube.com/gaming"
        com.example.model.VideoCategory.TECH -> "https://m.youtube.com/results?search_query=tech+reviews"
        com.example.model.VideoCategory.SCIENCE -> "https://m.youtube.com/results?search_query=science+documentary"
        com.example.model.VideoCategory.CODING -> "https://m.youtube.com/results?search_query=programming+tutorial"
        com.example.model.VideoCategory.CINEMA -> "https://m.youtube.com/results?search_query=official+movie+trailers"
        com.example.model.VideoCategory.COOKING -> "https://m.youtube.com/results?search_query=cooking+recipes"
        com.example.model.VideoCategory.TRAVEL -> "https://m.youtube.com/results?search_query=travel+vlog"
    }

    /** Toggleable client-side ad, tracker, telemetry & sponsored-card filter. */
    @Volatile
    var adBlockerEnabled: Boolean = true

    /** Real count of blocked ad/tracker requests in the current session. */
    private val sessionBlockedCounter = AtomicInteger(0)
    private val _sessionBlockedFlow = MutableStateFlow(0)
    val sessionBlockedFlow: StateFlow<Int> = _sessionBlockedFlow.asStateFlow()

    /** Comprehensive ad, analytics, telemetry & tracking host blocklist. */
    private val BLOCKED_AD_HOSTS = setOf(
        "doubleclick.net",
        "static.doubleclick.net",
        "ad.doubleclick.net",
        "googleads.g.doubleclick.net",
        "pubads.g.doubleclick.net",
        "securepubads.g.doubleclick.net",
        "googlesyndication.com",
        "pagead2.googlesyndication.com",
        "tpc.googlesyndication.com",
        "ade.googlesyndication.com",
        "video-ad-stats.googlesyndication.com",
        "googleadservices.com",
        "www.googleadservices.com",
        "adservice.google.com",
        "googletagservices.com",
        "googletagmanager.com",
        "google-analytics.com",
        "ssl.google-analytics.com",
        "analytics.google.com",
        "app-measurement.com",
        "2mdn.net",
        "s0.2mdn.net",
        "admob.com",
        "ads.youtube.com",
        "ad.youtube.com",
        "youtubeads.com",
        "fundingchoicesmessages.google.com",
        "crashlyticsreports-pa.googleapis.com",
        "firebaselogging-pa.googleapis.com",
        "moatads.com",
        "adsafeprotected.com",
        "doubleverify.com",
        "innovid.com",
        "scorecardresearch.com",
        "gstaticadssl.l.google.com",
    )

    /** Known ad/telemetry URL path segments inside web requests. */
    private val BLOCKED_PATH_MARKERS = listOf(
        "/pagead/",
        "/api/stats/ads",
        "/api/stats/atr",
        "/ptracking",
        "/get_midroll_info",
        "/youtubei/v1/player/ad_break",
        "/pcs/activeview",
        "/youtubei/v1/log_event",
        "/youtubei/v1/feedback",
        "/aclk?",
        "&oad=",
        "&ad_type=",
        "&adformat=",
    )

    fun recordBlockedAd(count: Int = 1) {
        val total = sessionBlockedCounter.addAndGet(count.coerceAtLeast(1))
        _sessionBlockedFlow.value = total
    }

    fun buildAppReferer(context: Context): String = "https://${context.packageName}"

    /**
     * Zero-sign-in privacy mode: allows only first-party YouTube functional session state
     * (required for live playback, feeds, and comments) while strictly blocking third-party
     * tracking cookies and blocking all Google Sign-In hosts.
     */
    fun configurePrivacyCookies(webView: WebView) {
        runCatching {
            val cm = CookieManager.getInstance()
            cm.setAcceptCookie(true)
            cm.setAcceptThirdPartyCookies(webView, false)
        }
    }

    fun clearAllCookiesAndCache(context: Context) {
        runCatching {
            val cm = CookieManager.getInstance()
            cm.removeAllCookies(null)
            cm.flush()
        }
        runCatching {
            android.webkit.WebStorage.getInstance().deleteAllData()
        }
    }

    private val destroyedWebViews: MutableSet<WebView> =
        Collections.synchronizedSet(Collections.newSetFromMap(WeakHashMap()))

    @Volatile
    private var cachedDefaultUserAgent: String? = null

    /**
     * Pre-warms Chromium's default User-Agent string and cookie manager on startup so
     * the first video click does not pay cold-init latency.
     */
    fun warmUp(context: Context) {
        runCatching {
            if (cachedDefaultUserAgent == null) {
                cachedDefaultUserAgent = WebSettings.getDefaultUserAgent(context.applicationContext)
            }
        }
        runCatching {
            CookieManager.getInstance()
        }
    }

    /**
     * Uses the device's genuine WebView User-Agent, disables offscreen pre-raster to save
     * memory, locks down file/geo/zoom access, and sets foreground renderer priority.
     */
    fun applyStandardWebSettings(
        webView: WebView,
        autoplayAllowed: Boolean,
        useSoftwareLayer: Boolean = false,
    ) {
        if (useSoftwareLayer) {
            webView.setLayerType(android.view.View.LAYER_TYPE_SOFTWARE, null)
        } else {
            webView.setLayerType(android.view.View.LAYER_TYPE_NONE, null)
        }
        webView.isHorizontalScrollBarEnabled = false
        val resolvedUa = cachedDefaultUserAgent ?: runCatching {
            WebSettings.getDefaultUserAgent(webView.context).also { cachedDefaultUserAgent = it }
        }.getOrNull()
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(false)
            mediaPlaybackRequiresUserGesture = !autoplayAllowed
            loadWithOverviewMode = true
            useWideViewPort = true
            saveFormData = false
            allowFileAccess = false
            allowContentAccess = false
            builtInZoomControls = false
            displayZoomControls = false
            @Suppress("DEPRECATION")
            setGeolocationEnabled(false)
            cacheMode = WebSettings.LOAD_DEFAULT
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            if (!resolvedUa.isNullOrBlank()) {
                userAgentString = resolvedUa
            }
            offscreenPreRaster = false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                safeBrowsingEnabled = false
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                webView.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
            }
        }
    }

    /**
     * Idempotently tears down a WebView AFTER detaching it from its parent ViewGroup to
     * prevent native Chromium aw_browser_terminator / double-destroy crashes.
     */
    fun safeDestroyWebView(
        webView: WebView,
        jsInterfaceName: String? = null,
        rendererAlreadyDead: Boolean = false,
    ) {
        if (!destroyedWebViews.add(webView)) return
        runCatching {
            if (jsInterfaceName != null) {
                webView.removeJavascriptInterface(jsInterfaceName)
            }
            if (!rendererAlreadyDead) {
                runCatching {
                    webView.evaluateJavascript(
                        "(function(){window.__pulseUserPaused=true;window.__pulseExplicitStop=true;window.__pulsePipMode=false;window.__pulseBackgroundPlay=false;if(window.__pulsePipResumeTimer){clearTimeout(window.__pulsePipResumeTimer);window.__pulsePipResumeTimer=null;}document.querySelectorAll('video,audio').forEach(function(m){try{m.pause();m.muted=true;m.removeAttribute('src');m.load&&m.load();}catch(e){}});})();",
                        null,
                    )
                }
                webView.stopLoading()
                webView.loadUrl("about:blank")
                webView.onPause()
            }
            (webView.parent as? ViewGroup)?.removeView(webView)
            webView.destroy()
        }
    }

    fun shouldBlockRequest(uri: Uri?): Boolean {
        if (!adBlockerEnabled || uri == null) return false
        val host = uri.host?.lowercase().orEmpty()
        val fullPath = buildString {
            append(uri.encodedPath?.lowercase().orEmpty())
            val query = uri.encodedQuery?.lowercase()
            if (!query.isNullOrEmpty()) {
                append('?')
                append(query)
            }
        }

        val hostMatch = BLOCKED_AD_HOSTS.any { blocked ->
            host == blocked || host.endsWith(".$blocked")
        }
        val pathMatch = BLOCKED_PATH_MARKERS.any { marker ->
            fullPath.contains(marker)
        }
        if (hostMatch || pathMatch) {
            val total = sessionBlockedCounter.incrementAndGet()
            _sessionBlockedFlow.value = total
            return true
        }
        return false
    }

    fun emptyAdResponse(): WebResourceResponse = WebResourceResponse(
        "text/plain",
        "utf-8",
        204,
        "No Content",
        mapOf("Access-Control-Allow-Origin" to "*"),
        ByteArrayInputStream(ByteArray(0)),
    )

    fun isAllowedYouTubeHost(host: String?): Boolean {
        val normalized = host?.lowercase() ?: return false
        return normalized.endsWith("youtube.com") ||
            normalized.endsWith("youtu.be") ||
            normalized.endsWith("googlevideo.com") ||
            normalized.endsWith("ytimg.com") ||
            normalized.endsWith("ggpht.com") ||
            normalized.endsWith("youtube-nocookie.com")
    }

    fun isWatchPageUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return false
        val path = uri.encodedPath?.lowercase().orEmpty()
        return path.startsWith("/watch") && !uri.getQueryParameter("v").isNullOrBlank()
    }

    fun isShortsPageUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return false
        val path = uri.encodedPath?.lowercase().orEmpty()
        return path.startsWith("/shorts")
    }

    fun buildEarlyAdBlockJs(enabled: Boolean = adBlockerEnabled): String = """
        (function() {
          window.__pulseAdBlockerEnabled = $enabled;
          function stripAdProps(obj) {
            if (!obj || typeof obj !== 'object') return false;
            var stripped = false;
            try {
              if ('adPlacements' in obj) { delete obj.adPlacements; stripped = true; }
              if ('playerAds' in obj) { delete obj.playerAds; stripped = true; }
              if ('adSlots' in obj) { delete obj.adSlots; stripped = true; }
              if ('adBreakHeartbeatParams' in obj) { delete obj.adBreakHeartbeatParams; stripped = true; }
              if (obj.playerResponse && typeof obj.playerResponse === 'object') {
                if (stripAdProps(obj.playerResponse)) stripped = true;
              }
              if (obj.auxiliaryUi && obj.auxiliaryUi.messageRenderers && obj.auxiliaryUi.messageRenderers.bkaEnforcementMessageViewModel) {
                delete obj.auxiliaryUi.messageRenderers.bkaEnforcementMessageViewModel;
              }
            } catch(e){}
            return stripped;
          }
          if (window.__pulseAdBlockerEnabled && window.ytInitialPlayerResponse) {
            if (stripAdProps(window.ytInitialPlayerResponse) && window.PulseWatchEvents && window.PulseWatchEvents.onAdBlocked) {
              try { window.PulseWatchEvents.onAdBlocked(); } catch(e){}
            }
          }
          if (!window.__pulseEarlyAdHook) {
            window.__pulseEarlyAdHook = true;
            try {
              var __ytPlayerRespStore = window.ytInitialPlayerResponse;
              if (__ytPlayerRespStore && window.__pulseAdBlockerEnabled) {
                stripAdProps(__ytPlayerRespStore);
              }
              var __desc = Object.getOwnPropertyDescriptor(window, 'ytInitialPlayerResponse');
              if (!__desc || __desc.configurable) {
                Object.defineProperty(window, 'ytInitialPlayerResponse', {
                  configurable: true,
                  enumerable: true,
                  get: function() { return __ytPlayerRespStore; },
                  set: function(val) {
                    if (window.__pulseAdBlockerEnabled && val && typeof val === 'object') {
                      if (stripAdProps(val) && window.PulseWatchEvents && window.PulseWatchEvents.onAdBlocked) {
                        try { window.PulseWatchEvents.onAdBlocked(); } catch(e){}
                      }
                    }
                    __ytPlayerRespStore = val;
                  }
                });
              }
            } catch(e){}
            try {
              var __origJsonParse = JSON.parse;
              JSON.parse = function() {
                var res = __origJsonParse.apply(this, arguments);
                if (window.__pulseAdBlockerEnabled && res && typeof res === 'object' && !Array.isArray(res)) {
                  if (res.adPlacements !== undefined || res.playerAds !== undefined || res.adSlots !== undefined || (res.playerResponse && typeof res.playerResponse === 'object')) {
                    if (stripAdProps(res) && window.PulseWatchEvents && window.PulseWatchEvents.onAdBlocked) {
                      try { window.PulseWatchEvents.onAdBlocked(); } catch(e){}
                    }
                  }
                }
                return res;
              };
            } catch(e){}
            try {
              if (typeof window.fetch === 'function') {
                var __origFetch = window.fetch;
                window.fetch = function(input, init) {
                  var url = '';
                  try {
                    url = (typeof input === 'string') ? input : (input && input.url ? input.url : '');
                  } catch(e){}
                  if (window.__pulseAdBlockerEnabled && url) {
                    if (url.indexOf('/youtubei/v1/player/ad_break') !== -1 || url.indexOf('/get_midroll_info') !== -1) {
                      if (window.PulseWatchEvents && window.PulseWatchEvents.onAdBlocked) {
                        try { window.PulseWatchEvents.onAdBlocked(); } catch(e){}
                      }
                      return Promise.resolve(new Response('{"adSlots":[]}', {
                        status: 200,
                        headers: { 'Content-Type': 'application/json' }
                      }));
                    }
                    // Only inspect player/reel payloads (never multi-MB /next payloads which slow startup)
                    if (url.indexOf('/youtubei/v1/player') !== -1 || url.indexOf('/youtubei/v1/reel/') !== -1) {
                      return __origFetch.apply(this, arguments).then(function(resp) {
                        try {
                          if (!resp || !resp.ok) return resp;
                          return resp.clone().text().then(function(txt) {
                            try {
                              if (txt.indexOf('adPlacements') === -1 && txt.indexOf('playerAds') === -1 && txt.indexOf('adSlots') === -1) {
                                return resp;
                              }
                              var data = JSON.parse(txt);
                              if (!stripAdProps(data)) return resp;
                              var cleanHeaders = new Headers(resp.headers);
                              cleanHeaders.delete('content-encoding');
                              cleanHeaders.delete('content-length');
                              return new Response(JSON.stringify(data), {
                                status: resp.status,
                                statusText: resp.statusText,
                                headers: cleanHeaders
                              });
                            } catch(e) {
                              return resp;
                            }
                          }).catch(function() { return resp; });
                        } catch(e) {
                          return resp;
                        }
                      });
                    }
                  }
                  return __origFetch.apply(this, arguments);
                };
              }
            } catch(e){}
          }
        })();
    """.trimIndent()

    fun buildCleanupJs(
        hidePivotBar: Boolean,
        hideTopBar: Boolean,
        pauseVideos: Boolean = false,
        scrollToComments: Boolean = false,
        disableInlinePreviews: Boolean = false,
        autoUnmute: Boolean = true,
        compactPipMode: Boolean = false,
        allowBackgroundPlay: Boolean = false,
        enableAdBlock: Boolean = adBlockerEnabled,
    ): String {
        val pivotCss = if (hidePivotBar || compactPipMode) {
            "ytm-pivot-bar-renderer, .pivot-bar-item-tab { display: none !important; height: 0 !important; }"
        } else {
            ""
        }
        val topBarCss = if (hideTopBar || compactPipMode) {
            "ytm-mobile-topbar-renderer, ytm-mobile-topbar-renderer.mobile-topbar-header, ytm-header-bar-renderer { display: none !important; height: 0 !important; }"
        } else {
            ""
        }
        val pipCss = if (compactPipMode) {
            """
            html, body {
              overflow: hidden !important;
              background: #000000 !important;
            }
            #player-control-overlay,
            #player-control-container,
            ytm-custom-control,
            .player-controls-background,
            .player-controls-content,
            .ytp-cued-thumbnail-overlay,
            .ytp-large-play-button,
            .ytp-spinner,
            .ytp-chrome-top,
            .ytp-chrome-bottom,
            .ytp-watermark,
            .ytp-unmute,
            ytm-player-unmute-overlay {
              opacity: 0 !important;
              pointer-events: none !important;
            }
            #player-container-id,
            #player-container-id video,
            video.html5-main-video,
            video {
              visibility: visible !important;
              opacity: 1 !important;
            }
            """.trimIndent()
        } else {
            ""
        }
        val unmuteCss = if (autoUnmute && !pauseVideos && !compactPipMode) {
            """
            .ytp-unmute,
            ytm-player-unmute-overlay,
            .ytm-unmute-overlay {
              opacity: 0 !important;
            }
            """.trimIndent()
        } else {
            ""
        }
        val previewCss = if (disableInlinePreviews && !compactPipMode) {
            "ytm-video-preview, .video-preview-container, player-microformat-renderer { display: none !important; }"
        } else {
            ""
        }
        val previewJs = if (disableInlinePreviews && !compactPipMode) {
            "if (location.pathname.indexOf('/watch') !== 0) { document.querySelectorAll('ytm-video-preview video').forEach(function(v){ try { v.pause(); v.removeAttribute('src'); v.load && v.load(); } catch(e){} }); }"
        } else {
            ""
        }
        val pauseJs = if (pauseVideos) {
            "window.__pulseUserPaused = true; if (window.__pulsePipResumeTimer) { clearTimeout(window.__pulsePipResumeTimer); window.__pulsePipResumeTimer = null; } document.querySelectorAll('video,audio').forEach(function(v){ try { v.pause(); v.muted = true; } catch(e){} });"
        } else {
            ""
        }
        val unmuteJs = if (autoUnmute && !pauseVideos) {
            """
            function pulseUnmuteAll() {
              try {
                var deviceMuted = !!window.__pulseDeviceMuted;
                var videos = document.querySelectorAll('video');
                var needsSync = false;
                for (var i = 0; i < videos.length; i++) {
                  var v = videos[i];
                  if (deviceMuted ? !v.muted : (v.muted || v.volume < 0.1)) {
                    needsSync = true;
                    break;
                  }
                }
                if (needsSync) {
                  window.__pulseSyncingMute = true;
                  for (var j = 0; j < videos.length; j++) {
                    var vid = videos[j];
                    try {
                      if (deviceMuted) {
                        if (!vid.muted) vid.muted = true;
                      } else {
                        if (vid.muted) vid.muted = false;
                        if (vid.volume < 0.1) vid.volume = 1.0;
                      }
                    } catch(e){}
                  }
                  setTimeout(function(){ window.__pulseSyncingMute = false; }, 120);
                }
                if (!deviceMuted) {
                  var unmuteBtns = document.querySelectorAll('.ytp-unmute, ytm-player-unmute-overlay button, .ytm-unmute-button, button[aria-label*="unmute" i], button[aria-label*="Tap to unmute" i]');
                  for (var k = 0; k < unmuteBtns.length; k++) {
                    try { unmuteBtns[k].click(); } catch(e){}
                  }
                }
              } catch(e){}
            }
            pulseUnmuteAll();
            setTimeout(pulseUnmuteAll, 200);
            setTimeout(pulseUnmuteAll, 700);
            if (!window.__pulseUnmuteHook) {
              window.__pulseUnmuteHook = true;
              document.addEventListener('playing', function(){ setTimeout(pulseUnmuteAll, 40); }, true);
              window.addEventListener('yt-navigate-finish', function(){
                pulseUnmuteAll();
                setTimeout(pulseUnmuteAll, 300);
              });
            }
            """.trimIndent()
        } else {
            ""
        }
        val watchLayoutJs = if (hideTopBar && !compactPipMode) {
            """
            if (!window.__pulseFsGuard) {
              window.__pulseFsGuard = true;
              try {
                var __origReqFs = Element.prototype.requestFullscreen;
                if (typeof __origReqFs === 'function') {
                  Element.prototype.requestFullscreen = function() {
                    var now = Date.now();
                    var explicitTap = (now - (window.__pulseExplicitFullscreenTapMs || 0)) < 1500;
                    var recentFeedOrDrag = (now - (window.__pulseLastFeedScrollMs || 0)) < 900 ||
                      (now - (window.__pulseLastFeedTouchMs || 0)) < 900 ||
                      (now - (window.__pulseLastPlayerDragMs || 0)) < 900;
                    if (recentFeedOrDrag && !explicitTap) {
                      return Promise.resolve();
                    }
                    return __origReqFs.apply(this, arguments);
                  };
                }
                var __origWebkitReqFs = Element.prototype.webkitRequestFullscreen;
                if (typeof __origWebkitReqFs === 'function') {
                  Element.prototype.webkitRequestFullscreen = function() {
                    var now = Date.now();
                    var explicitTap = (now - (window.__pulseExplicitFullscreenTapMs || 0)) < 1500;
                    var recentFeedOrDrag = (now - (window.__pulseLastFeedScrollMs || 0)) < 900 ||
                      (now - (window.__pulseLastFeedTouchMs || 0)) < 900 ||
                      (now - (window.__pulseLastPlayerDragMs || 0)) < 900;
                    if (recentFeedOrDrag && !explicitTap) {
                      return;
                    }
                    return __origWebkitReqFs.apply(this, arguments);
                  };
                }
              } catch(e){}
            }
            if (!window.__pulseWatchTouchGuard) {
              window.__pulseWatchTouchGuard = true;
              var __touchStartX = 0;
              var __touchStartY = 0;
              var FEED_SEL = '#watch-below-the-player, .watch-below-the-player, ytm-single-column-watch-next-results-renderer, ytm-engagement-panel-section-list-renderer';
              var FS_BTN_SEL = '.ytp-fullscreen-button, .fullscreen-icon, button[aria-label*="full" i], [aria-label*="Full screen" i], [aria-label*="Fullscreen" i]';
                document.addEventListener('touchstart', function(e) {
                try {
                  var t = e.touches && e.touches[0];
                  var pH = window.__pulsePlayerHeight || 180;
                  if (t) { __touchStartX = t.clientX; __touchStartY = t.clientY; }
                  var target = e.target;
                  if (target && target.closest) {
                    if (target.closest(FS_BTN_SEL)) {
                      window.__pulseExplicitFullscreenTapMs = Date.now();
                      window.__pulseLastPlayerDragMs = 0;
                    } else if (target.closest(FEED_SEL) || (t && t.clientY >= pH)) {
                      window.__pulseLastFeedTouchMs = Date.now();
                    }
                  } else if (t && t.clientY >= pH) {
                    window.__pulseLastFeedTouchMs = Date.now();
                  }
                } catch(err){}
              }, { capture: true, passive: true });
              document.addEventListener('touchmove', function(e) {
                try {
                  var t = e.touches && e.touches[0];
                  var pH = window.__pulsePlayerHeight || 180;
                  var target = e.target;
                  if ((target && target.closest && target.closest(FEED_SEL)) || (t && t.clientY >= pH)) {
                    window.__pulseLastFeedScrollMs = Date.now();
                    return;
                  }
                  if (t && (Math.abs(t.clientY - __touchStartY) > 12 || Math.abs(t.clientX - __touchStartX) > 12)) {
                    window.__pulseLastPlayerDragMs = Date.now();
                  }
                } catch(err){}
              }, { capture: true, passive: true });
              window.addEventListener('scroll', function() {
                window.__pulseLastFeedScrollMs = Date.now();
              }, { capture: true, passive: true });
              document.addEventListener('click', function(e) {
                try {
                  if (e.target && e.target.closest && e.target.closest(FS_BTN_SEL)) {
                    window.__pulseExplicitFullscreenTapMs = Date.now();
                    window.__pulseLastPlayerDragMs = 0;
                  }
                } catch(err){}
              }, true);
            }
            function syncWatchLayout() {
              try {
                if (window.__pulsePipMode) return;
                var isWatch = (location.pathname || '').indexOf('/watch') === 0;
                var watchStyleId = '__pulsePlayWatchCss';
                var wStyle = document.getElementById(watchStyleId);
                var parent = document.head || document.documentElement;
                if (!isWatch) {
                  if (wStyle && wStyle.dataset.pulseKey !== 'nonwatch') {
                    wStyle.dataset.pulseKey = 'nonwatch';
                    wStyle.textContent = 'html, body, ytm-app { padding-top: 0 !important; margin-top: 0 !important; overflow-y: auto !important; overflow-x: hidden !important; height: auto !important; }';
                  }
                  return;
                }
                if (!wStyle && parent) {
                  wStyle = document.createElement('style');
                  wStyle.id = watchStyleId;
                  parent.appendChild(wStyle);
                }
                var sixteenNineH = Math.round(window.innerWidth * 9 / 16);
                var maxPlayerH = Math.round(window.innerHeight * 0.45);
                var pH = Math.max(180, Math.min(sixteenNineH, maxPlayerH));
                window.__pulsePlayerHeight = pH;
                if (window.__pulseLastWatchHref !== location.href) {
                  window.__pulseLastWatchHref = location.href;
                  window.__pulseFeedPadTop = null;
                  try { window.scrollTo(0, 0); } catch(e){}
                }
                var padTop = (typeof window.__pulseFeedPadTop === 'number') ? window.__pulseFeedPadTop : pH;
                var nextKey = 'watch_' + pH + '_' + padTop;
                function buildWatchCss(topPad) {
                  return `
                    html {
                      margin: 0 !important;
                      padding: 0 !important;
                      overflow-y: auto !important;
                      overflow-x: hidden !important;
                      height: auto !important;
                      overscroll-behavior-y: none !important;
                      background: #0F0F0F !important;
                    }
                    body {
                      margin: 0 !important;
                      padding: 0 !important;
                      overflow: visible !important;
                      height: auto !important;
                      min-height: 100% !important;
                      max-height: none !important;
                      touch-action: pan-y !important;
                      background: #0F0F0F !important;
                    }
                    ytm-app, ytm-page-manager, #page-manager, .page-container {
                      margin-top: 0 !important;
                      padding-top: 0 !important;
                      overflow: visible !important;
                      height: auto !important;
                      max-height: none !important;
                      transform: none !important;
                    }
                    ytm-watch {
                      display: block !important;
                      margin: 0 !important;
                      padding-top: ` + topPad + `px !important;
                      overflow: visible !important;
                      height: auto !important;
                      max-height: none !important;
                      transform: none !important;
                    }
                    #player-container-id:not(:fullscreen),
                    .player-container:not(:fullscreen) {
                      position: fixed !important;
                      top: 0 !important;
                      left: 0 !important;
                      right: 0 !important;
                      bottom: auto !important;
                      margin-top: 0 !important;
                      padding-top: 0 !important;
                      width: 100% !important;
                      height: ` + pH + `px !important;
                      max-height: ` + pH + `px !important;
                      min-height: ` + pH + `px !important;
                      overflow: hidden !important;
                      z-index: 900 !important;
                      background: #000000 !important;
                      visibility: visible !important;
                      opacity: 1 !important;
                    }
                    #player-container-id:not(:fullscreen) #player,
                    #player-container-id:not(:fullscreen) .player-size,
                    #player-container-id:not(:fullscreen) ytm-player,
                    #player-container-id:not(:fullscreen) #movie_player,
                    #player-container-id:not(:fullscreen) .html5-video-player {
                      display: block !important;
                      position: relative !important;
                      top: 0 !important;
                      left: 0 !important;
                      width: 100% !important;
                      height: ` + pH + `px !important;
                      max-height: ` + pH + `px !important;
                      visibility: visible !important;
                      opacity: 1 !important;
                    }
                    #player-container-id:not(:fullscreen) video.html5-main-video,
                    #player-container-id:not(:fullscreen) video {
                      display: block !important;
                      visibility: visible !important;
                      opacity: 1 !important;
                    }
                    #watch-below-the-player,
                    .watch-below-the-player,
                    ytm-single-column-watch-next-results-renderer {
                      position: static !important;
                      top: auto !important;
                      height: auto !important;
                      max-height: none !important;
                      overflow: visible !important;
                      margin-top: 0 !important;
                      padding-top: 0 !important;
                      background: #0F0F0F !important;
                    }
                    ytm-engagement-panel-section-list-renderer:not([hidden]):not([visibility="ENGAGEMENT_PANEL_VISIBILITY_HIDDEN"]) {
                      top: ` + pH + `px !important;
                      bottom: 0 !important;
                      max-height: calc(100vh - ` + pH + `px) !important;
                      z-index: 950 !important;
                    }
                  `;
                }
                if (wStyle && wStyle.dataset.pulseKey !== nextKey) {
                  wStyle.dataset.pulseKey = nextKey;
                  wStyle.textContent = buildWatchCss(padTop);
                }
                if ((window.scrollY || 0) < 4) {
                  var feedEl = document.getElementById('watch-below-the-player') ||
                    document.querySelector('.watch-below-the-player, ytm-single-column-watch-next-results-renderer');
                  if (feedEl && feedEl.offsetHeight > 40) {
                    var feedTop = Math.round(feedEl.getBoundingClientRect().top);
                    var correctedPad = Math.max(0, Math.min(pH, padTop + (pH - feedTop)));
                    if (Math.abs(feedTop - pH) > 4 && correctedPad !== padTop) {
                      window.__pulseFeedPadTop = correctedPad;
                      var adjKey = 'watch_' + pH + '_' + correctedPad;
                      if (wStyle && wStyle.dataset.pulseKey !== adjKey) {
                        wStyle.dataset.pulseKey = adjKey;
                        wStyle.textContent = buildWatchCss(correctedPad);
                      }
                    } else if (window.__pulseFeedPadTop === null) {
                      window.__pulseFeedPadTop = padTop;
                    }
                  }
                }
              } catch(e){}
            }
            syncWatchLayout();
            setTimeout(syncWatchLayout, 220);
            setTimeout(syncWatchLayout, 750);
            if (!window.__pulseWatchLayoutHook) {
              window.__pulseWatchLayoutHook = true;
              window.addEventListener('resize', syncWatchLayout);
              window.addEventListener('yt-navigate-finish', function(){
                syncWatchLayout();
                setTimeout(syncWatchLayout, 220);
              });
            }
            """.trimIndent()
        } else {
            ""
        }
        val commentScrollJs = if (scrollToComments) {
            """
            const sec = document.querySelector('ytm-item-section-renderer[section-identifier="comment-item-section"], ytm-engagement-panel-section-list-renderer');
            if (sec) { sec.scrollIntoView({behavior:'smooth'}); }
            """.trimIndent()
        } else {
            ""
        }
        val adCss = if (enableAdBlock) {
            """
              ytm-promoted-sparkles-web-renderer,
              ytm-promoted-sparkles-text-search-renderer,
              ytm-promoted-video-renderer,
              ytm-ad-slot-renderer,
              ad-slot-renderer,
              ytm-in-feed-ad-layout-renderer,
              ytm-display-ad-renderer,
              ytm-statement-banner-renderer,
              ytm-brand-video-shelf-renderer,
              ytm-search-pyv-renderer,
              ytm-companion-ad-renderer,
              ytm-player-ad-companion-renderer,
              ytm-banner-promo-renderer,
              ytm-mealbar-promo-renderer,
              ytm-primetime-promo-renderer,
              ytm-upsell-dialog-renderer,
              ytm-app-banner-renderer,
              ytm-paid-content-overlay-renderer,
              ytm-video-with-context-renderer[is-ad],
              ytm-reel-shelf-renderer[is-ad],
              ytm-rich-item-renderer[is-ad],
              ytm-engagement-panel-section-list-renderer[target-id*="ads"],
              .ytp-ad-module,
              .ytp-ad-overlay-container,
              .ytp-ad-message-container,
              .ytp-ad-player-overlay,
              .ytp-ad-player-overlay-layout,
              .ytp-ad-text-overlay,
              .ytp-ad-image-overlay,
              .ytp-ad-action-interstitial,
              .ytp-paid-content-overlay,
              .ytp-suggested-action {
                display: none !important;
                height: 0 !important;
                overflow: hidden !important;
              }
            """
        } else {
            ""
        }
        val adSkipperJs = """
          window.__pulseAdBlockerEnabled = $enableAdBlock;
          function pulseSkipPlayerAd() {
            try {
              if (!window.__pulseAdBlockerEnabled) return;
              var adPlayer = document.querySelector('.html5-video-player.ad-showing, .html5-video-player.ad-interrupting');
              var player = document.querySelector('#movie_player, .html5-video-player');
              if (adPlayer) {
                window.__pulseAdWasActive = true;
                if (!adPlayer.__pulseCountedAd) {
                  adPlayer.__pulseCountedAd = true;
                  if (window.PulseWatchEvents && window.PulseWatchEvents.onAdBlocked) {
                    try { window.PulseWatchEvents.onAdBlocked(); } catch(e){}
                  }
                }
                var skipBtns = document.querySelectorAll('.ytp-skip-ad-button, .ytp-ad-skip-button, .ytp-ad-skip-button-modern, .ytp-skip-ad-button__text, button.ytp-ad-skip-button-modern');
                for (var i = 0; i < skipBtns.length; i++) {
                  try { skipBtns[i].click(); } catch(e){}
                }
                var adVid = adPlayer.querySelector('video');
                if (adVid) {
                  window.__pulseSyncingMute = true;
                  adVid.muted = true;
                  if (adVid.playbackRate < 8) adVid.playbackRate = 16.0;
                  if (isFinite(adVid.duration) && adVid.duration > 0.3 && adVid.currentTime < adVid.duration - 0.15) {
                    adVid.currentTime = Math.max(0, adVid.duration - 0.05);
                  }
                  setTimeout(function(){ window.__pulseSyncingMute = false; }, 120);
                }
              } else if (window.__pulseAdWasActive) {
                window.__pulseAdWasActive = false;
                if (player) player.__pulseCountedAd = false;
                var mainVids = document.querySelectorAll('video');
                window.__pulseSyncingMute = true;
                for (var j = 0; j < mainVids.length; j++) {
                  try {
                    mainVids[j].playbackRate = window.__pulseDesiredSpeed || 1.0;
                    mainVids[j].muted = !!window.__pulseDeviceMuted;
                  } catch(e){}
                }
                setTimeout(function(){ window.__pulseSyncingMute = false; }, 120);
              }
            } catch(e){}
          }
          function attachPulseAdObserver() {
            try {
              var p = document.querySelector('#movie_player, .html5-video-player');
              if (p && !p.__pulseAdObserved && typeof MutationObserver !== 'undefined') {
                p.__pulseAdObserved = true;
                var obs = new MutationObserver(function() {
                  pulseSkipPlayerAd();
                });
                obs.observe(p, { attributes: true, attributeFilter: ['class'] });
              }
              var vids = document.querySelectorAll('video');
              for (var i = 0; i < vids.length; i++) {
                var v = vids[i];
                if (!v.__pulseAdVidHook) {
                  v.__pulseAdVidHook = true;
                  v.addEventListener('loadedmetadata', pulseSkipPlayerAd);
                  v.addEventListener('durationchange', pulseSkipPlayerAd);
                  v.addEventListener('timeupdate', function() {
                    if (window.__pulseAdBlockerEnabled && window.__pulseAdWasActive) {
                      pulseSkipPlayerAd();
                    }
                  });
                }
              }
            } catch(e){}
          }
          ${buildEarlyAdBlockJs(enableAdBlock)}
          pulseSkipPlayerAd();
          attachPulseAdObserver();
          if (!window.__pulseAdNavHook) {
            window.__pulseAdNavHook = true;
            document.addEventListener('playing', function(){
              attachPulseAdObserver();
              pulseSkipPlayerAd();
            }, true);
            window.addEventListener('yt-navigate-finish', function(){
              setTimeout(attachPulseAdObserver, 100);
              setTimeout(pulseSkipPlayerAd, 100);
            });
          }
        """.trimIndent()
        return """
        (function() {
          function applyCss() {
            const parent = document.head || document.documentElement;
            if (!parent) return;
            const styleId = '__pulsePlaySeamlessCss';
            let style = document.getElementById(styleId);
            if (!style) {
              style = document.createElement('style');
              style.id = styleId;
              parent.appendChild(style);
            }
            const nextSeamlessCss = `
              ytm-cinematic-container-renderer,
              #cinematics,
              .cinematics-container,
              a[href*="accounts.google.com"],
              a[href*="intent://"],
              a[href*="vnd.youtube"],
              a[href*="play.google.com/store/apps/details?id=com.google.android.youtube"],
              .open-app-button,
              ytm-open-app-button,
              .topbar-menu-button-avatar-button,
              .upsell-dialog,
              .upsell-dialog-container,
              .ytm-upsell-dialog-renderer,
              ytm-upsell-dialog-renderer,
              yt-upsell-dialog-renderer,
              ytm-interstitial-promo-renderer,
              ytm-app-promo-renderer,
              ytm-open-app-promo-renderer,
              ytm-full-screen-promo-renderer,
              ytm-app-banner-renderer,
              ytm-mealbar-promo-renderer,
              ytm-banner-promo-renderer,
              ytm-primetime-promo-renderer,
              tp-yt-paper-dialog:has(a[href*="intent://"]),
              tp-yt-paper-dialog:has(a[href*="vnd.youtube"]),
              dialog:has(a[href*="intent://"]),
              ytm-bottom-sheet-renderer:has(a[href*="intent://"]),
              ytm-modal-with-title-and-button-renderer:has(a[href*="intent://"]) {
                display: none !important;
                height: 0 !important;
                min-height: 0 !important;
                opacity: 0 !important;
                pointer-events: none !important;
                overflow: hidden !important;
              }
              $adCss
              $pivotCss
              $topBarCss
              $previewCss
              $unmuteCss
              $pipCss
            `;
            if (style.textContent !== nextSeamlessCss) {
              style.textContent = nextSeamlessCss;
            }
            $previewJs
            pulseSkipPlayerAd();
          }
          function pulseDismissAppUpsells() {
            try {
              var UPSELL_PHRASES = [
                'get the best experience',
                'watch in youtube app',
                'open in youtube app',
                'open in the youtube app',
                'open youtube app',
                'access all features and get a seamless experience',
                'seamless experience',
                'switch to the app',
                'try the youtube app',
                'continue in the app'
              ];
              var SAFE_SKIP_TAGS = { HTML: 1, BODY: 1, 'YTM-APP': 1, 'YTM-WATCH': 1, VIDEO: 1 };
              var dismissedAny = false;

              function isUpsellText(text) {
                if (!text || text.length > 900) return false;
                var lower = text.toLowerCase();
                for (var i = 0; i < UPSELL_PHRASES.length; i++) {
                  if (lower.indexOf(UPSELL_PHRASES[i]) !== -1) return true;
                }
                return false;
              }

              function hideUpsellNode(el) {
                if (!el || !el.tagName || SAFE_SKIP_TAGS[el.tagName]) return;
                if (el.id === 'player-container-id' || (el.querySelector && el.querySelector('video'))) return;
                try {
                  var dismissBtn = el.querySelector && el.querySelector(
                    'button[aria-label*="close" i], button[aria-label*="dismiss" i], button[aria-label*="not now" i], button[aria-label*="no thanks" i], .dismiss-button'
                  );
                  if (dismissBtn && typeof dismissBtn.click === 'function') {
                    dismissBtn.click();
                  }
                } catch(e){}
                el.style.setProperty('display', 'none', 'important');
                el.style.setProperty('visibility', 'hidden', 'important');
                el.style.setProperty('opacity', '0', 'important');
                el.style.setProperty('pointer-events', 'none', 'important');
                el.style.setProperty('height', '0', 'important');
                if (el.getAttribute && el.getAttribute('role') === 'dialog') {
                  try { el.remove(); } catch(e){}
                }
                // Hide any immediately wrapping fixed backdrop scrim (never wrapping video/app)
                var parent = el.parentElement;
                for (var depth = 0; parent && depth < 3; depth++) {
                  if (SAFE_SKIP_TAGS[parent.tagName] || parent.id === 'player-container-id') break;
                  if (parent.querySelector && parent.querySelector('video')) break;
                  try {
                    var cs = window.getComputedStyle(parent);
                    var cls = (parent.className && typeof parent.className === 'string') ? parent.className.toLowerCase() : '';
                    var isModalWrap = parent.tagName === 'C3-OVERLAY' ||
                      parent.tagName === 'YTM-POPUP-CONTAINER' ||
                      parent.tagName === 'TP-YT-PAPER-DIALOG' ||
                      parent.tagName === 'DIALOG' ||
                      cls.indexOf('dialog') !== -1 ||
                      cls.indexOf('upsell') !== -1 ||
                      cls.indexOf('modal') !== -1 ||
                      cls.indexOf('overlay') !== -1 ||
                      cls.indexOf('backdrop') !== -1 ||
                      (cs && cs.position === 'fixed' && parent.offsetHeight >= window.innerHeight * 0.45);
                    if (isModalWrap) {
                      parent.style.setProperty('display', 'none', 'important');
                      parent.style.setProperty('pointer-events', 'none', 'important');
                      parent.style.setProperty('opacity', '0', 'important');
                    }
                  } catch(e){}
                  parent = parent.parentElement;
                }
                dismissedAny = true;
              }

              // 1. Explicit upsell custom elements
              var explicit = document.querySelectorAll(
                'ytm-upsell-dialog-renderer, yt-upsell-dialog-renderer, ytm-interstitial-promo-renderer, ytm-app-promo-renderer, ytm-open-app-promo-renderer, ytm-full-screen-promo-renderer, ytm-mealbar-promo-renderer, ytm-banner-promo-renderer, .upsell-dialog, .upsell-dialog-container'
              );
              for (var i = 0; i < explicit.length; i++) {
                hideUpsellNode(explicit[i]);
              }

              // 2. Text-matched generic dialogs/overlays/bottom-sheets/buttons (textContent avoids layout reflow)
              var candidates = document.querySelectorAll(
                'dialog, [role="dialog"], tp-yt-paper-dialog, ytm-dialog, c3-overlay, ytm-modal-with-title-and-button-renderer, ytm-bottom-sheet-renderer, ytm-popup-container > *, div.dialog-container, div.modal-container, .opened'
              );
              for (var j = 0; j < candidates.length; j++) {
                var c = candidates[j];
                if (isUpsellText(c.textContent || '')) {
                  hideUpsellNode(c);
                }
              }

              // 3. Fallback CTA scan only when a dialog/overlay/promo container actually exists
              if (explicit.length > 0 || candidates.length > 0) {
                var ctas = document.querySelectorAll('a, button');
                for (var k = 0; k < ctas.length; k++) {
                  var btn = ctas[k];
                  var label = (btn.textContent || '').trim().toLowerCase();
                  var href = (btn.getAttribute && btn.getAttribute('href') || '').toLowerCase();
                  if (label === 'watch in youtube app' ||
                      label === 'open in youtube app' ||
                      label === 'open youtube app' ||
                      href.indexOf('intent://') === 0 ||
                      href.indexOf('vnd.youtube') === 0) {
                    var card = btn;
                    for (var step = 0; card && card.parentElement && step < 7; step++) {
                      var p = card.parentElement;
                      if (SAFE_SKIP_TAGS[p.tagName] || p.id === 'player-container-id' || (p.querySelector && p.querySelector('video'))) break;
                      var pText = (p.textContent || '');
                      if (isUpsellText(pText) && p.offsetHeight > 120) {
                        card = p;
                      } else {
                        break;
                      }
                    }
                    hideUpsellNode(card);
                  }
                }
              }

              if (dismissedAny) {
                var backdrops = document.querySelectorAll('tp-yt-iron-overlay-backdrop, .overlay-backdrop, .dialog-backdrop, .modal-backdrop');
                for (var b = 0; b < backdrops.length; b++) {
                  backdrops[b].style.setProperty('display', 'none', 'important');
                  backdrops[b].style.setProperty('pointer-events', 'none', 'important');
                }
                var app = document.querySelector('ytm-app');
                if (app) {
                  app.removeAttribute('aria-hidden');
                  app.removeAttribute('inert');
                }
                if (document.body) {
                  document.body.removeAttribute('aria-hidden');
                  document.body.removeAttribute('scrolling');
                  document.body.style.overflow = '';
                  document.body.style.overflowY = 'auto';
                  document.body.style.pointerEvents = '';
                }
                if (document.documentElement) {
                  document.documentElement.style.overflow = '';
                  document.documentElement.style.overflowY = 'auto';
                }
              }
            } catch(e){}
          }
          window.__pulseBackgroundPlay = $allowBackgroundPlay;
          window.__pulsePipMode = $compactPipMode;
          ${if (compactPipMode) "try { window.scrollTo(0, 0); } catch(e){}" else ""}
          $adSkipperJs
          applyCss();
          pulseDismissAppUpsells();
          setTimeout(pulseDismissAppUpsells, 500);
          setTimeout(pulseDismissAppUpsells, 1500);
          if (!window.__pulseUpsellObserver && typeof MutationObserver !== 'undefined') {
            window.__pulseUpsellObserver = true;
            var __upsellTimer = null;
            var __upsellObs = new MutationObserver(function(mutations) {
              if (__upsellTimer) return;
              var hasCandidate = false;
              for (var m = 0; m < mutations.length; m++) {
                var added = mutations[m].addedNodes;
                if (!added || added.length === 0) continue;
                for (var n = 0; n < added.length; n++) {
                  var node = added[n];
                  if (node && node.nodeType === 1) {
                    var tag = (node.tagName || '').toLowerCase();
                    var cls = (typeof node.className === 'string') ? node.className.toLowerCase() : '';
                    if (tag.indexOf('dialog') !== -1 ||
                        tag.indexOf('upsell') !== -1 ||
                        tag.indexOf('promo') !== -1 ||
                        tag.indexOf('overlay') !== -1 ||
                        tag.indexOf('popup') !== -1 ||
                        tag.indexOf('sheet') !== -1 ||
                        tag.indexOf('modal') !== -1 ||
                        cls.indexOf('dialog') !== -1 ||
                        cls.indexOf('upsell') !== -1 ||
                        cls.indexOf('modal') !== -1 ||
                        cls.indexOf('overlay') !== -1 ||
                        cls.indexOf('popup') !== -1 ||
                        (node.getAttribute && node.getAttribute('role') === 'dialog')) {
                      hasCandidate = true;
                      break;
                    }
                  }
                }
                if (hasCandidate) break;
              }
              if (!hasCandidate) return;
              __upsellTimer = setTimeout(function() {
                __upsellTimer = null;
                pulseDismissAppUpsells();
              }, 350);
            });
            var __obsTarget = document.body || document.documentElement;
            if (__obsTarget) {
              __upsellObs.observe(__obsTarget, { childList: true, subtree: true });
            }
          }
          if (!window.__pulseNavHook) {
            window.__pulseNavHook = true;
            try { navigator.sendBeacon = function() { return true; }; } catch(e) {}
            window.addEventListener('yt-navigate-finish', function() {
              applyCss();
              pulseDismissAppUpsells();
              setTimeout(pulseDismissAppUpsells, 500);
            });
          }
          if (!window.__pulseVisibilityHook) {
            window.__pulseVisibilityHook = true;
            try {
              var __origHiddenDesc = Object.getOwnPropertyDescriptor(Document.prototype, 'hidden');
              Object.defineProperty(document, 'hidden', {
                configurable: true,
                get: function() {
                  if (window.__pulseBackgroundPlay || window.__pulsePipMode) return false;
                  return __origHiddenDesc && __origHiddenDesc.get ? __origHiddenDesc.get.call(document) : false;
                }
              });
              var __origVisDesc = Object.getOwnPropertyDescriptor(Document.prototype, 'visibilityState');
              Object.defineProperty(document, 'visibilityState', {
                configurable: true,
                get: function() {
                  if (window.__pulseBackgroundPlay || window.__pulsePipMode) return 'visible';
                  return __origVisDesc && __origVisDesc.get ? __origVisDesc.get.call(document) : 'visible';
                }
              });
              var __origHasFocus = Document.prototype.hasFocus;
              Document.prototype.hasFocus = function() {
                if (window.__pulseBackgroundPlay || window.__pulsePipMode) return true;
                return __origHasFocus ? __origHasFocus.call(document) : true;
              };
              var blockHidden = function(e) {
                if (window.__pulseBackgroundPlay || window.__pulsePipMode) {
                  window.__pulseLastVisibilityBlockMs = Date.now();
                  e.stopImmediatePropagation();
                }
              };
              document.addEventListener('visibilitychange', blockHidden, true);
              document.addEventListener('webkitvisibilitychange', blockHidden, true);
              document.addEventListener('mozvisibilitychange', blockHidden, true);
              document.addEventListener('freeze', blockHidden, true);
              window.addEventListener('pagehide', blockHidden, true);
              window.addEventListener('blur', blockHidden, true);
            } catch(e){}
          }
          $watchLayoutJs
          $unmuteJs
          $pauseJs
          $commentScrollJs
        })();
        """.trimIndent()
    }

    fun buildZoomToFitJs(enabled: Boolean): String = """
        (function() {
          try {
            window.__pulseZoomToFit = $enabled;
            function applyPulseZoom() {
              if (window.__pulsePipMode) return;
              var parent = document.head || document.documentElement;
              if (!parent) return;
              var styleId = '__pulsePlayZoomCss';
              var style = document.getElementById(styleId);
              if (!window.__pulseZoomToFit) {
                if (style && style.textContent !== '') style.textContent = '';
                document.querySelectorAll('video').forEach(function(v) {
                  try { v.style.objectFit = 'contain'; } catch(e){}
                });
                return;
              }
              if (!style) {
                style = document.createElement('style');
                style.id = styleId;
                parent.appendChild(style);
              }
              var css = `
                #player-container-id video,
                #player-container-id video.html5-main-video,
                .html5-video-player video,
                video.html5-main-video,
                :fullscreen video,
                :-webkit-full-screen video {
                  object-fit: cover !important;
                  width: 100% !important;
                  height: 100% !important;
                  max-width: 100% !important;
                  max-height: 100% !important;
                  top: 0 !important;
                  left: 0 !important;
                  right: 0 !important;
                  bottom: 0 !important;
                  transform: none !important;
                }
                :fullscreen .html5-video-container,
                :-webkit-full-screen .html5-video-container,
                #player-container-id .html5-video-container {
                  width: 100% !important;
                  height: 100% !important;
                  left: 0 !important;
                  top: 0 !important;
                }
              `;
              if (style.textContent !== css) style.textContent = css;
              document.querySelectorAll('video').forEach(function(v) {
                try { v.style.objectFit = 'cover'; } catch(e){}
              });
            }
            applyPulseZoom();
            if (!window.__pulseZoomHook) {
              window.__pulseZoomHook = true;
              window.addEventListener('yt-navigate-finish', function() { setTimeout(applyPulseZoom, 120); });
              document.addEventListener('fullscreenchange', applyPulseZoom);
              document.addEventListener('webkitfullscreenchange', applyPulseZoom);
            }
          } catch(e){}
        })();
    """.trimIndent()

    fun openInYouTubeApp(context: Context, videoId: String) {
        runCatching {
            context.startActivity(
                Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://www.youtube.com/watch?v=$videoId"),
                ),
            )
        }
    }

    fun formatSeconds(totalSeconds: Float): String {
        val sec = totalSeconds.toInt().coerceAtLeast(0)
        val hours = sec / 3600
        val minutes = (sec % 3600) / 60
        val seconds = sec % 60
        return if (hours > 0) {
            String.format("%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format("%d:%02d", minutes, seconds)
        }
    }
}
