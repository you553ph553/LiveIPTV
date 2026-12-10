package com.example.ui.screens

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.util.Rational
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.R
import com.example.data.AppSettings
import com.example.data.AspectMode
import com.example.data.ChannelEntity
import com.example.data.RecordingProgress
import com.example.player.PlayerHolder
import com.example.service.KeepAliveService
import com.example.ui.theme.BroadcastBlue
import com.example.ui.theme.CinemaSurface
import com.example.ui.theme.CinemaSurfaceVariant
import com.example.ui.theme.FavoriteGold
import com.example.ui.theme.RecordingRed
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.delay
import java.io.File
import java.util.Locale

private val DotRed = Color(0xFFF28B82)
private val DotGreen = Color(0xFF81C995)
private val DotYellow = Color(0xFFFDD663)
private val DotBlue = Color(0xFF8AB4F8)

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
    channels: List<ChannelEntity>,
    initialChannelId: Long,
    settings: AppSettings,
    recordingProgress: RecordingProgress?,
    isInPipMode: Boolean,
    pipLeaveTrigger: Int,
    onMarkWatched: (Long) -> Unit,
    onToggleFavorite: (ChannelEntity) -> Unit,
    onToggleRecording: (ChannelEntity) -> Unit,
    onOpenMultiView: (Long) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val rootFocusRequester = remember { FocusRequester() }
    val firstOverlayFocusRequester = remember { FocusRequester() }

    val initialIndex = remember(channels, initialChannelId) {
        channels.indexOfFirst { it.id == initialChannelId }.coerceAtLeast(0)
    }

    var currentIndex by remember(channels, initialChannelId) { mutableIntStateOf(initialIndex) }
    var prevIndex by remember { mutableIntStateOf(-1) }
    var showOverlay by remember { mutableStateOf(true) }
    var showChannelPicker by remember { mutableStateOf(false) }
    var playbackError by remember { mutableStateOf<String?>(null) }
    var infoBannerOverride by remember { mutableStateOf<Pair<String, String?>?>(null) }
    var reconnectCount by remember { mutableIntStateOf(0) }
    var reconnectTrigger by remember { mutableIntStateOf(0) }
    var retryCounter by remember { mutableIntStateOf(0) }
    var digitsBuffer by remember { mutableStateOf("") }
    var lastZapTime by remember { mutableLongStateOf(0L) }
    var childNavigationActive by remember { mutableStateOf(false) }

    val currentChannel = channels.getOrNull(currentIndex)

    fun exitPlayer() {
        childNavigationActive = true
        PlayerHolder.release(context)
        onBack()
    }

    BackHandler {
        when {
            showChannelPicker -> showChannelPicker = false
            showOverlay -> showOverlay = false
            else -> exitPlayer()
        }
    }

    DisposableEffect(Unit) {
        val window = (context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        controller?.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())

        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    val initialChannel = channels.getOrNull(initialIndex)
    val exoPlayer = remember(settings.bufferPreset) {
        PlayerHolder.getOrCreate(
            context = context,
            bufferPreset = settings.bufferPreset,
            userAgent = initialChannel?.userAgent ?: settings.customUserAgent,
            referrer = initialChannel?.referrer
        )
    }

    fun goToIndex(target: Int) {
        if (channels.isEmpty()) return
        val normalized = ((target % channels.size) + channels.size) % channels.size
        if (normalized != currentIndex) {
            prevIndex = currentIndex
            currentIndex = normalized
        }
        reconnectCount = 0
        playbackError = null
        infoBannerOverride = null
    }

    fun zap(delta: Int) {
        if (channels.size < 2) return
        val now = SystemClock.uptimeMillis()
        if (now - lastZapTime < 220L) return
        lastZapTime = now
        goToIndex(currentIndex + delta)
    }

    fun onDigitPressed(digit: Int) {
        if (channels.size < 2) return
        val nextDigits = if (digitsBuffer.length >= 4) digit.toString() else digitsBuffer + digit.toString()
        digitsBuffer = nextDigits
        val num = nextDigits.toIntOrNull()
        val preview = if (num != null) channels.getOrNull(num - 1)?.name else null
        infoBannerOverride = "Chaîne $nextDigits" to (preview ?: "Numéro inconnu")
        showOverlay = true
    }

    fun pipSupported(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)

    fun enterPip(): Boolean {
        val activity = context as? Activity ?: return false
        if (!pipSupported() || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        return runCatching {
            val params = PictureInPictureParams.Builder()
                .setAspectRatio(Rational(16, 9))
                .build()
            activity.enterPictureInPictureMode(params)
        }.getOrDefault(false)
    }

    // Apply digit buffer after 1.5s
    LaunchedEffect(digitsBuffer) {
        if (digitsBuffer.isNotEmpty()) {
            delay(1500L)
            val num = digitsBuffer.toIntOrNull()
            digitsBuffer = ""
            if (num != null && num in 1..channels.size) {
                goToIndex(num - 1)
            } else {
                infoBannerOverride = null
            }
        }
    }

    // Auto-reconnect up to 3 times on PlaybackException
    LaunchedEffect(reconnectTrigger) {
        if (reconnectTrigger > 0 && currentChannel != null) {
            delay(2000L)
            infoBannerOverride = null
            exoPlayer.prepare()
            exoPlayer.playWhenReady = true
        }
    }

    // Auto-PiP when user presses Home
    LaunchedEffect(pipLeaveTrigger) {
        if (pipLeaveTrigger > 0 && settings.pipEnabled && !childNavigationActive && !showChannelPicker) {
            if (exoPlayer.playWhenReady) {
                showOverlay = false
                enterPip()
            }
        }
    }

    DisposableEffect(exoPlayer, settings.bgAudioEnabled, settings.autoPlayNextOnError) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    playbackError = null
                    infoBannerOverride = null
                    reconnectCount = 0
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                if (reconnectCount < 3) {
                    reconnectCount++
                    infoBannerOverride = "Reconnexion… ($reconnectCount/3)" to currentChannel?.name
                    showOverlay = true
                    reconnectTrigger++
                } else if (settings.autoPlayNextOnError && channels.size > 1) {
                    zap(1)
                } else {
                    infoBannerOverride = null
                    playbackError = error.localizedMessage ?: "Lecture impossible : ${error.errorCodeName}"
                }
            }
        }
        exoPlayer.addListener(listener)

        val lifecycleObserver = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    childNavigationActive = false
                    PlayerHolder.setVideoTrackEnabled(true)
                    KeepAliveService.update(
                        context = context,
                        isRecording = KeepAliveService.isRecordingActive,
                        isBgAudio = false
                    )
                    if (exoPlayer.playbackState != Player.STATE_IDLE) {
                        exoPlayer.playWhenReady = true
                    }
                }
                Lifecycle.Event.ON_STOP -> {
                    val activity = context as? Activity
                    val inPip = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
                        (activity?.isInPictureInPictureMode == true)
                    when {
                        inPip && activity?.isFinishing == true -> {
                            PlayerHolder.release(context)
                        }
                        inPip -> Unit
                        childNavigationActive -> {
                            exoPlayer.pause()
                        }
                        settings.bgAudioEnabled -> {
                            PlayerHolder.keepAlive = true
                            PlayerHolder.setVideoTrackEnabled(false)
                            KeepAliveService.update(
                                context = context,
                                isRecording = KeepAliveService.isRecordingActive,
                                isBgAudio = true
                            )
                        }
                        else -> {
                            exoPlayer.pause()
                        }
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
            exoPlayer.removeListener(listener)
        }
    }

    LaunchedEffect(currentChannel?.id, retryCounter, settings.customUserAgent) {
        val ch = currentChannel ?: return@LaunchedEffect
        playbackError = null
        infoBannerOverride = null
        reconnectCount = 0
        showOverlay = true
        onMarkWatched(ch.id)

        val factory = PlayerHolder.createMediaSourceFactory(
            userAgent = ch.userAgent ?: settings.customUserAgent,
            referrer = ch.referrer
        )
        val mediaSource = factory.createMediaSource(MediaItem.fromUri(ch.streamUrl))
        exoPlayer.setMediaSource(mediaSource)
        exoPlayer.prepare()
        exoPlayer.playWhenReady = true
    }

    // Clear transient info HUD after 4 seconds
    LaunchedEffect(infoBannerOverride) {
        if (infoBannerOverride != null) {
            delay(4000L)
            infoBannerOverride = null
        }
    }

    // Auto-hide overlay after configured timeout
    LaunchedEffect(currentIndex, showOverlay, showChannelPicker, settings.overlayTimeoutSeconds) {
        if (showOverlay && !showChannelPicker) {
            runCatching { firstOverlayFocusRequester.requestFocus() }
            delay(settings.overlayTimeoutSeconds * 1000L)
            showOverlay = false
            runCatching { rootFocusRequester.requestFocus() }
        }
    }

    LaunchedEffect(Unit) {
        runCatching { rootFocusRequester.requestFocus() }
    }

    val resizeMode = when (settings.aspectMode) {
        AspectMode.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
        AspectMode.ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
        AspectMode.FILL -> AspectRatioFrameLayout.RESIZE_MODE_FILL
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(rootFocusRequester)
            .focusable()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                showOverlay = !showOverlay
            }
            .onPreviewKeyEvent { event ->
                if (isInPipMode || event.type != KeyEventType.KeyDown) {
                    return@onPreviewKeyEvent false
                }
                val keyCode = event.nativeKeyEvent.keyCode
                val isFirst = event.nativeKeyEvent.repeatCount == 0

                when (keyCode) {
                    // CH+ / CH- are the ONLY navigation keys that zap channels
                    KeyEvent.KEYCODE_CHANNEL_UP -> {
                        zap(1)
                        return@onPreviewKeyEvent true
                    }
                    KeyEvent.KEYCODE_CHANNEL_DOWN -> {
                        zap(-1)
                        return@onPreviewKeyEvent true
                    }
                    KeyEvent.KEYCODE_LAST_CHANNEL -> {
                        if (isFirst && prevIndex >= 0) goToIndex(prevIndex)
                        return@onPreviewKeyEvent true
                    }

                    // Colored remote buttons
                    KeyEvent.KEYCODE_PROG_RED -> {
                        if (isFirst && currentChannel != null) onToggleFavorite(currentChannel)
                        return@onPreviewKeyEvent true
                    }
                    KeyEvent.KEYCODE_PROG_GREEN -> {
                        if (isFirst && currentChannel != null) onToggleRecording(currentChannel)
                        return@onPreviewKeyEvent true
                    }
                    KeyEvent.KEYCODE_PROG_YELLOW -> {
                        if (isFirst && currentChannel != null) {
                            childNavigationActive = true
                            showOverlay = false
                            onOpenMultiView(currentChannel.id)
                        }
                        return@onPreviewKeyEvent true
                    }
                    KeyEvent.KEYCODE_PROG_BLUE -> {
                        if (isFirst) {
                            showOverlay = false
                            showChannelPicker = true
                        }
                        return@onPreviewKeyEvent true
                    }

                    // Play / Pause remote keys
                    KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
                    KeyEvent.KEYCODE_MEDIA_PLAY,
                    KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                        if (isFirst) {
                            val play = when (keyCode) {
                                KeyEvent.KEYCODE_MEDIA_PLAY -> true
                                KeyEvent.KEYCODE_MEDIA_PAUSE -> false
                                else -> !exoPlayer.playWhenReady
                            }
                            exoPlayer.playWhenReady = play
                            infoBannerOverride = (if (play) "Lecture" else "Pause") to currentChannel?.name
                            showOverlay = true
                        }
                        return@onPreviewKeyEvent true
                    }
                }

                // Numeric channel entry (0..9)
                if (keyCode in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9) {
                    if (isFirst) onDigitPressed(keyCode - KeyEvent.KEYCODE_0)
                    return@onPreviewKeyEvent true
                }
                if (keyCode in KeyEvent.KEYCODE_NUMPAD_0..KeyEvent.KEYCODE_NUMPAD_9) {
                    if (isFirst) onDigitPressed(keyCode - KeyEvent.KEYCODE_NUMPAD_0)
                    return@onPreviewKeyEvent true
                }

                // Arrows & OK open overlay instead of zapping
                if (!showOverlay && !showChannelPicker) {
                    when (keyCode) {
                        KeyEvent.KEYCODE_DPAD_CENTER,
                        KeyEvent.KEYCODE_ENTER,
                        KeyEvent.KEYCODE_NUMPAD_ENTER,
                        KeyEvent.KEYCODE_MENU,
                        KeyEvent.KEYCODE_DPAD_LEFT,
                        KeyEvent.KEYCODE_DPAD_RIGHT,
                        KeyEvent.KEYCODE_DPAD_UP,
                        KeyEvent.KEYCODE_DPAD_DOWN -> {
                            if (isFirst) showOverlay = true
                            return@onPreviewKeyEvent true
                        }
                    }
                } else if (showOverlay && !showChannelPicker) {
                    if (keyCode == KeyEvent.KEYCODE_MENU) {
                        showOverlay = false
                        return@onPreviewKeyEvent true
                    }
                }
                false
            }
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = exoPlayer
                    this.resizeMode = resizeMode
                    setKeepContentOnPlayerReset(true)
                    setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
                    useController = false
                    keepScreenOn = settings.keepScreenOn
                }
            },
            update = { view ->
                if (view.player !== exoPlayer) view.player = exoPlayer
                view.resizeMode = resizeMode
                view.keepScreenOn = settings.keepScreenOn
            },
            modifier = Modifier
                .fillMaxSize()
                .testTag("exo_player_view")
        )

        // Recording Live Badge (always visible during recording unless in PiP)
        if (!isInPipMode && recordingProgress != null) {
            val mins = recordingProgress.elapsedSeconds / 60
            val secs = recordingProgress.elapsedSeconds % 60
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = Color(0xCC000000),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(20.dp)
                    .testTag("player_rec_badge")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .background(RecordingRed, CircleShape)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = String.format(Locale.US, "REC %02d:%02d", mins, secs),
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White
                    )
                }
            }
        }

        // Top Channel Info Overlay
        AnimatedVisibility(
            visible = !isInPipMode && (showOverlay || infoBannerOverride != null) && currentChannel != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            val primaryTitle = infoBannerOverride?.first
                ?: currentChannel?.let { "${currentIndex + 1}. ${it.name}" }.orEmpty()
            val subTitle = infoBannerOverride?.second
                ?: currentChannel?.groupTitle.orEmpty()

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(colors = listOf(Color(0xCC000000), Color.Transparent))
                    )
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = 24.dp, vertical = 20.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    IconButton(
                        onClick = { exitPlayer() },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("player_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                            tint = Color.White
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = primaryTitle,
                            style = MaterialTheme.typography.headlineMedium,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("player_channel_title")
                        )
                        Text(
                            text = subTitle,
                            style = MaterialTheme.typography.bodyLarge,
                            color = Color(0xFFCCCCCC),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (channels.size > 1) {
                        IconButton(
                            onClick = { zap(-1) },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("prev_channel_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowUp,
                                contentDescription = stringResource(R.string.prev_channel),
                                tint = Color.White
                            )
                        }
                        IconButton(
                            onClick = { zap(1) },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("next_channel_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = stringResource(R.string.next_channel),
                                tint = Color.White
                            )
                        }
                    }
                }
            }
        }

        // Bottom 5-button TV/Touch Overlay (Favori, Enregistrer, PIP, Multi-écran, Liste)
        AnimatedVisibility(
            visible = !isInPipMode && showOverlay && currentChannel != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(colors = listOf(Color.Transparent, Color(0xF2000000)))
                    )
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = 20.dp, vertical = 20.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val ch = currentChannel!!
                    OverlayActionButton(
                        icon = if (ch.isFavorite) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                        label = if (ch.isFavorite) "Retirer" else stringResource(R.string.overlay_fav),
                        dotColor = DotRed,
                        iconTint = if (ch.isFavorite) FavoriteGold else TextPrimary,
                        testTag = "overlay_fav_button",
                        modifier = Modifier.focusRequester(firstOverlayFocusRequester),
                        onClick = { onToggleFavorite(ch) }
                    )
                    val isRec = recordingProgress != null
                    OverlayActionButton(
                        icon = Icons.Rounded.FiberManualRecord,
                        label = if (isRec) stringResource(R.string.overlay_stop_rec) else stringResource(R.string.overlay_rec),
                        dotColor = DotGreen,
                        iconTint = if (isRec) RecordingRed else TextPrimary,
                        testTag = "overlay_rec_button",
                        onClick = { onToggleRecording(ch) }
                    )
                    if (pipSupported()) {
                        OverlayActionButton(
                            icon = Icons.Rounded.PictureInPictureAlt,
                            label = stringResource(R.string.overlay_pip),
                            dotColor = null,
                            testTag = "overlay_pip_button",
                            onClick = {
                                showOverlay = false
                                enterPip()
                            }
                        )
                    }
                    OverlayActionButton(
                        icon = Icons.Rounded.GridView,
                        label = stringResource(R.string.overlay_multi),
                        dotColor = DotYellow,
                        testTag = "overlay_multi_button",
                        onClick = {
                            childNavigationActive = true
                            showOverlay = false
                            onOpenMultiView(ch.id)
                        }
                    )
                    OverlayActionButton(
                        icon = Icons.AutoMirrored.Rounded.List,
                        label = stringResource(R.string.overlay_list),
                        dotColor = DotBlue,
                        testTag = "overlay_list_button",
                        onClick = {
                            showOverlay = false
                            showChannelPicker = true
                        }
                    )
                }
            }
        }

        // Playback error overlay
        if (playbackError != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xAA000000)),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = CinemaSurface,
                    modifier = Modifier.padding(24.dp)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "Erreur de lecture",
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = playbackError.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                        Spacer(modifier = Modifier.height(18.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Button(
                                onClick = {
                                    reconnectCount = 0
                                    retryCounter++
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = BroadcastBlue,
                                    contentColor = Color(0xFF0E1014)
                                ),
                                modifier = Modifier.testTag("player_retry_button")
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.action_retry))
                            }
                            if (channels.size > 1) {
                                FilledTonalButton(
                                    onClick = { zap(1) },
                                    modifier = Modifier.testTag("player_error_next_button")
                                ) {
                                    Text(stringResource(R.string.next_channel))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showChannelPicker) {
        var pickerQuery by remember { mutableStateOf("") }
        val filteredChannels = remember(channels, pickerQuery) {
            val q = pickerQuery.trim()
            if (q.isEmpty()) channels else channels.filter {
                it.name.contains(q, ignoreCase = true) || it.groupTitle.contains(q, ignoreCase = true)
            }
        }

        AlertDialog(
            onDismissRequest = { showChannelPicker = false },
            title = { Text("Changer de chaîne") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = pickerQuery,
                        onValueChange = { pickerQuery = it },
                        placeholder = { Text(stringResource(R.string.search_channel_hint)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(300.dp)
                    ) {
                        itemsIndexed(filteredChannels, key = { _, ch -> ch.id }) { _, ch ->
                            val realIdx = channels.indexOfFirst { it.id == ch.id }
                            val selected = realIdx == currentIndex
                            Surface(
                                onClick = {
                                    if (realIdx >= 0) goToIndex(realIdx)
                                    showChannelPicker = false
                                },
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) BroadcastBlue else CinemaSurfaceVariant,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                ) {
                                    Text(
                                        text = "${realIdx + 1}. ${ch.name}",
                                        color = if (selected) Color(0xFF0E1014) else TextPrimary,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showChannelPicker = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun OverlayActionButton(
    icon: ImageVector,
    label: String,
    dotColor: Color?,
    iconTint: Color = TextPrimary,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }

    val bg = if (isFocused) TextPrimary else CinemaSurfaceVariant
    val fg = if (isFocused) Color(0xFF0E1014) else TextPrimary
    val effectiveTint = if (isFocused) Color(0xFF0E1014) else iconTint

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = bg,
        border = if (isFocused) BorderStroke(2.dp, Color.White) else null,
        modifier = modifier
            .onFocusChanged { isFocused = it.isFocused }
            .testTag(testTag)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = effectiveTint,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (dotColor != null) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .background(dotColor, CircleShape)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = fg,
                    maxLines = 1
                )
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
fun RecordingPlayerScreen(
    title: String,
    filePath: String,
    settings: AppSettings,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val exoPlayer = remember {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(android.net.Uri.fromFile(File(filePath))))
            prepare()
            playWhenReady = true
        }
    }

    DisposableEffect(Unit) {
        onDispose { exoPlayer.release() }
    }

    val resizeMode = when (settings.aspectMode) {
        AspectMode.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
        AspectMode.ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
        AspectMode.FILL -> AspectRatioFrameLayout.RESIZE_MODE_FILL
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = exoPlayer
                    this.resizeMode = resizeMode
                    useController = true
                    keepScreenOn = settings.keepScreenOn
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        Surface(
            shape = RoundedCornerShape(12.dp),
            color = Color(0xAA000000),
            modifier = Modifier
                .align(Alignment.TopStart)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.action_back),
                        tint = Color.White
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
