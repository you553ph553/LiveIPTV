package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.SnrtChannels
import com.example.data.VenolieStreamExtractor
import com.example.data.VenolieStreamExtractor.ExtractedStream
import com.example.data.VenolieStreamExtractor.HttpExtractionResult
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class VenolieChannelItem(
    val id: String,
    val name: String,
    val pageUrl: String?,
    val easyBroadcastId: String,
    val fallbackWebViewUrl: String
)

sealed interface VenoliePlayerUiState {
    data class Loading(
        val statusText: String,
        val channelName: String,
        val hiddenProbeUrl: String? = null
    ) : VenoliePlayerUiState

    data class NativeReady(
        val stream: ExtractedStream,
        val channelName: String,
        val channelIndex: Int,
        val totalChannels: Int,
        val resizeModeFit: Boolean,
        val sourceNote: String? = null
    ) : VenoliePlayerUiState

    data class WebViewFallback(
        val targetUrl: String,
        val channelName: String,
        val channelIndex: Int,
        val totalChannels: Int,
        val reason: String
    ) : VenoliePlayerUiState

    data class Error(
        val message: String,
        val channelName: String,
        val canTryWebView: Boolean
    ) : VenoliePlayerUiState
}

class VenoliePlayerViewModel : ViewModel() {

    val channels: List<VenolieChannelItem> = buildList {
        add(
            VenolieChannelItem(
                id = "venolie_al_aoula",
                name = "Al Aoula (Venolie)",
                pageUrl = VenolieStreamExtractor.PAGE_URL_HTTP,
                easyBroadcastId = VenolieStreamExtractor.DEFAULT_STREAM_ID,
                fallbackWebViewUrl = VenolieStreamExtractor.DEFAULT_IFRAME_URL
            )
        )
        SnrtChannels.DEFAULT_CHANNELS
            .filter { !it.optional && it.streamId != VenolieStreamExtractor.DEFAULT_STREAM_ID }
            .forEach { ch ->
                add(
                    VenolieChannelItem(
                        id = ch.id,
                        name = ch.name,
                        pageUrl = null,
                        easyBroadcastId = ch.streamId,
                        fallbackWebViewUrl = "https://snrt.player.easybroadcast.io/events/${ch.streamId}"
                    )
                )
            }
    }

    private val _uiState = MutableStateFlow<VenoliePlayerUiState>(
        VenoliePlayerUiState.Loading(
            statusText = "Analyse du flux en cours…",
            channelName = channels.first().name
        )
    )
    val uiState: StateFlow<VenoliePlayerUiState> = _uiState.asStateFlow()

    private val _resizeModeFit = MutableStateFlow(true)
    val resizeModeFit: StateFlow<Boolean> = _resizeModeFit.asStateFlow()

    private val _currentIndex = MutableStateFlow(0)
    val currentIndex: StateFlow<Int> = _currentIndex.asStateFlow()

    private var activeJob: Job? = null
    private var probeTimeoutJob: Job? = null
    private var hasRetriedOnHttpError = false
    private var triedWebViewFallback = false
    private var started = false

    fun startIfNeeded() {
        if (!started) {
            started = true
            loadChannel(index = 0, forceRefresh = true, resetRetryFlags = true)
        }
    }

    fun retry() {
        loadChannel(index = _currentIndex.value, forceRefresh = true, resetRetryFlags = true)
    }

    fun zapNext() {
        if (channels.size <= 1) return
        val next = (_currentIndex.value + 1) % channels.size
        loadChannel(index = next, forceRefresh = true, resetRetryFlags = true)
    }

    fun zapPrevious() {
        if (channels.size <= 1) return
        val prev = if (_currentIndex.value - 1 < 0) channels.lastIndex else _currentIndex.value - 1
        loadChannel(index = prev, forceRefresh = true, resetRetryFlags = true)
    }

    fun toggleResizeMode() {
        val nextFit = !_resizeModeFit.value
        _resizeModeFit.value = nextFit
        val current = _uiState.value
        if (current is VenoliePlayerUiState.NativeReady) {
            _uiState.value = current.copy(resizeModeFit = nextFit)
        }
    }

    fun switchToWebViewFallback(reason: String = "Mode WebView activé") {
        cancelJobs()
        val ch = channels[_currentIndex.value]
        triedWebViewFallback = true
        VenolieStreamExtractor.logI("[FALLBACK] Switching to invisible WebView for ${ch.name}: ${ch.fallbackWebViewUrl} ($reason)")
        _uiState.value = VenoliePlayerUiState.WebViewFallback(
            targetUrl = ch.fallbackWebViewUrl,
            channelName = ch.name,
            channelIndex = _currentIndex.value,
            totalChannels = channels.size,
            reason = reason
        )
    }

    fun switchBackToNative() {
        loadChannel(index = _currentIndex.value, forceRefresh = true, resetRetryFlags = true)
    }

    fun onProbeUrlDiscovered(url: String) {
        if (_uiState.value !is VenoliePlayerUiState.Loading) return
        val ch = channels[_currentIndex.value]
        VenolieStreamExtractor.logI("[PROBE] Hidden WebView discovered stream/iframe URL: $url")
        cancelJobs()
        activeJob = viewModelScope.launch {
            _uiState.value = VenoliePlayerUiState.Loading(
                statusText = "Jeton d'accès en cours de récupération…",
                channelName = ch.name
            )
            val resolved = VenolieStreamExtractor.resolveToNativeStream(
                discoveredUrl = url,
                channelName = ch.name,
                sourcePageUrl = VenolieStreamExtractor.PAGE_URL_HTTPS,
                forceRefreshToken = true
            )
            resolved.onSuccess { stream ->
                _uiState.value = VenoliePlayerUiState.NativeReady(
                    stream = stream,
                    channelName = ch.name,
                    channelIndex = _currentIndex.value,
                    totalChannels = channels.size,
                    resizeModeFit = _resizeModeFit.value,
                    sourceNote = "Extrait depuis venolie.com"
                )
            }.onFailure { err ->
                VenolieStreamExtractor.logE("[PROBE] Failed to resolve discovered URL: ${err.message}")
                fallbackToDirectOrWebView(ch, "Résolution du jeton impossible (${err.message})")
            }
        }
    }

    fun onNativePlaybackHttpError(httpCode: Int, detail: String?) {
        val ch = channels[_currentIndex.value]
        VenolieStreamExtractor.logW("[PLAYER] HTTP $httpCode on ${ch.name}: $detail")

        if ((httpCode == 403 || httpCode == 404 || httpCode == 410) && !hasRetriedOnHttpError) {
            hasRetriedOnHttpError = true
            VenolieStreamExtractor.logI("[PLAYER] Retrying full extraction once after HTTP $httpCode")
            SnrtChannels.invalidateToken(SnrtChannels.buildStreamUrl(ch.easyBroadcastId))
            loadChannel(index = _currentIndex.value, forceRefresh = true, resetRetryFlags = false)
            return
        }

        if (!triedWebViewFallback) {
            switchToWebViewFallback("Bascule WebView après erreur HTTP $httpCode")
        } else {
            _uiState.value = VenoliePlayerUiState.Error(
                message = "Flux indisponible, réessayer (HTTP $httpCode)",
                channelName = ch.name,
                canTryWebView = false
            )
        }
    }

    fun onNativePlaybackError(detail: String?) {
        val ch = channels[_currentIndex.value]
        VenolieStreamExtractor.logE("[PLAYER] Playback error on ${ch.name}: $detail")
        if (!hasRetriedOnHttpError) {
            hasRetriedOnHttpError = true
            loadChannel(index = _currentIndex.value, forceRefresh = true, resetRetryFlags = false)
        } else if (!triedWebViewFallback) {
            switchToWebViewFallback("Bascule WebView suite à une erreur de lecture")
        } else {
            _uiState.value = VenoliePlayerUiState.Error(
                message = "Flux indisponible, réessayer",
                channelName = ch.name,
                canTryWebView = false
            )
        }
    }

    fun onWebViewError(reason: String) {
        val ch = channels[_currentIndex.value]
        VenolieStreamExtractor.logE("[WEBVIEW] Error on ${ch.name}: $reason")
        _uiState.value = VenoliePlayerUiState.Error(
            message = "Flux indisponible, réessayer",
            channelName = ch.name,
            canTryWebView = true
        )
    }

    private fun loadChannel(index: Int, forceRefresh: Boolean, resetRetryFlags: Boolean) {
        cancelJobs()
        _currentIndex.value = index.coerceIn(0, channels.lastIndex)
        if (resetRetryFlags) {
            hasRetriedOnHttpError = false
            triedWebViewFallback = false
        }
        val ch = channels[_currentIndex.value]

        _uiState.value = VenoliePlayerUiState.Loading(
            statusText = if (ch.pageUrl != null) "Extraction du flux Al Aoula…" else "Connexion au direct ${ch.name}…",
            channelName = ch.name
        )

        activeJob = viewModelScope.launch {
            if (ch.pageUrl == null) {
                val res = VenolieStreamExtractor.resolveEasyBroadcastById(
                    streamId = ch.easyBroadcastId,
                    channelName = ch.name,
                    forceRefresh = forceRefresh
                )
                res.onSuccess { stream ->
                    _uiState.value = VenoliePlayerUiState.NativeReady(
                        stream = stream,
                        channelName = ch.name,
                        channelIndex = _currentIndex.value,
                        totalChannels = channels.size,
                        resizeModeFit = _resizeModeFit.value
                    )
                }.onFailure { err ->
                    VenolieStreamExtractor.logE("[RESOLVE] Direct SNRT failed for ${ch.name}: ${err.message}")
                    if (!triedWebViewFallback) {
                        switchToWebViewFallback("Lecteur WebView de secours")
                    } else {
                        _uiState.value = VenoliePlayerUiState.Error(
                            message = "Flux indisponible, réessayer",
                            channelName = ch.name,
                            canTryWebView = true
                        )
                    }
                }
                return@launch
            }

            // Step 1: HTTP extraction trying both https:// and http://
            when (val extracted = VenolieStreamExtractor.extractViaHttp(ch.pageUrl)) {
                is HttpExtractionResult.FoundDirectStream -> {
                    resolveAndPublish(
                        url = extracted.streamUrl,
                        ch = ch,
                        sourcePageUrl = extracted.finalPageUrl,
                        playerLibrary = extracted.playerLibrary,
                        refererHint = extracted.referer,
                        sourceNote = "Extrait directement (${extracted.playerLibrary})"
                    )
                }

                is HttpExtractionResult.FoundIframe -> {
                    resolveAndPublish(
                        url = extracted.iframeUrl,
                        ch = ch,
                        sourcePageUrl = extracted.finalPageUrl,
                        playerLibrary = extracted.playerLibrary,
                        refererHint = null,
                        sourceNote = "Extrait depuis iframe (${extracted.playerLibrary})"
                    )
                }

                is HttpExtractionResult.ChallengeDetected -> {
                    // Launch invisible WebView probe to solve the JS challenge and grab the real iframe/m3u8
                    _uiState.value = VenoliePlayerUiState.Loading(
                        statusText = "Vérification de la page source…",
                        channelName = ch.name,
                        hiddenProbeUrl = extracted.finalPageUrl
                    )
                    probeTimeoutJob = viewModelScope.launch {
                        delay(10_000L)
                        if (_uiState.value is VenoliePlayerUiState.Loading) {
                            VenolieStreamExtractor.logW(
                                "[PROBE] Hidden probe timed out after 10s — falling back to verified EasyBroadcast iframe"
                            )
                            fallbackToDirectOrWebView(ch, "Source directe EasyBroadcast (après défi JS)")
                        }
                    }
                }

                is HttpExtractionResult.Failed -> {
                    VenolieStreamExtractor.logW("[EXTRACT] HTTP failed (${extracted.reason}) — using verified EasyBroadcast source")
                    fallbackToDirectOrWebView(ch, "Source directe EasyBroadcast")
                }
            }
        }
    }

    private suspend fun resolveAndPublish(
        url: String,
        ch: VenolieChannelItem,
        sourcePageUrl: String,
        playerLibrary: String,
        refererHint: String?,
        sourceNote: String
    ) {
        val result = VenolieStreamExtractor.resolveToNativeStream(
            discoveredUrl = url,
            channelName = ch.name,
            sourcePageUrl = sourcePageUrl,
            playerLibrary = playerLibrary,
            refererHint = refererHint,
            forceRefreshToken = true
        )
        result.onSuccess { stream ->
            _uiState.value = VenoliePlayerUiState.NativeReady(
                stream = stream,
                channelName = ch.name,
                channelIndex = _currentIndex.value,
                totalChannels = channels.size,
                resizeModeFit = _resizeModeFit.value,
                sourceNote = sourceNote
            )
        }.onFailure { err ->
            VenolieStreamExtractor.logE("[RESOLVE] Failed: ${err.message}")
            fallbackToDirectOrWebView(ch, "Impossible de résoudre le flux (${err.message})")
        }
    }

    private suspend fun fallbackToDirectOrWebView(ch: VenolieChannelItem, note: String) {
        val directResult = VenolieStreamExtractor.resolveEasyBroadcastById(
            streamId = ch.easyBroadcastId,
            channelName = ch.name,
            discoveredIframeUrl = ch.fallbackWebViewUrl,
            forceRefresh = true
        )
        directResult.onSuccess { stream ->
            _uiState.value = VenoliePlayerUiState.NativeReady(
                stream = stream,
                channelName = ch.name,
                channelIndex = _currentIndex.value,
                totalChannels = channels.size,
                resizeModeFit = _resizeModeFit.value,
                sourceNote = note
            )
        }.onFailure { err ->
            VenolieStreamExtractor.logE("[FALLBACK] Direct EasyBroadcast resolution failed: ${err.message}")
            if (!triedWebViewFallback) {
                switchToWebViewFallback("Mode WebView de secours")
            } else {
                _uiState.value = VenoliePlayerUiState.Error(
                    message = "Flux indisponible, réessayer",
                    channelName = ch.name,
                    canTryWebView = true
                )
            }
        }
    }

    private fun cancelJobs() {
        activeJob?.cancel()
        activeJob = null
        probeTimeoutJob?.cancel()
        probeTimeoutJob = null
    }

    override fun onCleared() {
        cancelJobs()
        super.onCleared()
    }
}
