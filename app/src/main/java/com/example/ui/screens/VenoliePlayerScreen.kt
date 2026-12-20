package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.dash.DashMediaSource
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.R
import com.example.data.SnrtChannels
import com.example.data.VenolieStreamExtractor
import com.example.data.VenolieStreamExtractor.StreamFormat
import com.example.player.LivePreviewStore
import com.example.player.PlayerHolder
import com.example.ui.VenoliePlayerUiState
import com.example.ui.VenoliePlayerViewModel
import com.example.ui.theme.BroadcastBlue
import com.example.ui.theme.LiveEmerald
import kotlinx.coroutines.delay

@OptIn(UnstableApi::class)
@Composable
fun VenoliePlayerScreen(
    onBack: () -> Unit,
    onRegisterKeyHandler: (((KeyEvent) -> Boolean)?) -> Unit = {},
    viewModel: VenoliePlayerViewModel = viewModel()
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val resizeModeFit by viewModel.resizeModeFit.collectAsStateWithLifecycle()

    var showOverlay by remember { mutableStateOf(false) }
    var isBuffering by remember { mutableStateOf(true) }
    var lastHttpCode by remember { mutableStateOf<Int?>(null) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var playerViewRef by remember { mutableStateOf<PlayerView?>(null) }
    var isPlayerReady by remember { mutableStateOf(false) }
    val rootFocus = remember { FocusRequester() }
    val retryFocus = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        viewModel.startIfNeeded()
    }

    // Keep screen on & enable true immersive fullscreen while on this screen
    DisposableEffect(activity) {
        val window = activity?.window
        if (window != null) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            if (window != null) {
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                val controller = WindowCompat.getInsetsController(window, window.decorView)
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    // Auto-hide info overlay after 4 seconds
    LaunchedEffect(showOverlay) {
        if (showOverlay && uiState !is VenoliePlayerUiState.Error) {
            delay(4000L)
            showOverlay = false
        }
    }

    val handleKeyEvent: (KeyEvent) -> Boolean = remember(uiState, showOverlay, webViewRef) {
        { event ->
            if (event.action != KeyEvent.ACTION_DOWN) {
                false
            } else {
                when (event.keyCode) {
                    KeyEvent.KEYCODE_BACK -> {
                        if (showOverlay) {
                            showOverlay = false
                            true
                        } else {
                            onBack()
                            true
                        }
                    }

                    KeyEvent.KEYCODE_DPAD_CENTER,
                    KeyEvent.KEYCODE_ENTER,
                    KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                        when (uiState) {
                            is VenoliePlayerUiState.NativeReady -> {
                                showOverlay = !showOverlay
                                true
                            }
                            is VenoliePlayerUiState.WebViewFallback -> {
                                if (!showOverlay) {
                                    toggleWebViewPlayPause(webViewRef)
                                    showOverlay = true
                                    true
                                } else {
                                    false
                                }
                            }
                            else -> false
                        }
                    }

                    KeyEvent.KEYCODE_DPAD_UP,
                    KeyEvent.KEYCODE_CHANNEL_UP -> {
                        if (!showOverlay && uiState !is VenoliePlayerUiState.Error) {
                            viewModel.zapNext()
                            true
                        } else {
                            false
                        }
                    }

                    KeyEvent.KEYCODE_DPAD_DOWN,
                    KeyEvent.KEYCODE_CHANNEL_DOWN -> {
                        if (!showOverlay && uiState !is VenoliePlayerUiState.Error) {
                            viewModel.zapPrevious()
                            true
                        } else {
                            false
                        }
                    }

                    else -> false
                }
            }
        }
    }

    DisposableEffect(handleKeyEvent) {
        onRegisterKeyHandler(handleKeyEvent)
        onDispose { onRegisterKeyHandler(null) }
    }

    BackHandler {
        if (showOverlay) {
            showOverlay = false
        } else {
            onBack()
        }
    }

    // Build ExoPlayer strictly when native playback is active, yielding audio focus to other apps
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    var pausedByAudioFocusLoss by remember { mutableStateOf(false) }
    val exoPlayer = remember(context) {
        ExoPlayer.Builder(context)
            .setRenderersFactory(PlayerHolder.createRenderersFactory(context))
            .setAudioAttributes(PlayerHolder.MEDIA_AUDIO_ATTRIBUTES, /* handleAudioFocus = */ true)
            .setHandleAudioBecomingNoisy(true)
            .build()
            .apply {
                playWhenReady = true
            }
    }

    DisposableEffect(exoPlayer, lifecycleOwner) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                isBuffering = state == Player.STATE_BUFFERING
                isPlayerReady = state == Player.STATE_READY
                if (state == Player.STATE_READY) {
                    VenolieStreamExtractor.logI("[PLAYER] ExoPlayer STATE_READY — playback active")
                }
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (!playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS) {
                    pausedByAudioFocusLoss = true
                } else if (playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST) {
                    pausedByAudioFocusLoss = false
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                val httpCode = findHttpCode(error) ?: lastHttpCode
                VenolieStreamExtractor.logE(
                    "[PLAYER] ExoPlayer error code=${error.errorCodeName} http=$httpCode msg=${error.message}"
                )
                if (httpCode != null) {
                    viewModel.onNativePlaybackHttpError(httpCode, error.localizedMessage)
                } else {
                    viewModel.onNativePlaybackError(error.localizedMessage)
                }
            }
        }
        val lifecycleObserver = androidx.lifecycle.LifecycleEventObserver { _, event ->
            when (event) {
                androidx.lifecycle.Lifecycle.Event.ON_PAUSE,
                androidx.lifecycle.Lifecycle.Event.ON_STOP -> {
                    val nativeChannelName = (uiState as? VenoliePlayerUiState.NativeReady)?.channelName
                    if (isPlayerReady && !nativeChannelName.isNullOrBlank()) {
                        LivePreviewStore.captureFromPlayerView(
                            context = context,
                            playerView = playerViewRef,
                            channelName = nativeChannelName,
                            force = true
                        )
                    }
                    exoPlayer.pause()
                }
                androidx.lifecycle.Lifecycle.Event.ON_RESUME -> {
                    if (exoPlayer.playbackState != Player.STATE_IDLE &&
                        !pausedByAudioFocusLoss &&
                        !PlayerHolder.isOtherAudioPlaying(context)
                    ) {
                        exoPlayer.playWhenReady = true
                    }
                }
                else -> Unit
            }
        }
        exoPlayer.addListener(listener)
        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    // Prepare media source whenever a new NativeReady stream arrives (not on resizeMode toggle)
    val nativeState = uiState as? VenoliePlayerUiState.NativeReady
    LaunchedEffect(nativeState?.stream) {
        val state = nativeState ?: run {
            exoPlayer.stop()
            return@LaunchedEffect
        }
        lastHttpCode = null
        isBuffering = true

        val stream = state.stream
        VenolieStreamExtractor.logI(
            "[PLAYER] Starting native ${stream.format} playback: " +
                "url=${SnrtChannels.redactTokenForLog(stream.streamUrl)} " +
                "headers=${stream.headers} library=${stream.playerLibrary}"
        )

        val mediaItem = MediaItem.fromUri(stream.streamUrl)
        val mediaSource = if (stream.isEasyBroadcast) {
            // EasyBroadcast requires propagating token query params to child playlists/segments
            PlayerHolder.createSnrtMediaSourceFactory(
                tokenQueryString = stream.tokenQueryString,
                onManifestHttpStatus = { _, code -> lastHttpCode = code }
            ).createMediaSource(mediaItem)
        } else {
            val dataSourceFactory = DefaultHttpDataSource.Factory()
                .setDefaultRequestProperties(stream.headers)
                .setAllowCrossProtocolRedirects(true)
            when (stream.format) {
                StreamFormat.HLS -> HlsMediaSource.Factory(dataSourceFactory).createMediaSource(mediaItem)
                StreamFormat.DASH -> DashMediaSource.Factory(dataSourceFactory).createMediaSource(mediaItem)
                StreamFormat.OTHER -> DefaultMediaSourceFactory(dataSourceFactory).createMediaSource(mediaItem)
            }
        }

        exoPlayer.setMediaSource(mediaSource)
        exoPlayer.prepare()
        exoPlayer.playWhenReady = true
        runCatching { rootFocus.requestFocus() }
    }

    LaunchedEffect(uiState is VenoliePlayerUiState.Error) {
        if (uiState is VenoliePlayerUiState.Error) {
            runCatching { retryFocus.requestFocus() }
        }
    }

    LaunchedEffect(isPlayerReady, nativeState?.channelName) {
        val chName = nativeState?.channelName ?: return@LaunchedEffect
        if (!isPlayerReady) return@LaunchedEffect
        val intervalsMs = longArrayOf(1_200L, 2_500L, 6_000L)
        for (waitMs in intervalsMs) {
            delay(waitMs)
            if (exoPlayer.playWhenReady) {
                LivePreviewStore.captureFromPlayerView(
                    context = context,
                    playerView = playerViewRef,
                    channelName = chName,
                    force = true
                )
            }
        }
        while (true) {
            delay(12_000L)
            if (exoPlayer.playWhenReady) {
                LivePreviewStore.captureFromPlayerView(
                    context = context,
                    playerView = playerViewRef,
                    channelName = chName,
                    force = false
                )
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(rootFocus)
            .focusable()
            .testTag("venolie_player_root")
    ) {
        when (val state = uiState) {
            is VenoliePlayerUiState.Loading -> {
                if (!state.hiddenProbeUrl.isNullOrBlank()) {
                    HiddenVenolieExtractorProbe(
                        pageUrl = state.hiddenProbeUrl,
                        onDiscovered = viewModel::onProbeUrlDiscovered
                    )
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        CircularProgressIndicator(color = LiveEmerald, strokeWidth = 3.dp)
                        Text(
                            text = state.channelName,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = state.statusText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.72f)
                        )
                    }
                }
            }

            is VenoliePlayerUiState.NativeReady -> {
                AndroidView(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("venolie_exo_player_view"),
                    factory = { ctx ->
                        (LayoutInflater.from(ctx).inflate(R.layout.view_exo_texture_player, null, false) as PlayerView).apply {
                            player = exoPlayer
                            useController = false
                            keepScreenOn = true
                            resizeMode = if (resizeModeFit) {
                                AspectRatioFrameLayout.RESIZE_MODE_FIT
                            } else {
                                AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                            }
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                        }.also { playerViewRef = it }
                    },
                    update = { view ->
                        playerViewRef = view
                        view.player = exoPlayer
                        view.resizeMode = if (state.resizeModeFit) {
                            AspectRatioFrameLayout.RESIZE_MODE_FIT
                        } else {
                            AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                        }
                    }
                )

                if (isBuffering) {
                    CircularProgressIndicator(
                        color = LiveEmerald,
                        strokeWidth = 3.dp,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }

                AnimatedVisibility(
                    visible = showOverlay,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.fillMaxSize()
                ) {
                    VenolieInfoOverlay(
                        channelName = state.channelName,
                        channelIndex = state.channelIndex,
                        totalChannels = state.totalChannels,
                        modeLabel = "Lecteur natif ExoPlayer (HLS)",
                        sourceNote = state.sourceNote,
                        resizeModeFit = state.resizeModeFit,
                        isWebViewMode = false,
                        onToggleResize = viewModel::toggleResizeMode,
                        onToggleMode = {
                            showOverlay = false
                            viewModel.switchToWebViewFallback("Bascule manuelle vers WebView")
                        },
                        onReload = {
                            showOverlay = false
                            viewModel.retry()
                        },
                        onBack = onBack
                    )
                }
            }

            is VenoliePlayerUiState.WebViewFallback -> {
                VenolieWebViewFallback(
                    url = state.targetUrl,
                    onWebViewRef = { webViewRef = it },
                    onError = viewModel::onWebViewError,
                    onKeyEvent = handleKeyEvent,
                    modifier = Modifier.testTag("venolie_webview_fallback")
                )

                AnimatedVisibility(
                    visible = showOverlay,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.fillMaxSize()
                ) {
                    VenolieInfoOverlay(
                        channelName = state.channelName,
                        channelIndex = state.channelIndex,
                        totalChannels = state.totalChannels,
                        modeLabel = "WebView plein écran (secours)",
                        sourceNote = state.reason,
                        resizeModeFit = true,
                        isWebViewMode = true,
                        onToggleResize = {},
                        onToggleMode = {
                            showOverlay = false
                            viewModel.switchBackToNative()
                        },
                        onReload = {
                            showOverlay = false
                            viewModel.retry()
                        },
                        onBack = onBack
                    )
                }
            }

            is VenoliePlayerUiState.Error -> {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black)
                        .padding(32.dp)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier.widthIn(max = 520.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .background(MaterialTheme.colorScheme.error, CircleShape)
                        )
                        Text(
                            text = state.channelName,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = state.message,
                            style = MaterialTheme.typography.bodyLarge,
                            color = Color.White.copy(alpha = 0.8f),
                            textAlign = TextAlign.Center
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OverlayPillButton(
                                label = "Réessayer",
                                accent = BroadcastBlue,
                                onClick = viewModel::retry,
                                modifier = Modifier
                                    .focusRequester(retryFocus)
                                    .testTag("venolie_retry_button")
                            )
                            if (state.canTryWebView) {
                                OverlayPillButton(
                                    label = "Mode WebView",
                                    accent = LiveEmerald,
                                    onClick = { viewModel.switchToWebViewFallback("Lancement manuel WebView") },
                                    modifier = Modifier.testTag("venolie_webview_button")
                                )
                            }
                            OverlayPillButton(
                                label = "Retour",
                                accent = Color.White.copy(alpha = 0.25f),
                                onClick = onBack,
                                modifier = Modifier.testTag("venolie_error_back_button")
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VenolieInfoOverlay(
    channelName: String,
    channelIndex: Int,
    totalChannels: Int,
    modeLabel: String,
    sourceNote: String?,
    resizeModeFit: Boolean,
    isWebViewMode: Boolean,
    onToggleResize: () -> Unit,
    onToggleMode: () -> Unit,
    onReload: () -> Unit,
    onBack: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color.Black.copy(alpha = 0.72f),
                        Color.Transparent,
                        Color.Black.copy(alpha = 0.82f)
                    )
                )
            )
            .padding(28.dp)
    ) {
        // Top bar
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopStart)
        ) {
            Surface(
                onClick = onBack,
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                modifier = Modifier.size(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Retour",
                        tint = Color.White
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .background(LiveEmerald, CircleShape)
                    )
                    Text(
                        text = channelName,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = buildString {
                        append("Chaîne ${channelIndex + 1}/$totalChannels • $modeLabel")
                        if (!sourceNote.isNullOrBlank()) {
                            append(" • $sourceNote")
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Bottom controls & remote hint
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomStart)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!isWebViewMode) {
                    OverlayPillButton(
                        label = if (resizeModeFit) "Format : FIT" else "Format : ZOOM",
                        accent = BroadcastBlue,
                        onClick = onToggleResize,
                        modifier = Modifier.testTag("venolie_resize_button")
                    )
                }
                OverlayPillButton(
                    label = if (isWebViewMode) "Lecteur natif" else "WebView secours",
                    accent = LiveEmerald,
                    onClick = onToggleMode,
                    modifier = Modifier.testTag("venolie_switch_mode_button")
                )
                OverlayPillButton(
                    label = "Recharger",
                    accent = Color.White.copy(alpha = 0.25f),
                    onClick = onReload,
                    icon = Icons.Rounded.Refresh,
                    modifier = Modifier.testTag("venolie_reload_button")
                )
            }
            Text(
                text = "Télécommande : OK = infos  •  Haut / Bas = chaîne suivante / précédente  •  Retour = quitter",
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.72f)
            )
        }
    }
}

@Composable
private fun OverlayPillButton(
    label: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null
) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(24.dp),
        color = if (focused) accent else Color.Black.copy(alpha = 0.65f),
        border = BorderStroke(
            width = if (focused) 2.dp else 1.dp,
            color = if (focused) Color.White else Color.White.copy(alpha = 0.35f)
        ),
        modifier = modifier
            .heightIn(min = 48.dp)
            .onFocusChanged { focused = it.isFocused }
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 1
            )
        }
    }
}

private fun findHttpCode(error: Throwable?): Int? {
    var cur = error
    var depth = 0
    while (cur != null && depth < 6) {
        if (cur is HttpDataSource.InvalidResponseCodeException) {
            return cur.responseCode
        }
        cur = cur.cause
        depth++
    }
    return null
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
