package com.example.ui.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.example.R
import com.example.data.ChannelEntity
import com.example.data.SnrtChannels
import com.example.ui.screens.ChannelThumbBox
import com.example.ui.screens.SnrtChannelBadge
import com.example.ui.theme.LocalAppColors
import java.io.File

private val LauncherTileShape = RoundedCornerShape(18.dp)
private val LauncherLogoTileShape = RoundedCornerShape(20.dp)

@Composable
fun rememberPreviewImageRequest(previewFile: File?, previewVersion: Long): ImageRequest? {
    val context = LocalContext.current
    val stamp = previewFile?.lastModified() ?: 0L
    val path = previewFile?.absolutePath
    return remember(path, stamp, previewVersion) {
        if (previewFile == null || !previewFile.exists()) return@remember null
        ImageRequest.Builder(context)
            .data(previewFile)
            .memoryCacheKey("${path}_${stamp}")
            .diskCachePolicy(CachePolicy.DISABLED)
            .crossfade(true)
            .build()
    }
}

/**
 * Full-bleed Google TV / Android TV Launcher ambient hero backdrop.
 * Renders the real captured live stream frame for the focused or last watched channel,
 * crossfading gracefully and blending seamlessly into the page background below.
 */
@Composable
fun LauncherAmbientHero(
    kicker: String,
    title: String,
    subtitle: String,
    logoUrl: String?,
    logoChannelName: String?,
    logoGroup: String?,
    logoTvgId: String?,
    previewFile: File?,
    previewVersion: Long,
    hasChannel: Boolean,
    showLogos: Boolean,
    hasRealSnapshot: Boolean,
    onPrimaryAction: () -> Unit,
    onOpenAllChannels: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalAppColors.current
    var btnFocused by remember { mutableStateOf(false) }
    var gridBtnFocused by remember { mutableStateOf(false) }

    val primaryScale by animateFloatAsState(
        targetValue = if (btnFocused) 1.05f else 1f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium),
        label = "launcher_hero_primary_scale"
    )
    val secondaryScale by animateFloatAsState(
        targetValue = if (gridBtnFocused) 1.05f else 1f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium),
        label = "launcher_hero_secondary_scale"
    )

    val snapshotKey = remember(previewFile?.absolutePath, previewFile?.lastModified(), previewVersion) {
        if (previewFile != null && previewFile.exists()) {
            "${previewFile.absolutePath}_${previewFile.lastModified()}"
        } else {
            "fallback_aurora"
        }
    }

    val leftScrim = remember(palette.background, palette.isDark) {
        val solid = if (palette.isDark) palette.background else Color(0xFF0A1120)
        Brush.horizontalGradient(
            0.0f to solid.copy(alpha = if (palette.isDark) 0.96f else 0.88f),
            0.40f to solid.copy(alpha = if (palette.isDark) 0.82f else 0.68f),
            0.70f to solid.copy(alpha = 0.28f),
            1.0f to Color.Transparent
        )
    }

    val bottomFade = remember(palette.background) {
        Brush.verticalGradient(
            0.0f to Color.Black.copy(alpha = 0.22f),
            0.48f to Color.Transparent,
            0.78f to palette.background.copy(alpha = 0.68f),
            1.0f to palette.background
        )
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(292.dp)
            .clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp))
    ) {
        val isCompact = maxWidth < 600.dp

        // Crossfaded real live-stream still frame or aurora fallback
        Crossfade(
            targetState = snapshotKey,
            animationSpec = tween(durationMillis = 480),
            label = "hero_snapshot_crossfade",
            modifier = Modifier.fillMaxSize()
        ) { key ->
            if (key != "fallback_aurora" && previewFile != null) {
                val req = rememberPreviewImageRequest(previewFile, previewVersion)
                AsyncImage(
                    model = req,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Image(
                    painter = painterResource(id = R.drawable.img_hero_backdrop_1797761958183),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        // Smooth ambient fade scrims (Google TV style)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(leftScrim)
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(bottomFade)
        )

        // Foreground editorial block
        Column(
            verticalArrangement = Arrangement.Bottom,
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start = if (isCompact) 20.dp else 28.dp,
                    end = if (isCompact) 20.dp else 32.dp,
                    top = 20.dp,
                    bottom = 30.dp
                )
        ) {
            // Top subtle status pill
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color(0x99060D1B),
                    border = BorderStroke(
                        1.dp,
                        if (hasRealSnapshot) Color(0x8834D399) else Color(0x6656A8FF)
                    )
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .background(
                                    if (hasRealSnapshot) Color(0xFF34D399) else Color(0xFF56A8FF),
                                    CircleShape
                                )
                        )
                        Text(
                            text = if (hasRealSnapshot) "APERÇU EN DIRECT" else kicker,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp,
                            color = Color.White
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Real channel logo plate + bold launcher title
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (hasChannel && showLogos) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xF5F8FAFC),
                        shadowElevation = 10.dp,
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.65f)),
                        modifier = Modifier.size(
                            width = if (isCompact) 72.dp else 94.dp,
                            height = if (isCompact) 48.dp else 58.dp
                        )
                    ) {
                        ChannelThumbBox(
                            logoUrl = logoUrl,
                            channelName = logoChannelName,
                            channelGroup = logoGroup,
                            tvgId = logoTvgId,
                            containerColor = Color.Transparent,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                        )
                    }
                }

                Column(
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = title,
                        style = if (isCompact) {
                            MaterialTheme.typography.headlineMedium
                        } else {
                            MaterialTheme.typography.displaySmall
                        },
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFFE0E8F5),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Action pills (clean Google TV layout)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = onPrimaryAction,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (btnFocused) Color(0xFF56A8FF) else Color.White,
                        contentColor = Color(0xFF060B14)
                    ),
                    shape = RoundedCornerShape(999.dp),
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 0.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .graphicsLayer {
                            scaleX = primaryScale
                            scaleY = primaryScale
                        }
                        .onFocusChanged { btnFocused = it.isFocused }
                        .testTag("hero_action_button")
                ) {
                    Icon(
                        imageVector = if (hasChannel) Icons.Rounded.PlayArrow else AppIcons.AddLink,
                        contentDescription = null,
                        modifier = Modifier.size(21.dp)
                    )
                    Spacer(modifier = Modifier.width(7.dp))
                    Text(
                        text = if (hasChannel) stringResource(R.string.hero_play) else stringResource(R.string.action_add),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (hasChannel) {
                    Surface(
                        onClick = onOpenAllChannels,
                        shape = RoundedCornerShape(999.dp),
                        color = if (gridBtnFocused) Color.White else Color(0x52121A2A),
                        border = BorderStroke(
                            if (gridBtnFocused) 2.dp else 1.dp,
                            if (gridBtnFocused) Color.White else Color.White.copy(alpha = 0.28f)
                        ),
                        modifier = Modifier
                            .height(48.dp)
                            .graphicsLayer {
                                scaleX = secondaryScale
                                scaleY = secondaryScale
                            }
                            .onFocusChanged { gridBtnFocused = it.isFocused }
                            .testTag("hero_grid_button")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 20.dp)
                        ) {
                            Icon(
                                imageVector = AppIcons.Tv,
                                contentDescription = null,
                                tint = if (gridBtnFocused) Color(0xFF060B14) else Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(7.dp))
                            Text(
                                text = "Toutes les chaînes",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = if (gridBtnFocused) Color(0xFF060B14) else Color.White,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Logo-first Android TV app-row tile for the Maroc bouquet.
 * Highlights the real channel logo cleanly on a frosted pearl plate over its brand gradient.
 */
@Composable
fun LauncherSnrtLogoTile(
    channel: SnrtChannels.SnrtChannel,
    showLogos: Boolean,
    hasSnapshot: Boolean,
    onFocused: () -> Unit,
    onClick: () -> Unit
) {
    val palette = LocalAppColors.current
    var isFocused by remember { mutableStateOf(false) }

    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.07f else 1f,
        animationSpec = spring(dampingRatio = 0.76f, stiffness = Spring.StiffnessMedium),
        label = "launcher_snrt_tile_scale"
    )

    Column(
        horizontalAlignment = Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .width(172.dp)
            .zIndex(if (isFocused) 3f else 0f)
    ) {
        Surface(
            onClick = onClick,
            shape = LauncherLogoTileShape,
            color = palette.surface,
            border = BorderStroke(
                if (isFocused) 2.5.dp else 1.dp,
                if (isFocused) palette.focusBorder else palette.outlineSubtle.copy(alpha = if (palette.isDark) 0.45f else 0.75f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 10f)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .shadow(
                    elevation = if (isFocused) 22.dp else if (palette.isDark) 6.dp else 4.dp,
                    shape = LauncherLogoTileShape,
                    ambientColor = if (isFocused) palette.broadcastBlue.copy(alpha = 0.45f) else Color.Black.copy(alpha = 0.16f),
                    spotColor = if (isFocused) palette.broadcastBlue.copy(alpha = 0.45f) else Color.Black.copy(alpha = 0.16f)
                )
                .onFocusChanged {
                    isFocused = it.isFocused
                    if (it.isFocused) onFocused()
                }
                .testTag("home_snrt_${channel.id}")
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                SnrtChannelBadge(
                    channel = channel,
                    showLogos = showLogos,
                    modifier = Modifier.fillMaxSize()
                )

                // Crisp live dot badge
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = palette.badgeScrim,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(7.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .background(Color(0xFF34D399), CircleShape)
                        )
                        Text(
                            text = if (hasSnapshot) "APERÇU" else "LIVE",
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp)
        ) {
            Text(
                text = channel.name,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (isFocused) FontWeight.Bold else FontWeight.Medium,
                color = if (isFocused) palette.textPrimary else palette.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (isFocused) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = palette.broadcastBlue,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

/**
 * Android TV "Continue Watching" / channel card.
 * When [previewFile] exists and [preferSnapshot] is true, displays the real captured
 * live video frame with the channel logo badge overlaid in the bottom-left corner.
 */
@Composable
fun LauncherChannelCard(
    channel: ChannelEntity,
    showLogos: Boolean,
    previewFile: File?,
    previewVersion: Long,
    preferSnapshot: Boolean = false,
    cardWidthDp: Int = 228,
    onFocused: () -> Unit,
    onClick: () -> Unit
) {
    val palette = LocalAppColors.current
    var isFocused by remember { mutableStateOf(false) }

    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.055f else 1f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium),
        label = "launcher_channel_card_scale"
    )

    val hasSnapshot = previewFile != null && previewFile.exists()
    val useSnapshot = preferSnapshot && hasSnapshot

    val stageBrush = remember(palette.stageIdleTop, palette.stageIdleBottom, palette.isDark) {
        if (palette.isDark) {
            Brush.verticalGradient(listOf(palette.stageIdleTop, palette.stageIdleBottom))
        } else {
            Brush.verticalGradient(listOf(Color(0xFFF6F8FC), Color(0xFFE7EDF6)))
        }
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .width(cardWidthDp.dp)
            .zIndex(if (isFocused) 3f else 0f)
    ) {
        Surface(
            shape = LauncherTileShape,
            color = if (isFocused) palette.surfaceElevated else palette.surface,
            border = BorderStroke(
                if (isFocused) 2.5.dp else 1.dp,
                if (isFocused) palette.focusBorder else palette.outlineSubtle.copy(alpha = if (palette.isDark) 0.50f else 0.80f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .shadow(
                    elevation = if (isFocused) 22.dp else if (palette.isDark) 4.dp else 4.dp,
                    shape = LauncherTileShape,
                    ambientColor = if (isFocused) palette.broadcastBlue.copy(alpha = 0.42f) else Color.Black.copy(alpha = 0.14f),
                    spotColor = if (isFocused) palette.broadcastBlue.copy(alpha = 0.42f) else Color.Black.copy(alpha = 0.14f)
                )
                .onFocusChanged {
                    isFocused = it.isFocused
                    if (it.isFocused) onFocused()
                }
                .clip(LauncherTileShape)
                .clickable(onClick = onClick)
                .testTag("home_channel_card_${channel.id}")
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(stageBrush)
            ) {
                if (useSnapshot) {
                    val req = rememberPreviewImageRequest(previewFile, previewVersion)
                    AsyncImage(
                        model = req,
                        contentDescription = channel.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    // Bottom dark vignette for overlaid logo badge legibility
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .align(Alignment.BottomCenter)
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Transparent, Color(0xCC060C18))
                                )
                            )
                    )
                    // Overlaid real logo badge bottom-left
                    if (showLogos) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xF5FFFFFF),
                            shadowElevation = 6.dp,
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(10.dp)
                                .size(width = 58.dp, height = 34.dp)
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
                    // Top-left live snapshot indicator
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color(0xAA070E1C),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .background(Color(0xFF34D399), CircleShape)
                            )
                            Text(
                                text = "DERNIÈRE VUE",
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }
                } else {
                    // Clean logo-first Android TV card with frosted white plate
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(14.dp)
                            .clip(RoundedCornerShape(14.dp))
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
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }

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
                                .size(12.dp)
                        )
                    }
                }

                // Bottom-right play pill reveal on focus
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(10.dp)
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
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        Column(
            verticalArrangement = Arrangement.spacedBy(1.dp),
            modifier = Modifier.padding(horizontal = 4.dp)
        ) {
            Text(
                text = channel.name,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = if (isFocused) FontWeight.Bold else FontWeight.SemiBold,
                color = if (isFocused) palette.textPrimary else palette.textPrimary.copy(alpha = 0.90f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = channel.groupTitle,
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * End-of-row "Tout voir" card matching the Android TV Launcher row height.
 */
@Composable
fun LauncherSeeAllCard(
    totalCount: Int,
    onClick: () -> Unit
) {
    val palette = LocalAppColors.current
    var isFocused by remember { mutableStateOf(false) }

    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.05f else 1f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium),
        label = "launcher_see_all_scale"
    )

    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .width(172.dp)
            .zIndex(if (isFocused) 2f else 0f)
    ) {
        Surface(
            onClick = onClick,
            shape = LauncherTileShape,
            color = if (isFocused) palette.broadcastBlue else palette.surfaceVariant,
            border = BorderStroke(
                if (isFocused) 2.dp else 1.dp,
                if (isFocused) palette.focusBorder else palette.outlineSubtle.copy(alpha = 0.7f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .onFocusChanged { isFocused = it.isFocused }
                .testTag("unified_all_channels_card")
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = "Toutes les chaînes",
                    tint = if (isFocused) palette.onPrimaryAction else palette.broadcastBlue,
                    modifier = Modifier.size(28.dp)
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Tout voir",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (isFocused) palette.onPrimaryAction else palette.textPrimary
                )
                if (totalCount > 0) {
                    Text(
                        text = "$totalCount chaînes",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isFocused) palette.onPrimaryAction.copy(alpha = 0.85f) else palette.textSecondary
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(2.dp))
    }
}
