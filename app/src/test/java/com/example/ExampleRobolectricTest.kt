package com.example

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.ui.components.YouTubeWebSupport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertTrue("Expected non-blank app_name", appName.isNotBlank())
  }

  @Test
  fun `ad blocker blocks player ad breaks and ad hosts while allowing playback health`() {
    YouTubeWebSupport.adBlockerEnabled = true

    assertTrue(
      YouTubeWebSupport.shouldBlockRequest(
        Uri.parse("https://m.youtube.com/youtubei/v1/player/ad_break?prettyPrint=false"),
      ),
    )
    assertTrue(
      YouTubeWebSupport.shouldBlockRequest(
        Uri.parse("https://m.youtube.com/get_midroll_info?v=abc123"),
      ),
    )
    assertTrue(
      YouTubeWebSupport.shouldBlockRequest(
        Uri.parse("https://googleads.g.doubleclick.net/pagead/id"),
      ),
    )
    assertTrue(
      YouTubeWebSupport.shouldBlockRequest(
        Uri.parse("https://z.moatads.com/yt/viewability"),
      ),
    )
    assertTrue(
      YouTubeWebSupport.shouldBlockRequest(
        Uri.parse("https://m.youtube.com/watch?v=abc123&adformat=15_2_1"),
      ),
    )

    // Playback ABR & watchtime telemetry must stay unblocked to avoid buffering/auto-stop
    assertFalse(
      YouTubeWebSupport.shouldBlockRequest(
        Uri.parse("https://m.youtube.com/api/stats/qoe?v=abc123"),
      ),
    )
    assertFalse(
      YouTubeWebSupport.shouldBlockRequest(
        Uri.parse("https://m.youtube.com/api/stats/playback?v=abc123"),
      ),
    )
    assertFalse(
      YouTubeWebSupport.shouldBlockRequest(
        Uri.parse("https://rr1---sn-abc.googlevideo.com/videoplayback?itag=18"),
      ),
    )
  }

  @Test
  fun `emptyAdResponse returns 204 with CORS allow-origin`() {
    val resp = YouTubeWebSupport.emptyAdResponse()
    assertEquals(204, resp.statusCode)
    assertEquals("*", resp.responseHeaders["Access-Control-Allow-Origin"])
  }

  @Test
  fun `cleanup and early ad block js include player ad skipper without hiding player-size`() {
    val earlyJs = YouTubeWebSupport.buildEarlyAdBlockJs(enabled = true)
    assertTrue(earlyJs.contains("adPlacements"))
    assertTrue(earlyJs.contains("ytInitialPlayerResponse"))
    assertTrue(earlyJs.contains("/youtubei/v1/player/ad_break"))

    val cleanupJs = YouTubeWebSupport.buildCleanupJs(
      hidePivotBar = true,
      hideTopBar = true,
      enableAdBlock = true,
    )
    assertTrue(cleanupJs.contains("pulseSkipPlayerAd"))
    assertTrue(cleanupJs.contains("attachPulseAdObserver"))
    assertFalse("Must never hide .player-size", cleanupJs.contains(".player-size, #player-size"))

    val disabledJs = YouTubeWebSupport.buildCleanupJs(
      hidePivotBar = true,
      hideTopBar = true,
      enableAdBlock = false,
    )
    assertTrue(disabledJs.contains("window.__pulseAdBlockerEnabled = false;"))
  }

  @Test
  fun `compact pip css fades controls without reflowing video geometry`() {
    val pipJs = YouTubeWebSupport.buildCleanupJs(
      hidePivotBar = true,
      hideTopBar = true,
      disableInlinePreviews = true,
      compactPipMode = true,
      allowBackgroundPlay = true,
    )
    assertTrue(pipJs.contains("#player-control-overlay"))
    assertTrue(pipJs.contains("opacity: 0 !important;"))
    assertTrue(pipJs.contains("pointer-events: none !important;"))
    assertTrue(pipJs.contains("window.__pulseBackgroundPlay = true;"))
    assertTrue(pipJs.contains("window.__pulsePipMode = true;"))
    assertTrue(pipJs.contains("window.scrollTo(0, 0)"))
    assertTrue(pipJs.contains("Document.prototype.hasFocus"))
    assertTrue(pipJs.contains("addEventListener('blur'"))
    assertTrue(pipJs.contains("addEventListener('freeze'"))
    assertFalse(pipJs.contains("width: 100vw !important;"))
    assertFalse(pipJs.contains("ytm-video-with-context-renderer video"))

    val watchJs = YouTubeWebSupport.buildCleanupJs(
      hidePivotBar = true,
      hideTopBar = true,
      compactPipMode = false,
      allowBackgroundPlay = true,
    )
    assertTrue(watchJs.contains("if (window.__pulsePipMode) return;"))
  }

  @Test
  fun `buildZoomToFitJs toggles object-fit between cover and contain`() {
    val fillJs = YouTubeWebSupport.buildZoomToFitJs(enabled = true)
    assertTrue(fillJs.contains("if (window.__pulsePipMode) return;"))
    assertTrue(fillJs.contains("window.__pulseZoomToFit = true;"))
    assertTrue(fillJs.contains("__pulsePlayZoomCss"))
    assertTrue(fillJs.contains("object-fit: cover !important;"))
    assertTrue(fillJs.contains("objectFit = 'cover'"))
    assertTrue(fillJs.contains("fullscreenchange"))

    val fitJs = YouTubeWebSupport.buildZoomToFitJs(enabled = false)
    assertTrue(fitJs.contains("window.__pulseZoomToFit = false;"))
    assertTrue(fitJs.contains("__pulsePlayZoomCss"))
    assertTrue(fitJs.contains("objectFit = 'contain'"))
  }

  @Test
  fun `cleanup js always blocks and dismisses youtube app upsell popups`() {
    val js = YouTubeWebSupport.buildCleanupJs(
      hidePivotBar = true,
      hideTopBar = true,
      enableAdBlock = false,
    )
    assertTrue(js.contains("pulseDismissAppUpsells"))
    assertTrue(js.contains("get the best experience"))
    assertTrue(js.contains("watch in youtube app"))
    assertTrue(js.contains("ytm-upsell-dialog-renderer"))
    assertTrue(js.contains("tp-yt-iron-overlay-backdrop"))
    assertTrue(js.contains("__pulseUpsellObserver"))
  }

  @Test
  fun `extractChannelAvatarFromBrowseJson parses metadata, c4Tabbed, and pageHeader avatars`() {
    val client = com.example.data.remote.YouTubeInnerTubeClient(okhttp3.OkHttpClient())

    val metadataJson = org.json.JSONObject(
      """
      {
        "metadata": {
          "channelMetadataRenderer": {
            "avatar": {
              "thumbnails": [
                { "url": "//yt3.ggpht.com/small=s48", "width": 48 },
                { "url": "//yt3.ggpht.com/large=s176", "width": 176 }
              ]
            }
          }
        }
      }
      """.trimIndent(),
    )
    assertEquals(
      "https://yt3.ggpht.com/large=s176",
      client.extractChannelAvatarFromBrowseJson(metadataJson),
    )

    val tabbedJson = org.json.JSONObject(
      """
      {
        "header": {
          "c4TabbedHeaderRenderer": {
            "avatar": {
              "thumbnails": [
                { "url": "https://yt3.ggpht.com/tabbed=s88", "width": 88 }
              ]
            }
          }
        }
      }
      """.trimIndent(),
    )
    assertEquals(
      "https://yt3.ggpht.com/tabbed=s88",
      client.extractChannelAvatarFromBrowseJson(tabbedJson),
    )

    val pageHeaderJson = org.json.JSONObject(
      """
      {
        "header": {
          "pageHeaderRenderer": {
            "content": {
              "pageHeaderViewModel": {
                "image": {
                  "decoratedAvatarViewModel": {
                    "avatar": {
                      "avatarViewModel": {
                        "image": {
                          "sources": [
                            { "url": "//yt3.ggpht.com/ph-small=s72" },
                            { "url": "//yt3.ggpht.com/ph-large=s160" }
                          ]
                        }
                      }
                    }
                  }
                }
              }
            }
          }
        }
      }
      """.trimIndent(),
    )
    assertEquals(
      "https://yt3.ggpht.com/ph-large=s160",
      client.extractChannelAvatarFromBrowseJson(pageHeaderJson),
    )
  }

  @Test
  fun `early ad block skips heavy next endpoint and strips encoding headers on rewritten player json`() {
    val earlyJs = YouTubeWebSupport.buildEarlyAdBlockJs(enabled = true)
    assertFalse("Must not intercept multi-MB /youtubei/v1/next payload", earlyJs.contains("/youtubei/v1/next"))
    assertTrue(earlyJs.contains("cleanHeaders.delete('content-encoding')"))
    assertTrue(earlyJs.contains("cleanHeaders.delete('content-length')"))
    assertTrue(earlyJs.contains("if (!stripAdProps(data)) return resp;"))
  }

  @Test
  fun `cleanup js avoids innerText reflow thrashing and records visibility block timestamp`() {
    val cleanupJs = YouTubeWebSupport.buildCleanupJs(
      hidePivotBar = true,
      hideTopBar = true,
      allowBackgroundPlay = true,
    )
    assertFalse("Must use textContent instead of reflow-forcing innerText", cleanupJs.contains(".innerText"))
    assertTrue(cleanupJs.contains("window.__pulseLastVisibilityBlockMs = Date.now();"))
    assertTrue(cleanupJs.contains("if (!hasCandidate) return;"))

    val pauseJs = YouTubeWebSupport.buildCleanupJs(
      hidePivotBar = true,
      hideTopBar = true,
      pauseVideos = true,
    )
    assertTrue(pauseJs.contains("document.querySelectorAll('video,audio')"))
    assertTrue(pauseJs.contains("clearTimeout(window.__pulsePipResumeTimer)"))
  }
}


