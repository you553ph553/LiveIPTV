package com.example.ui.screens

import android.annotation.SuppressLint
import android.graphics.Color as AndroidColor
import android.os.Message
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.VenolieStreamExtractor
import java.io.ByteArrayInputStream

private const val JS_ISOLATE_AND_PLAY = """
(function() {
  try {
    var styleId = '__live_iptv_fullscreen_style';
    if (!document.getElementById(styleId)) {
      var style = document.createElement('style');
      style.id = styleId;
      style.textContent =
        'html, body { margin:0 !important; padding:0 !important; overflow:hidden !important; background:#000 !important; cursor:none !important; }' +
        '.ad, .ads, .adsbygoogle, [id*="ad-"], [class*="popup"], header, footer, nav, .channel-info-section, .related-channels, .stream-quality, .alt-streams, .page-header { display:none !important; }';
      (document.head || document.documentElement).appendChild(style);
    }
    var target = document.querySelector('video') ||
                 document.querySelector('#PlayerBox') ||
                 document.querySelector('iframe.player-iframe') ||
                 document.querySelector('iframe[src*="easybroadcast"]') ||
                 document.querySelector('.main-player');
    if (target) {
      target.style.setProperty('position', 'fixed', 'important');
      target.style.setProperty('top', '0', 'important');
      target.style.setProperty('left', '0', 'important');
      target.style.setProperty('width', '100vw', 'important');
      target.style.setProperty('height', '100vh', 'important');
      target.style.setProperty('max-width', '100vw', 'important');
      target.style.setProperty('max-height', '100vh', 'important');
      target.style.setProperty('margin', '0', 'important');
      target.style.setProperty('padding', '0', 'important');
      target.style.setProperty('border', 'none', 'important');
      target.style.setProperty('background', '#000', 'important');
      target.style.setProperty('z-index', '2147483647', 'important');
      var kids = Array.prototype.slice.call(document.body ? document.body.children : []);
      kids.forEach(function(el) {
        if (el !== target && !el.contains(target)) {
          el.style.setProperty('display', 'none', 'important');
        }
      });
    }
    var videos = document.querySelectorAll('video');
    for (var i = 0; i < videos.length; i++) {
      var v = videos[i];
      v.style.setProperty('position', 'fixed', 'important');
      v.style.setProperty('top', '0', 'important');
      v.style.setProperty('left', '0', 'important');
      v.style.setProperty('width', '100vw', 'important');
      v.style.setProperty('height', '100vh', 'important');
      v.style.setProperty('object-fit', 'contain', 'important');
      v.style.setProperty('z-index', '2147483647', 'important');
      var p = v.play();
      if (p && p.catch) {
        p.catch(function() {
          v.muted = true;
          v.play().then(function() { v.muted = false; }).catch(function(){});
        });
      }
    }
    var playBtn = document.querySelector('.vjs-big-play-button, [class*="play-button"], button[aria-label*="Play" i]');
    if (playBtn && videos.length === 0) {
      playBtn.click();
    }
  } catch (e) {}
})();
"""

private const val JS_TOGGLE_PLAY_PAUSE = """
(function() {
  var v = document.querySelector('video');
  if (v) {
    if (v.paused) { v.play().catch(function(){}); } else { v.pause(); }
    return true;
  }
  return false;
})();
"""

private const val JS_RESUME_PLAYBACK = """
(function() {
  var v = document.querySelector('video');
  if (v && v.paused) { v.play().catch(function(){}); }
})();
"""

private const val JS_PAUSE_PLAYBACK = """
(function() {
  var videos = document.querySelectorAll('video');
  for (var i = 0; i < videos.length; i++) {
    try { videos[i].pause(); } catch (e) {}
  }
})();
"""

private const val JS_FIND_IFRAME_OR_MEDIA = """
(function() {
  var iframe = document.querySelector('#PlayerBox, iframe[src*="easybroadcast"], iframe.player-iframe');
  if (iframe && iframe.src) return iframe.src;
  var video = document.querySelector('video source, video');
  if (video && (video.currentSrc || video.src)) return video.currentSrc || video.src;
  return '';
})();
"""

private fun emptyAdResponse(): WebResourceResponse =
    WebResourceResponse("text/plain", "UTF-8", ByteArrayInputStream(ByteArray(0)))

/**
 * Full-screen invisible-browser WebView fallback (Method 2).
 * Also blocks pop-ups, ad scripts/domains, and redirects outside allowed hosts.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun VenolieWebViewFallback(
    url: String,
    onWebViewRef: (WebView?) -> Unit,
    onError: (String) -> Unit,
    onKeyEvent: (KeyEvent) -> Boolean,
    modifier: Modifier = Modifier
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var customView by remember { mutableStateOf<View?>(null) }
    var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }
    var fullscreenContainer by remember { mutableStateOf<FrameLayout?>(null) }

    DisposableEffect(lifecycleOwner, webViewRef) {
        val observer = LifecycleEventObserver { _, event ->
            val wv = webViewRef ?: return@LifecycleEventObserver
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    wv.onResume()
                    wv.resumeTimers()
                    if (!com.example.player.PlayerHolder.isOtherAudioPlaying(wv.context)) {
                        wv.evaluateJavascript(JS_RESUME_PLAYBACK, null)
                        wv.evaluateJavascript(JS_ISOLATE_AND_PLAY, null)
                    }
                }
                Lifecycle.Event.ON_PAUSE,
                Lifecycle.Event.ON_STOP -> {
                    wv.evaluateJavascript(JS_PAUSE_PLAYBACK, null)
                    wv.onPause()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            onWebViewRef(null)
            runCatching { customViewCallback?.onCustomViewHidden() }
            webViewRef?.apply {
                stopLoading()
                loadUrl("about:blank")
                removeAllViews()
                destroy()
            }
            webViewRef = null
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                val container = FrameLayout(ctx).apply {
                    setBackgroundColor(AndroidColor.BLACK)
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }
                val wv = object : WebView(ctx) {
                    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                        if (onKeyEvent(event)) return true
                        return super.dispatchKeyEvent(event)
                    }
                }.apply {
                    layoutParams = FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT
                    )
                    setBackgroundColor(AndroidColor.BLACK)
                    setLayerType(View.LAYER_TYPE_HARDWARE, null)
                    isFocusable = true
                    isFocusableInTouchMode = true
                    isHorizontalScrollBarEnabled = false
                    isVerticalScrollBarEnabled = false

                    settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        mediaPlaybackRequiresUserGesture = false
                        mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                        userAgentString = VenolieStreamExtractor.BROWSER_USER_AGENT
                        setSupportMultipleWindows(false)
                        javaScriptCanOpenWindowsAutomatically = false
                        allowFileAccess = false
                        allowContentAccess = false
                        loadWithOverviewMode = true
                        useWideViewPort = true
                        cacheMode = WebSettings.LOAD_DEFAULT
                    }

                    webChromeClient = object : WebChromeClient() {
                        override fun onCreateWindow(
                            view: WebView?,
                            isDialog: Boolean,
                            isUserGesture: Boolean,
                            resultMsg: Message?
                        ): Boolean = false

                        override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                            if (view == null) return
                            if (customView != null) {
                                callback?.onCustomViewHidden()
                                return
                            }
                            customView = view
                            customViewCallback = callback
                            visibility = View.GONE
                            container.addView(
                                view,
                                FrameLayout.LayoutParams(
                                    FrameLayout.LayoutParams.MATCH_PARENT,
                                    FrameLayout.LayoutParams.MATCH_PARENT
                                )
                            )
                            fullscreenContainer = container
                        }

                        override fun onHideCustomView() {
                            val cv = customView ?: return
                            fullscreenContainer?.removeView(cv)
                            customView = null
                            customViewCallback?.onCustomViewHidden()
                            customViewCallback = null
                            visibility = View.VISIBLE
                        }
                    }

                    webViewClient = object : WebViewClient() {
                        override fun shouldInterceptRequest(
                            view: WebView?,
                            request: WebResourceRequest?
                        ): WebResourceResponse? {
                            val reqUrl = request?.url?.toString().orEmpty()
                            if (VenolieStreamExtractor.isAdUrl(reqUrl)) {
                                VenolieStreamExtractor.logD("[WEBVIEW] Blocked ad request: $reqUrl")
                                return emptyAdResponse()
                            }
                            return super.shouldInterceptRequest(view, request)
                        }

                        override fun shouldOverrideUrlLoading(
                            view: WebView?,
                            request: WebResourceRequest?
                        ): Boolean {
                            val reqUrl = request?.url?.toString().orEmpty()
                            if (!VenolieStreamExtractor.isSafeHttpUrl(reqUrl)) {
                                return true
                            }
                            if (VenolieStreamExtractor.isAdUrl(reqUrl) ||
                                !VenolieStreamExtractor.isAllowedPlayerHost(reqUrl)
                            ) {
                                VenolieStreamExtractor.logD("[WEBVIEW] Blocked redirect outside allowlist: $reqUrl")
                                return true
                            }
                            return false
                        }

                        override fun onPageFinished(view: WebView?, finishedUrl: String?) {
                            super.onPageFinished(view, finishedUrl)
                            VenolieStreamExtractor.logI("[WEBVIEW] Page finished: $finishedUrl")
                            view?.evaluateJavascript(JS_ISOLATE_AND_PLAY, null)
                            view?.postDelayed({ view.evaluateJavascript(JS_ISOLATE_AND_PLAY, null) }, 1200L)
                            view?.postDelayed({ view.evaluateJavascript(JS_ISOLATE_AND_PLAY, null) }, 3000L)
                        }

                        override fun onReceivedError(
                            view: WebView?,
                            request: WebResourceRequest?,
                            error: WebResourceError?
                        ) {
                            if (request?.isForMainFrame == true) {
                                onError(error?.description?.toString() ?: "Erreur de chargement WebView")
                            }
                        }
                    }
                }

                container.addView(wv)
                webViewRef = wv
                onWebViewRef(wv)
                wv.requestFocus()
                if (VenolieStreamExtractor.isSafeHttpUrl(url)) {
                    wv.loadUrl(url)
                }
                container
            },
            update = { _ ->
                val wv = webViewRef
                if (wv != null &&
                    VenolieStreamExtractor.isSafeHttpUrl(url) &&
                    wv.url != url &&
                    wv.originalUrl != url
                ) {
                    wv.loadUrl(url)
                }
            }
        )
    }
}

fun toggleWebViewPlayPause(webView: WebView?) {
    webView?.evaluateJavascript(JS_TOGGLE_PLAY_PAUSE, null)
}

/**
 * Completely hidden 1x1 WebView used solely during extraction when HTTP hits
 * an anti-bot JS challenge (e.g., Imunify360/wsidchk on venolie.com).
 * Immediately reports any discovered EasyBroadcast iframe or .m3u8/.mpd URL.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun HiddenVenolieExtractorProbe(
    pageUrl: String,
    onDiscovered: (String) -> Unit
) {
    var reported by remember(pageUrl) { mutableStateOf(false) }
    var probeWebView by remember { mutableStateOf<WebView?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            probeWebView?.apply {
                stopLoading()
                loadUrl("about:blank")
                removeAllViews()
                destroy()
            }
            probeWebView = null
        }
    }

    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
            WebView(ctx).apply {
                alpha = 0f
                isFocusable = false
                isClickable = false
                settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    mediaPlaybackRequiresUserGesture = true
                    mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                    userAgentString = VenolieStreamExtractor.BROWSER_USER_AGENT
                    setSupportMultipleWindows(false)
                    javaScriptCanOpenWindowsAutomatically = false
                    allowFileAccess = false
                    allowContentAccess = false
                }
                webChromeClient = object : WebChromeClient() {
                    override fun onCreateWindow(
                        view: WebView?,
                        isDialog: Boolean,
                        isUserGesture: Boolean,
                        resultMsg: Message?
                    ): Boolean = false
                }
                webViewClient = object : WebViewClient() {
                    override fun shouldInterceptRequest(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): WebResourceResponse? {
                        val reqUrl = request?.url?.toString().orEmpty()
                        if (VenolieStreamExtractor.isAdUrl(reqUrl)) {
                            return emptyAdResponse()
                        }
                        if (!reported &&
                            (VenolieStreamExtractor.extractEasyBroadcastStreamId(reqUrl) != null ||
                                reqUrl.substringBefore('?').endsWith(".m3u8", ignoreCase = true) ||
                                reqUrl.substringBefore('?').endsWith(".mpd", ignoreCase = true))
                        ) {
                            reported = true
                            post { onDiscovered(reqUrl) }
                        }
                        return super.shouldInterceptRequest(view, request)
                    }

                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): Boolean {
                        val reqUrl = request?.url?.toString().orEmpty()
                        return !VenolieStreamExtractor.isSafeHttpUrl(reqUrl) ||
                            VenolieStreamExtractor.isAdUrl(reqUrl) ||
                            !VenolieStreamExtractor.isAllowedPlayerHost(reqUrl)
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        if (reported) return
                        view?.evaluateJavascript(JS_FIND_IFRAME_OR_MEDIA) { raw ->
                            if (reported) return@evaluateJavascript
                            val candidate = raw?.trim()?.trim('"')?.replace("\\/", "/").orEmpty()
                            if (VenolieStreamExtractor.isSafeHttpUrl(candidate) &&
                                !VenolieStreamExtractor.isAdUrl(candidate)
                            ) {
                                reported = true
                                onDiscovered(candidate)
                            }
                        }
                    }
                }
                probeWebView = this
                if (VenolieStreamExtractor.isSafeHttpUrl(pageUrl)) {
                    VenolieStreamExtractor.logI("[PROBE] Starting invisible WebView probe on $pageUrl")
                    loadUrl(pageUrl)
                }
            }
        }
    )
}
