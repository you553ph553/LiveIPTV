package com.example.ui.components

import android.view.KeyEvent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.data.ChannelEntity
import com.example.player.LivePreviewStore
import com.example.ui.screens.ChannelThumbBox
import com.example.ui.theme.LocalAppColors

private val TileShape = RoundedCornerShape(18.dp)

/**
 * Cinema-grade TV Leanback channel tile engineered for deterministic single-stop D-pad
 * navigation (no nested focusables). Full-bleed 16:9 stage with smooth spring zoom,
 * luminous focus ring, translucent number/live pills, and play indicator reveal.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LeanbackChannelCard(
    channelNumber: Int,
    channel: ChannelEntity,
    showLogos: Boolean,
    isLiveActive: Boolean = false,
    modifier: Modifier = Modifier,
    onFocused: () -> Unit = {},
    onClick: () -> Unit,
    onLongClick: () -> Unit = {},
    onQuickFavorite: (() -> Unit)? = null,
    onQuickRecord: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val palette = LocalAppColors.current
    val previewVersion by LivePreviewStore.previewVersion.collectAsStateWithLifecycle()
    val previewFile = remember(channel.id, channel.name, previewVersion) {
        LivePreviewStore.getPreviewFile(context, channel.id, channel.name)
    }
    var isFocused by remember { mutableStateOf(false) }

    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.045f else 1f,
        animationSpec = spring(
            dampingRatio = 0.78f,
            stiffness = Spring.StiffnessMedium
        ),
        label = "leanbackTileScale"
    )

    val border = remember(isFocused, isLiveActive, palette.focusBorder, palette.broadcastBlue, palette.outlineSubtle, palette.isDark) {
        when {
            isFocused -> BorderStroke(2.dp, palette.focusBorder)
            isLiveActive -> BorderStroke(1.5.dp, palette.broadcastBlue)
            else -> BorderStroke(1.dp, palette.outlineSubtle.copy(alpha = if (palette.isDark) 0.55f else 0.85f))
        }
    }

    val stageBrush = remember(isFocused, palette.stageFocusedCenter, palette.stageFocusedEdge, palette.stageIdleTop, palette.stageIdleBottom) {
        if (isFocused) {
            Brush.radialGradient(colors = listOf(palette.stageFocusedCenter, palette.stageFocusedEdge))
        } else {
            Brush.verticalGradient(colors = listOf(palette.stageIdleTop, palette.stageIdleBottom))
        }
    }

    val cardColor = when {
        isFocused -> palette.surfaceElevated
        isLiveActive -> palette.broadcastBlueDeep
        else -> palette.surface
    }

    Surface(
        shape = TileShape,
        color = cardColor,
        border = border,
        modifier = modifier
            .fillMaxWidth()
            .zIndex(if (isFocused) 3f else 0f)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(
                elevation = if (isFocused) 20.dp else if (palette.isDark) 0.dp else 4.dp,
                shape = TileShape,
                ambientColor = if (isFocused) palette.broadcastBlue.copy(alpha = 0.45f) else Color.Black.copy(alpha = 0.14f),
                spotColor = if (isFocused) palette.broadcastBlue.copy(alpha = 0.45f) else Color.Black.copy(alpha = 0.14f)
            )
            .onFocusChanged { state ->
                isFocused = state.isFocused
                if (state.isFocused) onFocused()
            }
            .onPreviewKeyEvent { keyEvent ->
                val native = keyEvent.nativeKeyEvent
                if (native.action == KeyEvent.ACTION_DOWN && native.repeatCount == 0) {
                    when (native.keyCode) {
                        KeyEvent.KEYCODE_MENU,
                        KeyEvent.KEYCODE_INFO -> {
                            onLongClick()
                            return@onPreviewKeyEvent true
                        }
                        KeyEvent.KEYCODE_PROG_YELLOW -> {
                            if (onQuickFavorite != null) {
                                onQuickFavorite()
                                return@onPreviewKeyEvent true
                            }
                        }
                        KeyEvent.KEYCODE_PROG_RED -> {
                            if (onQuickRecord != null) {
                                onQuickRecord()
                                return@onPreviewKeyEvent true
                            }
                        }
                    }
                }
                false
            }
            .clip(TileShape)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .testTag("channel_card_${channel.id}")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Full-bleed 16:9 cinema stage with real live frame preview when available
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .background(stageBrush)
            ) {
                if (previewFile != null && previewFile.exists()) {
                    val previewReq = rememberPreviewImageRequest(previewFile, previewVersion)
                    AsyncImage(
                        model = previewReq,
                        contentDescription = channel.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.16f))
                    )
                    if (showLogos) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xF5FFFFFF),
                            shadowElevation = 6.dp,
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(8.dp)
                                .size(width = 56.dp, height = 32.dp)
                        ) {
                            ChannelThumbBox(
                                logoUrl = channel.logoUrl,
                                channelName = channel.name,
                                channelGroup = channel.groupTitle,
                                tvgId = channel.tvgId,
                                containerColor = Color.Transparent,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(3.dp)
                            )
                        }
                    }
                } else {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xF5F8FAFC))
                    ) {
                        ChannelThumbBox(
                            logoUrl = if (showLogos) channel.logoUrl else null,
                            channelName = if (showLogos) channel.name else null,
                            channelGroup = if (showLogos) channel.groupTitle else null,
                            tvgId = if (showLogos) channel.tvgId else null,
                            containerColor = Color.Transparent,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }

                // Soft bottom vignette for crisp contrast with badges
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(38.dp)
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.34f))
                            )
                        )
                )

                // Top-left frosted channel number + live indicator
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = palette.badgeScrim,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        if (isLiveActive) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .background(palette.liveEmerald, CircleShape)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                        }
                        Text(
                            text = "%02d".format(channelNumber),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = when {
                                isLiveActive -> palette.liveEmerald
                                isFocused -> palette.broadcastBlue
                                else -> Color.White
                            }
                        )
                    }
                }

                // Top-right favorite star badge
                if (channel.isFavorite) {
                    Surface(
                        shape = CircleShape,
                        color = palette.badgeScrim,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Star,
                            contentDescription = "Favori",
                            tint = Color(0xFFFBBF24),
                            modifier = Modifier
                                .padding(5.dp)
                                .size(13.dp)
                        )
                    }
                }

                // Bottom-right play pill reveal on focus
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                ) {
                    androidx.compose.animation.AnimatedVisibility(
                        visible = isFocused,
                        enter = fadeIn() + scaleIn(initialScale = 0.72f),
                        exit = fadeOut() + scaleOut(targetScale = 0.72f)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = palette.broadcastBlue,
                            shadowElevation = 6.dp,
                            modifier = Modifier.size(30.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    tint = palette.onPrimaryAction,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Clean caption footer
            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Text(
                    text = channel.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (isFocused) FontWeight.Bold else FontWeight.SemiBold,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (isLiveActive) "En direct • ${channel.groupTitle}" else channel.groupTitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = when {
                        isLiveActive -> palette.liveEmerald
                        isFocused -> palette.textPrimary.copy(alpha = 0.85f)
                        else -> palette.textSecondary
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
