package com.example.ui.screens

import android.view.KeyEvent
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultAllocator
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.R
import com.example.data.AppSettings
import com.example.data.ChannelEntity
import com.example.data.NetworkClient
import com.example.ui.theme.BroadcastBlue
import com.example.ui.theme.CinemaBackground
import com.example.ui.theme.CinemaSurface
import com.example.ui.theme.CinemaSurfaceVariant
import com.example.ui.theme.RecordingRed
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.delay

@Composable
fun MultiViewScreen(
    initialSeedChannels: List<ChannelEntity>,
    initialChannelId: Long,
    windowCount: Int,
    settings: AppSettings,
    onSearchChannels: suspend (String) -> List<ChannelEntity>,
    onRegisterKeyHandler: (((KeyEvent) -> Boolean)?) -> Unit,
    onOpenFullscreen: (ChannelEntity) -> Unit,
    onBack: () -> Unit
) {
    val count = windowCount.coerceIn(2, 4)
    val maxW = if (count >= 3) 640 else 960
    val maxH = if (count >= 3) 360 else 540

    val slotChannels = remember(initialChannelId, count) {
        mutableStateListOf<ChannelEntity?>(null, null, null, null)
    }
    var zapPool by remember { mutableStateOf(initialSeedChannels) }

    LaunchedEffect(initialSeedChannels, initialChannelId, count) {
        if (initialSeedChannels.isNotEmpty() && slotChannels.take(count).all { it == null }) {
            for (slot in 0 until count) {
                slotChannels[slot] = initialSeedChannels.getOrNull(slot % initialSeedChannels.size)
            }
        }
        if (zapPool.size <= 4) {
            val loaded = onSearchChannels("")
            if (loaded.isNotEmpty()) {
                zapPool = loaded
            }
        }
    }

    var activeAudioSlot by remember { mutableIntStateOf(0) }
    var pickingForSlot by remember { mutableStateOf<Int?>(null) }
    var optionsForSlot by remember { mutableStateOf<Int?>(null) }

    fun zapActiveSlot(delta: Int) {
        val pool = zapPool
        if (pool.isEmpty()) return
        val slot = activeAudioSlot.coerceIn(0, count - 1)
        val current = slotChannels[slot]
        val curIdx = if (current != null) pool.indexOfFirst { it.id == current.id } else -1
        val nextIdx = if (curIdx < 0) 0 else (((curIdx + delta) % pool.size) + pool.size) % pool.size
        slotChannels[slot] = pool[nextIdx]
    }

    val latestKeyHandler by rememberUpdatedState<(KeyEvent) -> Boolean> { event ->
        if (pickingForSlot != null || optionsForSlot != null || event.action != KeyEvent.ACTION_DOWN) {
            return@rememberUpdatedState false
        }
        when (event.keyCode) {
            KeyEvent.KEYCODE_CHANNEL_UP, KeyEvent.KEYCODE_PAGE_UP -> {
                zapActiveSlot(1)
                true
            }
            KeyEvent.KEYCODE_CHANNEL_DOWN, KeyEvent.KEYCODE_PAGE_DOWN -> {
                zapActiveSlot(-1)
                true
            }
            else -> false
        }
    }

    DisposableEffect(Unit) {
        onRegisterKeyHandler { event -> latestKeyHandler(event) }
        onDispose { onRegisterKeyHandler(null) }
    }

    Scaffold(
        containerColor = CinemaBackground,
        contentWindowInsets = WindowInsets.safeDrawing
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("multiview_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.action_back),
                        tint = TextPrimary
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${stringResource(R.string.multi_view_title)} ($count fenêtres)",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary
                    )
                    Text(
                        text = stringResource(R.string.multi_view_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            when (count) {
                2 -> {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        for (slot in 0 until 2) {
                            MultiViewTile(
                                slotIndex = slot,
                                channel = slotChannels[slot],
                                isAudioActive = activeAudioSlot == slot,
                                maxVideoWidth = maxW,
                                maxVideoHeight = maxH,
                                settings = settings,
                                onSelectAudio = { activeAudioSlot = slot },
                                onChangeChannel = { pickingForSlot = slot },
                                onLongOptions = { optionsForSlot = slot },
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                            )
                        }
                    }
                }
                3 -> {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            for (slot in 0 until 2) {
                                MultiViewTile(
                                    slotIndex = slot,
                                    channel = slotChannels[slot],
                                    isAudioActive = activeAudioSlot == slot,
                                    maxVideoWidth = maxW,
                                    maxVideoHeight = maxH,
                                    settings = settings,
                                    onSelectAudio = { activeAudioSlot = slot },
                                    onChangeChannel = { pickingForSlot = slot },
                                    onLongOptions = { optionsForSlot = slot },
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                )
                            }
                        }
                        MultiViewTile(
                            slotIndex = 2,
                            channel = slotChannels[2],
                            isAudioActive = activeAudioSlot == 2,
                            maxVideoWidth = maxW,
                            maxVideoHeight = maxH,
                            settings = settings,
                            onSelectAudio = { activeAudioSlot = 2 },
                            onChangeChannel = { pickingForSlot = 2 },
                            onLongOptions = { optionsForSlot = 2 },
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        )
                    }
                }
                else -> {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            for (slot in 0 until 2) {
                                MultiViewTile(
                                    slotIndex = slot,
                                    channel = slotChannels[slot],
                                    isAudioActive = activeAudioSlot == slot,
                                    maxVideoWidth = maxW,
                                    maxVideoHeight = maxH,
                                    settings = settings,
                                    onSelectAudio = { activeAudioSlot = slot },
                                    onChangeChannel = { pickingForSlot = slot },
                                    onLongOptions = { optionsForSlot = slot },
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                )
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            for (slot in 2 until 4) {
                                MultiViewTile(
                                    slotIndex = slot,
                                    channel = slotChannels[slot],
                                    isAudioActive = activeAudioSlot == slot,
                                    maxVideoWidth = maxW,
                                    maxVideoHeight = maxH,
                                    settings = settings,
                                    onSelectAudio = { activeAudioSlot = slot },
                                    onChangeChannel = { pickingForSlot = slot },
                                    onLongOptions = { optionsForSlot = slot },
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    optionsForSlot?.let { slot ->
        val ch = slotChannels[slot]
        AlertDialog(
            onDismissRequest = { optionsForSlot = null },
            title = { Text(ch?.name ?: "Fenêtre vide") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    MultiTileOptionRow(
                        icon = Icons.Rounded.SwapHoriz,
                        label = "Choisir une chaîne",
                        onClick = {
                            optionsForSlot = null
                            pickingForSlot = slot
                        }
                    )
                    MultiTileOptionRow(
                        icon = Icons.AutoMirrored.Rounded.VolumeUp,
                        label = "Activer le son",
                        onClick = {
                            activeAudioSlot = slot
                            optionsForSlot = null
                        }
                    )
                    MultiTileOptionRow(
                        icon = Icons.Rounded.Close,
                        label = "Retirer la chaîne",
                        tint = RecordingRed,
                        onClick = {
                            slotChannels[slot] = null
                            optionsForSlot = null
                        }
                    )
                    if (ch != null) {
                        MultiTileOptionRow(
                            icon = Icons.Rounded.Fullscreen,
                            label = "Plein écran",
                            tint = BroadcastBlue,
                            onClick = {
                                optionsForSlot = null
                                onOpenFullscreen(ch)
                            }
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { optionsForSlot = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    pickingForSlot?.let { slot ->
        var query by remember { mutableStateOf("") }
        var filtered by remember { mutableStateOf(zapPool) }

        LaunchedEffect(query) {
            if (query.isNotBlank()) delay(120L)
            filtered = onSearchChannels(query)
        }

        AlertDialog(
            onDismissRequest = { pickingForSlot = null },
            title = { Text("Fenêtre ${slot + 1} — Choisir une chaîne") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text(stringResource(R.string.search_channel_hint)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(280.dp)
                    ) {
                        items(filtered, key = { it.id }) { ch ->
                            Surface(
                                onClick = {
                                    slotChannels[slot] = ch
                                    activeAudioSlot = slot
                                    pickingForSlot = null
                                },
                                shape = RoundedCornerShape(10.dp),
                                color = CinemaSurfaceVariant,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        text = ch.name,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = ch.groupTitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { pickingForSlot = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun MultiTileOptionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color = TextPrimary,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = CinemaSurfaceVariant,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(14.dp)
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = tint)
            Spacer(modifier = Modifier.width(12.dp))
            Text(text = label, color = tint)
        }
    }
}

@kotlin.OptIn(ExperimentalFoundationApi::class)
@OptIn(UnstableApi::class)
@Composable
private fun MultiViewTile(
    slotIndex: Int,
    channel: ChannelEntity?,
    isAudioActive: Boolean,
    maxVideoWidth: Int,
    maxVideoHeight: Int,
    settings: AppSettings,
    onSelectAudio: () -> Unit,
    onChangeChannel: () -> Unit,
    onLongOptions: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var isFocused by remember { mutableStateOf(false) }

    val player = remember(maxVideoWidth, maxVideoHeight) {
        val loadControl = DefaultLoadControl.Builder()
            .setAllocator(DefaultAllocator(true, C.DEFAULT_BUFFER_SEGMENT_SIZE))
            .setBufferDurationsMs(1200, 3500, 600, 1200)
            .setTargetBufferBytes(2 * 1024 * 1024)
            .setPrioritizeTimeOverSizeThresholds(false)
            .setBackBuffer(0, false)
            .build()

        ExoPlayer.Builder(context)
            .setLoadControl(loadControl)
            .setRenderersFactory(DefaultRenderersFactory(context).setEnableDecoderFallback(true))
            .build().apply {
                trackSelectionParameters = trackSelectionParameters.buildUpon()
                    .setMaxVideoSize(maxVideoWidth, maxVideoHeight)
                    .build()
            }
    }

    DisposableEffect(player) {
        onDispose { player.release() }
    }

    LaunchedEffect(isAudioActive) {
        player.volume = if (isAudioActive) 1f else 0f
    }

    LaunchedEffect(channel?.id, settings.customUserAgent) {
        if (channel == null) {
            player.stop()
            player.clearMediaItems()
        } else {
            val headers = buildMap {
                put("User-Agent", channel.userAgent ?: settings.customUserAgent)
                if (!channel.referrer.isNullOrBlank()) {
                    put("Referer", channel.referrer)
                }
            }
            val dataSourceFactory = OkHttpDataSource.Factory(NetworkClient.okHttp)
                .setDefaultRequestProperties(headers)
            val source = DefaultMediaSourceFactory(dataSourceFactory)
                .createMediaSource(MediaItem.fromUri(channel.streamUrl))
            player.setMediaSource(source)
            player.volume = if (isAudioActive) 1f else 0f
            player.prepare()
            player.playWhenReady = true
        }
    }

    val borderColor = when {
        isFocused -> Color.White
        isAudioActive -> BroadcastBlue
        else -> Color(0xFF2B2F38)
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = CinemaSurface,
        border = BorderStroke(if (isFocused || isAudioActive) 3.dp else 1.dp, borderColor),
        modifier = modifier
            .onFocusChanged {
                isFocused = it.isFocused
                if (it.isFocused) {
                    onSelectAudio()
                }
            }
            .clip(RoundedCornerShape(14.dp))
            .combinedClickable(
                onClick = {
                    if (channel == null || isAudioActive) {
                        onChangeChannel()
                    } else {
                        onSelectAudio()
                    }
                },
                onLongClick = onLongOptions
            )
            .testTag("multiview_tile_$slotIndex")
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (channel != null) {
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            this.player = player
                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                            useController = false
                            isFocusable = false
                            isFocusableInTouchMode = false
                            descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                            keepScreenOn = settings.keepScreenOn
                        }
                    },
                    update = { pv ->
                        if (pv.player !== player) pv.player = player
                        pv.keepScreenOn = settings.keepScreenOn
                    },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        tint = TextSecondary,
                        modifier = Modifier.size(32.dp)
                    )
                    Text(
                        text = "Choisir une chaîne",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Color(0xB3000000))
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (isAudioActive) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                        contentDescription = null,
                        tint = if (isAudioActive) BroadcastBlue else TextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = channel?.name ?: "Fenêtre ${slotIndex + 1}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onLongOptions,
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "Options de la fenêtre ${slotIndex + 1}",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
