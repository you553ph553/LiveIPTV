package com.example.ui.screens

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.util.Rational
import android.view.KeyEvent
import android.view.ViewGroup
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

private val RemoteRed = Color(0xFFFF6B6B)
private val RemoteGreen = Color(0xFF5CE07D)
private val RemoteYellow = Color(0xFFFFD93D)
private val RemoteBlue = Color(0xFF60A5FA)
private val TopHudScrim = Brush.verticalGradient(colors = listOf(Color(0xC8000000), Color.Transparent))
private val BottomHudScrim = Brush.verticalGradient(colors = listOf(Color.Transparent, Color(0xCC000000)))
private val LabelTextShadow = Shadow(color = Color(0xEE000000), offset = Offset(0f, 2f), blurRadius = 6f)

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
    channels: List<ChannelEntity>,
    initialChannelId: Long,
    favoriteChannelIds: Set<Long>,
    settings: AppSettings,
    recordingProgress: RecordingProgress?,
    feedbackMessage: String?,
    onClearFeedback: () -> Unit,
    isInPipMode: Boolean,
    pipLeaveTrigger: Int,
    onRegisterKeyHandler: (((KeyEvent) -> Boolean)?) -> Unit,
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

    var activeChannelId by remember(initialChannelId) { mutableLongStateOf(initialChannelId) }
    var prevChannelId by remember(initialChannelId) { mutableLongStateOf(-1L) }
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
    var overlayInteractionTick by remember { mutableIntStateOf(0) }
    var toastText by remember { mutableStateOf<String?>(null) }

    val currentIndex = remember(channels, activeChannelId) {
        val idx = channels.indexOfFirst { it.id == activeChannelId }
        if (idx >= 0) idx else 0
    }
    val currentChannel = channels.getOrNull(currentIndex)
    val isCurrentFavorite = currentChannel != null && favoriteChannelIds.contains(currentChannel.id)

    LaunchedEffect(feedbackMessage) {
        if (!feedbackMessage.isNullOrBlank()) {
            toastText = feedbackMessage
            onClearFeedback()
        }
    }

    LaunchedEffect(toastText) {
        if (toastText != null) {
            delay(2600L)
            toastText = null
        }
    }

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

    val initialChannel = remember(channels, initialChannelId) {
        channels.firstOrNull { it.id == initialChannelId } ?: channels.firstOrNull()
    }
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
        val nextChannel = channels.getOrNull(normalized) ?: return
        if (nextChannel.id != activeChannelId) {
            prevChannelId = activeChannelId
            activeChannelId = nextChannel.id
        }
        reconnectCount = 0
        playbackError = null
        infoBannerOverride = null
    }

    fun zap(delta: Int) {
        if (channels.size < 2) return
        val now = SystemClock.uptimeMillis()
        if (now - lastZapTime < 200L) return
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

    // Keep latest actions for Activity-level dispatchKeyEvent so CH+/CH- & 4 colored keys
    // ALWAYS execute immediately even without pressing OK first or when PlayerView is present.
    val latestHandler by rememberUpdatedState<(KeyEvent) -> Boolean> { event ->
        if (isInPipMode || showChannelPicker || event.action != KeyEvent.ACTION_DOWN) {
            return@rememberUpdatedState false
        }
        val keyCode = event.keyCode
        val isFirst = event.repeatCount == 0

        when (keyCode) {
            // CH+ / CH- (and PAGE_UP / PAGE_DOWN fallback used by some TV remotes)
            KeyEvent.KEYCODE_CHANNEL_UP,
            KeyEvent.KEYCODE_PAGE_UP -> {
                zap(1)
                return@rememberUpdatedState true
            }
            KeyEvent.KEYCODE_CHANNEL_DOWN,
            KeyEvent.KEYCODE_PAGE_DOWN -> {
                zap(-1)
                return@rememberUpdatedState true
            }
            KeyEvent.KEYCODE_LAST_CHANNEL -> {
                if (isFirst && prevChannelId > 0L) {
                    val idx = channels.indexOfFirst { it.id == prevChannelId }
                    if (idx >= 0) goToIndex(idx)
                }
                return@rememberUpdatedState true
            }

            // 4 colored remote buttons (always active without pressing OK first):
            // Rouge = Enregistrer, Vert = Multi-fenêtres, Jaune = Favoris, Bleu = Liste
            KeyEvent.KEYCODE_PROG_RED -> {
                if (isFirst && currentChannel != null) {
                    onToggleRecording(currentChannel)
                    overlayInteractionTick++
                }
                return@rememberUpdatedState true
            }
            KeyEvent.KEYCODE_PROG_GREEN -> {
                if (isFirst && currentChannel != null) {
                    childNavigationActive = true
                    showOverlay = false
                    onOpenMultiView(currentChannel.id)
                }
                return@rememberUpdatedState true
            }
            KeyEvent.KEYCODE_PROG_YELLOW -> {
                if (isFirst && currentChannel != null) {
                    onToggleFavorite(currentChannel)
                    overlayInteractionTick++
                }
                return@rememberUpdatedState true
            }
            KeyEvent.KEYCODE_PROG_BLUE -> {
                if (isFirst) {
                    showOverlay = false
                    showChannelPicker = true
                }
                return@rememberUpdatedState true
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
                    overlayInteractionTick++
                }
                return@rememberUpdatedState true
            }
        }

        // Numeric channel entry (0..9)
        if (keyCode in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9) {
            if (isFirst) onDigitPressed(keyCode - KeyEvent.KEYCODE_0)
            return@rememberUpdatedState true
        }
        if (keyCode in KeyEvent.KEYCODE_NUMPAD_0..KeyEvent.KEYCODE_NUMPAD_9) {
            if (isFirst) onDigitPressed(keyCode - KeyEvent.KEYCODE_NUMPAD_0)
            return@rememberUpdatedState true
        }

        // Arrows & OK open overlay when hidden (do NOT zap on D-pad Up/Down)
        if (!showOverlay) {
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
                    return@rememberUpdatedState true
                }
            }
        } else {
            when (keyCode) {
                KeyEvent.KEYCODE_MENU -> {
                    showOverlay = false
                    return@rememberUpdatedState true
                }
                KeyEvent.KEYCODE_DPAD_LEFT,
                KeyEvent.KEYCODE_DPAD_RIGHT,
                KeyEvent.KEYCODE_DPAD_UP,
                KeyEvent.KEYCODE_DPAD_DOWN -> {
                    overlayInteractionTick++
                }
            }
        }
        false
    }

    DisposableEffect(Unit) {
        onRegisterKeyHandler { event -> latestHandler(event) }
        onDispose { onRegisterKeyHandler(null) }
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
    LaunchedEffect(
        activeChannelId,
        showOverlay,
        showChannelPicker,
        overlayInteractionTick,
        settings.overlayTimeoutSeconds
    ) {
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
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = exoPlayer
                    this.resizeMode = resizeMode
                    setKeepContentOnPlayerReset(true)
                    setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
                    useController = false
                    isFocusable = false
                    isFocusableInTouchMode = false
                    descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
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
                    .background(TopHudScrim)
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
                    if (pipSupported()) {
                        IconButton(
                            onClick = {
                                showOverlay = false
                                enterPip()
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("overlay_pip_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PictureInPictureAlt,
                                contentDescription = stringResource(R.string.overlay_pip),
                                tint = Color.White
                            )
                        }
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

        // Small floating feedback toast pill (e.g., favorite added/removed, recording status)
        AnimatedVisibility(
            visible = !isInPipMode && toastText != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(bottom = 112.dp, start = 24.dp, end = 24.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = Color(0xDD1A1D24),
                border = BorderStroke(1.dp, Color(0x55FFFFFF)),
                modifier = Modifier.testTag("player_feedback_toast")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = toastText.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = Color.White
                    )
                }
            }
        }

        // Bottom 4 frameless colored buttons in exact remote order:
        // Rouge = Enregistrer | Vert = Multi-fenêtres | Jaune = Favoris | Bleu = Liste
        AnimatedVisibility(
            visible = !isInPipMode && showOverlay && currentChannel != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(BottomHudScrim)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val ch = currentChannel!!
                    val isRec = recordingProgress != null

                    // 1. Rouge = Enregistrer
                    TransparentColoredButton(
                        icon = Icons.Rounded.FiberManualRecord,
                        label = if (isRec) stringResource(R.string.overlay_stop_rec) else stringResource(R.string.overlay_rec),
                        remoteColor = RemoteRed,
                        testTag = "overlay_rec_button",
                        modifier = Modifier.focusRequester(firstOverlayFocusRequester),
                        onClick = {
                            onToggleRecording(ch)
                            overlayInteractionTick++
                        }
                    )

                    // 2. Vert = Multi-fenêtres
                    TransparentColoredButton(
                        icon = Icons.Rounded.GridView,
                        label = stringResource(R.string.overlay_multi),
                        remoteColor = RemoteGreen,
                        testTag = "overlay_multi_button",
                        onClick = {
                            childNavigationActive = true
                            showOverlay = false
                            onOpenMultiView(ch.id)
                        }
                    )

                    // 3. Jaune = Favoris
                    TransparentColoredButton(
                        icon = if (isCurrentFavorite) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                        label = if (isCurrentFavorite) "Retirer" else stringResource(R.string.nav_favorites),
                        remoteColor = RemoteYellow,
                        testTag = "overlay_fav_button",
                        onClick = {
                            onToggleFavorite(ch)
                            overlayInteractionTick++
                        }
                    )

                    // 4. Bleu = Liste
                    TransparentColoredButton(
                        icon = Icons.AutoMirrored.Rounded.List,
                        label = stringResource(R.string.overlay_list),
                        remoteColor = RemoteBlue,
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
        var filteredChannels by remember { mutableStateOf<List<IndexedValue<ChannelEntity>>>(emptyList()) }

        LaunchedEffect(channels, pickerQuery) {
            if (pickerQuery.isNotBlank()) delay(100L)
            filteredChannels = withContext(Dispatchers.Default) {
                val q = pickerQuery.trim()
                if (q.isEmpty()) {
                    channels.withIndex().take(250)
                } else {
                    channels.asSequence()
                        .withIndex()
                        .filter { (_, ch) ->
                            ch.name.contains(q, ignoreCase = true) ||
                                ch.groupTitle.contains(q, ignoreCase = true)
                        }
                        .take(250)
                        .toList()
                }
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
                        itemsIndexed(filteredChannels, key = { _, item -> item.value.id }) { _, item ->
                            val realIdx = item.index
                            val ch = item.value
                            val selected = realIdx == currentIndex
                            Surface(
                                onClick = {
                                    goToIndex(realIdx)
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
private fun TransparentColoredButton(
    icon: ImageVector,
    label: String,
    remoteColor: Color,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (isFocused) Color(0x28FFFFFF) else Color.Transparent,
        border = null,
        modifier = modifier
            .onFocusChanged { isFocused = it.isFocused }
            .testTag(testTag)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = remoteColor,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.height(5.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(remoteColor, CircleShape)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge.copy(shadow = LabelTextShadow),
                    color = remoteColor,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Box(
                modifier = Modifier
                    .width(24.dp)
                    .height(2.5.dp)
                    .background(
                        if (isFocused) remoteColor else Color.Transparent,
                        RoundedCornerShape(2.dp)
                    )
            )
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
