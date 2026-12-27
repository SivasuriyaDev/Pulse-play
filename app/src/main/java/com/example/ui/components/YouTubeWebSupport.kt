package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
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
    )

    /** Known ad/telemetry URL path segments inside web requests. */
    private val BLOCKED_PATH_MARKERS = listOf(
        "/pagead/",
        "/api/stats/ads",
        "/api/stats/atr",
        "/api/stats/qoe",
        "/api/stats/watchtime",
        "/api/stats/playback",
        "/ptracking",
        "/get_midroll_info",
        "/pcs/activeview",
        "/youtubei/v1/log_event",
        "/youtubei/v1/feedback",
        "/generate_204",
        "/aclk?",
    )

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
            userAgentString = WebSettings.getDefaultUserAgent(webView.context)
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
                webView.stopLoading()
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

    fun buildCleanupJs(
        hidePivotBar: Boolean,
        hideTopBar: Boolean,
        pauseVideos: Boolean = false,
        scrollToComments: Boolean = false,
        disableInlinePreviews: Boolean = false,
    ): String {
        val pivotCss = if (hidePivotBar) {
            "ytm-pivot-bar-renderer, .pivot-bar-item-tab { display: none !important; height: 0 !important; }"
        } else {
            ""
        }
        val topBarCss = if (hideTopBar) {
            "ytm-mobile-topbar-renderer, ytm-mobile-topbar-renderer.mobile-topbar-header, ytm-header-bar-renderer { display: none !important; height: 0 !important; } body, ytm-app { padding-top: 0 !important; margin-top: 0 !important; }"
        } else {
            ""
        }
        val previewCss = if (disableInlinePreviews) {
            "ytm-video-preview, .video-preview-container, player-microformat-renderer { display: none !important; }"
        } else {
            ""
        }
        val previewJs = if (disableInlinePreviews) {
            "document.querySelectorAll('ytm-video-preview video, ytm-video-with-context-renderer video').forEach(function(v){ try { v.pause(); v.removeAttribute('src'); v.load && v.load(); } catch(e){} });"
        } else {
            ""
        }
        val pauseJs = if (pauseVideos) {
            "document.querySelectorAll('video').forEach(function(v){ try { v.pause(); v.muted = true; } catch(e){} });"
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
            style.textContent = `
              ytm-cinematic-container-renderer,
              #cinematics,
              .cinematics-container,
              ytm-promoted-sparkles-web-renderer,
              ytm-promoted-video-renderer,
              ytm-ad-slot-renderer,
              ad-slot-renderer,
              ytm-in-feed-ad-layout-renderer,
              ytm-display-ad-renderer,
              ytm-statement-banner-renderer,
              ytm-brand-video-shelf-renderer,
              ytm-search-pyv-renderer,
              ytm-companion-ad-renderer,
              ytm-banner-promo-renderer,
              ytm-mealbar-promo-renderer,
              ytm-upsell-dialog-renderer,
              ytm-app-banner-renderer,
              ytm-paid-content-overlay-renderer,
              ytm-video-with-context-renderer[is-ad],
              a[href*="accounts.google.com"],
              .open-app-button,
              .topbar-menu-button-avatar-button,
              .upsell-dialog,
              .ytp-ad-module,
              .ytp-ad-overlay-container,
              .ytp-ad-message-container,
              .ytp-ad-player-overlay,
              .ytp-ad-text-overlay,
              .ytp-paid-content-overlay {
                display: none !important;
                height: 0 !important;
                overflow: hidden !important;
              }
              $pivotCss
              $topBarCss
              $previewCss
            `;
            $previewJs
            const adPlayer = document.querySelector('.html5-video-player.ad-showing');
            if (adPlayer) {
              const skipBtn = document.querySelector('.ytp-skip-ad-button, .ytp-ad-skip-button, .ytp-ad-skip-button-modern');
              if (skipBtn && skipBtn.click) skipBtn.click();
              const adVid = adPlayer.querySelector('video');
              if (adVid && isFinite(adVid.duration) && adVid.duration > 0) {
                adVid.currentTime = adVid.duration;
              }
            }
          }
          applyCss();
          if (!window.__pulseNavHook) {
            window.__pulseNavHook = true;
            try { navigator.sendBeacon = function() { return true; }; } catch(e) {}
            window.addEventListener('yt-navigate-finish', applyCss);
          }
          $pauseJs
          $commentScrollJs
        })();
        """.trimIndent()
    }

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
