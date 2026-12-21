package com.ricky.kanbu.ui.browser

import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebResourceRequest

/** A page's video: an HLS playlist, or a plain file. */
class CaughtVideo(val url: String, val headers: Map<String, String>, val hls: Boolean)

/**
 * Catches a web page's video and subtitles as the site's own player requests them. Shared by the in-app browser and
 * the hidden page that gets the next episode ready ([PagePrefetch]). [onVideo] can be called on any thread.
 */
class MediaCatcher(private val onVideo: () -> Unit) {
    @Volatile var video: CaughtVideo? = null
        private set
    private val subs = java.util.concurrent.CopyOnWriteArrayList<WebSubtitle>()

    fun clear() {
        video = null
        subs.clear()
    }

    /** What Kanbu's player needs to play the caught video; null when nothing was caught. */
    fun stream(pageUrl: String, pageTitle: String, userAgent: String): WebStream? {
        val v = video ?: return null
        val headers = v.headers.toMutableMap()
        headers["User-Agent"] = userAgent
        CookieManager.getInstance().getCookie(v.url)?.let { headers["Cookie"] = it }
        return WebStream(v.url, headers, subs.toList(), pageUrl, pageTitle.ifBlank { "Video" }, v.hls)
    }

    private fun offer(caught: CaughtVideo) {
        video = caught
        onVideo()
    }

    /** Called on WebView's network thread for every sub-resource that isn't blocked. */
    fun onRequest(request: WebResourceRequest) {
        val url = request.url
        // Proxied media ("https://proxy/fetch?url=https://cdn/…/master.m3u8") is judged by the address it wraps.
        val path = mediaPath(url) ?: return
        val headers = request.requestHeaders.filterKeys { k ->
            !k.equals("Range", true) && !k.equals("Accept-Encoding", true) && !k.equals("Accept", true)
        }
        when {
            path.endsWith(".m3u8") -> {
                // The first playlist is the master one; the quality playlists it lists come after.
                if (video?.hls != true) offer(CaughtVideo(url.toString(), headers, hls = true))
            }
            path.endsWith(".mp4") || path.endsWith(".webm") || path.endsWith(".mkv") -> {
                if (video == null) offer(CaughtVideo(url.toString(), headers, hls = false))
            }
            path.endsWith(".vtt") || path.endsWith(".srt") || path.endsWith(".ass") -> {
                // Seek-bar thumbnails come as .vtt too.
                if (listOf("thumb", "sprite", "preview", "storyboard").any { it in path }) return
                if (subs.none { it.url == url.toString() }) {
                    subs.add(WebSubtitle(url.toString(), if (subs.isEmpty()) "Site subtitles" else "Site subtitles ${subs.size + 1}"))
                }
            }
        }
    }

    private fun mediaPath(url: Uri): String? {
        val own = url.path?.lowercase() ?: return null
        if (MEDIA_EXT.any { own.endsWith(it) }) return own
        val inner = PROXY_PARAMS.firstNotNullOfOrNull { p -> runCatching { url.getQueryParameter(p) }.getOrNull() }
            ?.let { runCatching { Uri.parse(it).path?.lowercase() }.getOrNull() }
        return inner?.takeIf { p -> MEDIA_EXT.any { p.endsWith(it) } } ?: own
    }

    /** A playlist the page loaded, found by its contents: {"u": playlist URL, "r": the frame it was loaded from}. */
    fun onReport(json: String) {
        val o = runCatching { org.json.JSONObject(json) }.getOrNull() ?: return
        val url = o.optString("u").takeIf { it.startsWith("http") } ?: return
        if (video?.hls == true) return
        val referer = o.optString("r").takeIf { it.startsWith("http") }
        val headers = buildMap {
            referer?.let {
                put("Referer", it)
                Uri.parse(it).let { r -> put("Origin", "${r.scheme}://${r.host}") }
            }
        }
        offer(CaughtVideo(url, headers, hls = true))
    }

    companion object {
        /** How long to wait after a video is found, so the page's subtitles are caught too. */
        const val SUBTITLE_WAIT_MS = 1500L
        private val MEDIA_EXT = listOf(".m3u8", ".mp4", ".webm", ".mkv", ".vtt", ".srt", ".ass")
        private val PROXY_PARAMS = listOf("url", "u", "src", "file")

        /** "episode-12", "/episode/12", "ep-12", "?ep=12" and the like, in an address or a page title. */
        private val EPISODE = Regex("(?i)(?<![a-z])(?:episode|ep)[-_ =/]?(\\d{1,4})(?!\\d)")

        /** "/watch/some-show-154587/12": a bare number after the show's own. */
        private val EPISODE_AFTER_SHOW = Regex("/watch/[^/?#]*-\\d+/(\\d{1,4})/?(?:[?#]|$)")

        fun episodeIn(text: String): Int? =
            (EPISODE_AFTER_SHOW.find(text) ?: EPISODE.find(text))?.groupValues?.get(1)?.toIntOrNull()

        /** Reports HLS playlists by content, whatever their address: fetch and XHR responses starting with #EXTM3U. */
        val MEDIA_HOOK_JS = """
            (function () {
              if (window.__kanbuMedia) return; window.__kanbuMedia = 1;
              function report(u) {
                try { kanbuMedia.postMessage(JSON.stringify({ u: new URL(u, location.href).href, r: location.href })); } catch (e) {}
              }
              function isPlaylist(t) { return typeof t === 'string' && t.slice(0, 7) === '#EXTM3U'; }
              var origFetch = window.fetch;
              if (origFetch) window.fetch = function () {
                return origFetch.apply(this, arguments).then(function (res) {
                  try {
                    var type = (res.headers.get('content-type') || '').toLowerCase();
                    var len = parseInt(res.headers.get('content-length') || '0', 10);
                    // Playlists are small text; skip video segments and images.
                    if (type.indexOf('mpegurl') >= 0) report(res.url);
                    else if (!/video|audio|image|font|mp2t/.test(type) && (!len || len < 300000))
                      res.clone().text().then(function (t) { if (isPlaylist(t)) report(res.url); }).catch(function () {});
                  } catch (e) {}
                  return res;
                });
              };
              var open = XMLHttpRequest.prototype.open;
              XMLHttpRequest.prototype.open = function () {
                this.addEventListener('load', function () {
                  try {
                    if ((this.responseType === '' || this.responseType === 'text') && isPlaylist(this.responseText)) report(this.responseURL);
                  } catch (e) {}
                });
                return open.apply(this, arguments);
              };
            })();
        """.trimIndent()

        /**
         * Some sites sandbox their player iframe to stop its popups, and the players refuse to run sandboxed
         * ("Sandboxed player not allowed"). This browser blocks popups itself, so strip the sandbox and reload the frame.
         */
        val UNSANDBOX_JS = """
            (function () {
              if (window.__kanbuUnsandbox) return;
              window.__kanbuUnsandbox = true;
              function fix(f) {
                if (!f.hasAttribute('sandbox')) return;
                f.removeAttribute('sandbox');
                var src = f.getAttribute('src');
                if (src) { f.setAttribute('src', 'about:blank'); f.setAttribute('src', src); }
              }
              function scan(n) {
                if (n.tagName === 'IFRAME') fix(n);
                if (n.querySelectorAll) n.querySelectorAll('iframe[sandbox]').forEach(fix);
              }
              new MutationObserver(function (ms) {
                ms.forEach(function (m) { if (m.type === 'attributes') fix(m.target); else m.addedNodes.forEach(scan); });
              }).observe(document, { childList: true, subtree: true, attributes: true, attributeFilter: ['sandbox'] });
              if (document.readyState !== 'loading') scan(document);
              else document.addEventListener('DOMContentLoaded', function () { scan(document); });
            })();
        """.trimIndent()
    }
}
