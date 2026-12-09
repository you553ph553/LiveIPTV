package com.example.ui.screens

import androidx.annotation.OptIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.R
import com.example.data.AppSettings
import com.example.data.ChannelEntity
import com.example.ui.theme.BroadcastBlue
import com.example.ui.theme.CinemaBackground
import com.example.ui.theme.CinemaSurface
import com.example.ui.theme.CinemaSurfaceVariant
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

@Composable
fun MultiViewScreen(
    allChannels: List<ChannelEntity>,
    initialChannelId: Long,
    settings: AppSettings,
    onBack: () -> Unit
) {
    val slotChannels = remember(allChannels, initialChannelId) {
        val list = mutableStateListOf<ChannelEntity?>(null, null, null, null)
        if (allChannels.isNotEmpty()) {
            val firstIdx = allChannels.indexOfFirst { it.id == initialChannelId }.coerceAtLeast(0)
            for (slot in 0 until 4) {
                if (slot < allChannels.size) {
                    list[slot] = allChannels[(firstIdx + slot) % allChannels.size]
                }
            }
        }
        list
    }

    var activeAudioSlot by remember { mutableIntStateOf(0) }
    var pickingForSlot by remember { mutableStateOf<Int?>(null) }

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
                        text = stringResource(R.string.multi_view_title),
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

            // 2x2 Grid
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
                    MultiViewTile(
                        slotIndex = 0,
                        channel = slotChannels[0],
                        isAudioActive = activeAudioSlot == 0,
                        settings = settings,
                        onSelectAudio = { activeAudioSlot = 0 },
                        onChangeChannel = { pickingForSlot = 0 },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                    MultiViewTile(
                        slotIndex = 1,
                        channel = slotChannels[1],
                        isAudioActive = activeAudioSlot == 1,
                        settings = settings,
                        onSelectAudio = { activeAudioSlot = 1 },
                        onChangeChannel = { pickingForSlot = 1 },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MultiViewTile(
                        slotIndex = 2,
                        channel = slotChannels[2],
                        isAudioActive = activeAudioSlot == 2,
                        settings = settings,
                        onSelectAudio = { activeAudioSlot = 2 },
                        onChangeChannel = { pickingForSlot = 2 },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                    MultiViewTile(
                        slotIndex = 3,
                        channel = slotChannels[3],
                        isAudioActive = activeAudioSlot == 3,
                        settings = settings,
                        onSelectAudio = { activeAudioSlot = 3 },
                        onChangeChannel = { pickingForSlot = 3 },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                }
            }
        }
    }

    pickingForSlot?.let { slot ->
        var query by remember { mutableStateOf("") }
        val filtered = remember(allChannels, query) {
            val q = query.trim()
            if (q.isEmpty()) allChannels else allChannels.filter {
                it.name.contains(q, ignoreCase = true) || it.groupTitle.contains(q, ignoreCase = true)
            }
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

@OptIn(UnstableApi::class)
@Composable
private fun MultiViewTile(
    slotIndex: Int,
    channel: ChannelEntity?,
    isAudioActive: Boolean,
    settings: AppSettings,
    onSelectAudio: () -> Unit,
    onChangeChannel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var isFocused by remember { mutableStateOf(false) }

    val okHttpClient = remember {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    val player = remember { ExoPlayer.Builder(context).build() }

    DisposableEffect(Unit) {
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
            val dataSourceFactory = OkHttpDataSource.Factory(okHttpClient)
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
            .onFocusChanged { isFocused = it.isFocused }
            .clip(RoundedCornerShape(14.dp))
            .clickable {
                if (channel == null) {
                    onChangeChannel()
                } else if (isAudioActive) {
                    onChangeChannel()
                } else {
                    onSelectAudio()
                }
            }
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
                            keepScreenOn = settings.keepScreenOn
                        }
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

            // Tile header badge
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
                    onClick = onChangeChannel,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SwapHoriz,
                        contentDescription = "Changer la chaîne",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
