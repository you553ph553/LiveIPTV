package com.example.ui.components

import android.view.KeyEvent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import com.example.data.ChannelEntity
import com.example.ui.screens.ChannelThumbBox
import com.example.ui.theme.BroadcastBlue
import com.example.ui.theme.BroadcastBlueDeep
import com.example.ui.theme.CinemaSurface
import com.example.ui.theme.CinemaSurfaceElevated
import com.example.ui.theme.FavoriteGold
import com.example.ui.theme.LiveEmerald
import com.example.ui.theme.LocalAppColors
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

private val TileShape = RoundedCornerShape(16.dp)
private val BadgeBackdrop = Color(0xCC07090D)

/**
 * TV Leanback channel tile designed for single-stop D-pad navigation:
 * no nested focusable buttons inside the card so Left/Right/Up/Down moves
 * deterministically one channel per key press.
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
    var isFocused by remember { mutableStateOf(false) }

    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.04f else 1f,
        animationSpec = tween(durationMillis = 80),
        label = "leanbackTileScale"
    )
    val palette = LocalAppColors.current
    val focusedBorder = remember(palette.focusBorder) { BorderStroke(2.5.dp, palette.focusBorder) }
    val playingBorder = remember(palette.broadcastBlue) { BorderStroke(1.5.dp, palette.broadcastBlue) }
    val unfocusedBorder = remember(palette.outlineSubtle) { BorderStroke(1.dp, palette.outlineSubtle) }
    val stageFocusedBrush = remember(palette.stageFocusedCenter, palette.stageFocusedEdge) {
        Brush.radialGradient(colors = listOf(palette.stageFocusedCenter, palette.stageFocusedEdge))
    }
    val stageIdleBrush = remember(palette.stageIdleTop, palette.stageIdleBottom) {
        Brush.verticalGradient(colors = listOf(palette.stageIdleTop, palette.stageIdleBottom))
    }

    val cardColor = when {
        isFocused -> CinemaSurfaceElevated
        isLiveActive -> palette.broadcastBlueDeep
        else -> CinemaSurface
    }

    Surface(
        shape = TileShape,
        color = cardColor,
        border = when {
            isFocused -> focusedBorder
            isLiveActive -> playingBorder
            else -> unfocusedBorder
        },
        modifier = modifier
            .fillMaxWidth()
            .zIndex(if (isFocused) 2f else 0f)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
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
        Column(modifier = Modifier.padding(10.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(11.dp))
                    .background(if (isFocused) stageFocusedBrush else stageIdleBrush)
            ) {
                ChannelThumbBox(
                    logoUrl = if (showLogos) channel.logoUrl else null,
                    channelName = if (showLogos) channel.name else null,
                    channelGroup = if (showLogos) channel.groupTitle else null,
                    tvgId = if (showLogos) channel.tvgId else null,
                    containerColor = Color.Transparent,
                    modifier = Modifier.fillMaxSize()
                )

                // Top-left channel number + active live dot
                Surface(
                    shape = RoundedCornerShape(7.dp),
                    color = BadgeBackdrop,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    ) {
                        if (isLiveActive) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .background(LiveEmerald, CircleShape)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                        }
                        Text(
                            text = "%02d".format(channelNumber),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = when {
                                isLiveActive -> LiveEmerald
                                isFocused -> BroadcastBlue
                                else -> TextPrimary
                            }
                        )
                    }
                }

                // Top-right favorite star
                if (channel.isFavorite) {
                    Surface(
                        shape = CircleShape,
                        color = BadgeBackdrop,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Star,
                            contentDescription = "Favori",
                            tint = FavoriteGold,
                            modifier = Modifier
                                .padding(5.dp)
                                .size(13.dp)
                        )
                    }
                }

                // Bottom-right play pill when focused
                if (isFocused) {
                    Surface(
                        shape = CircleShape,
                        color = BroadcastBlue,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(7.dp)
                            .size(28.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = palette.onPrimaryAction,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(9.dp))

            Text(
                text = channel.name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = if (isFocused) FontWeight.Bold else FontWeight.SemiBold,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(2.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (isLiveActive) "En direct • ${channel.groupTitle}" else channel.groupTitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = when {
                        isLiveActive -> LiveEmerald
                        isFocused -> TextPrimary.copy(alpha = 0.85f)
                        else -> TextSecondary
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.5.dp)
                    .background(
                        color = when {
                            isFocused -> BroadcastBlue
                            isLiveActive -> BroadcastBlueDeep
                            else -> Color.Transparent
                        },
                        shape = RoundedCornerShape(2.dp)
                    )
            )
        }
    }
}
