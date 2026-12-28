package com.example.ui.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.example.data.MarocBouquetEntry
import com.example.ui.screens.BrandChannelBadge
import com.example.ui.screens.ChannelThumbBox
import com.example.ui.theme.LocalAppColors
import kotlinx.coroutines.delay
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val LauncherTileShape = RoundedCornerShape(18.dp)
private val LauncherLogoTileShape = RoundedCornerShape(20.dp)

@Immutable
data class QuickJumpPill(
    val id: String,
    val label: String,
    val badge: String? = null,
    val icon: ImageVector,
    val accent: Color,
    val testTag: String,
    val onClick: () -> Unit
)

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
 * Features a floating top wordmark + live clock bar, animated channel-colored ambient glow,
 * and crossfaded real captured live stream frame for the focused or last watched channel.
 */
@Composable
fun LauncherAmbientHero(
    kicker: String,
    qualityTag: String?,
    title: String,
    subtitle: String,
    accentColor: Color,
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
    onOpenDetails: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    primaryFocusRequester: FocusRequester? = null,
    profileFirstName: String = "",
    profilePhotoUri: String? = null,
    onProfileClick: () -> Unit = {}
) {
    val palette = LocalAppColors.current
    var btnFocused by remember { mutableStateOf(false) }
    var detailsBtnFocused by remember { mutableStateOf(false) }
    var gridBtnFocused by remember { mutableStateOf(false) }
    var clockTickMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(15_000L)
            clockTickMs = System.currentTimeMillis()
        }
    }

    val timeLabel = remember(clockTickMs / 60_000L) {
        SimpleDateFormat("HH:mm", Locale.FRANCE).format(Date(clockTickMs))
    }
    val dateLabel = remember(clockTickMs / 3_600_000L) {
        SimpleDateFormat("EEE d MMM", Locale.FRANCE)
            .format(Date(clockTickMs))
            .replaceFirstChar { it.titlecase(Locale.FRANCE) }
    }

    val animatedAccent by animateColorAsState(
        targetValue = accentColor,
        animationSpec = tween(durationMillis = 520),
        label = "hero_ambient_accent"
    )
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
        val solid = if (palette.isDark) palette.background else Color(0xFF09101E)
        Brush.horizontalGradient(
            0.0f to solid.copy(alpha = if (palette.isDark) 0.96f else 0.90f),
            0.40f to solid.copy(alpha = if (palette.isDark) 0.80f else 0.66f),
            0.72f to solid.copy(alpha = 0.24f),
            1.0f to Color.Transparent
        )
    }

    val topScrim = remember {
        Brush.verticalGradient(
            0.0f to Color(0xA6050912),
            0.42f to Color.Transparent
        )
    }

    val bottomFade = remember(palette.background) {
        Brush.verticalGradient(
            0.0f to Color.Transparent,
            0.52f to Color.Transparent,
            0.80f to palette.background.copy(alpha = 0.72f),
            1.0f to palette.background
        )
    }

    val accentGlow = remember(animatedAccent) {
        Brush.radialGradient(
            colors = listOf(
                animatedAccent.copy(alpha = 0.34f),
                animatedAccent.copy(alpha = 0.09f),
                Color.Transparent
            )
        )
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(332.dp)
            .clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp))
    ) {
        val isCompact = maxWidth < 600.dp

        // Crossfaded real live-stream still frame, branded channel stage, or empty-state wallpaper
        Crossfade(
            targetState = snapshotKey,
            animationSpec = tween(durationMillis = 520),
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
            } else if (hasChannel) {
                // Branded channel stage (no generic aurora wallpaper for real channels)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.linearGradient(
                                0.0f to Color(0xFF070C17),
                                0.45f to animatedAccent.copy(alpha = 0.28f),
                                1.0f to animatedAccent.copy(alpha = 0.56f)
                            )
                        )
                ) {
                    // Subtle broadcast halo behind the channel emblem on the right
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = if (isCompact) 12.dp else 64.dp)
                            .size(if (isCompact) 190.dp else 280.dp)
                            .background(
                                Brush.radialGradient(
                                    colors = listOf(
                                        Color.White.copy(alpha = 0.20f),
                                        animatedAccent.copy(alpha = 0.16f),
                                        Color.Transparent
                                    )
                                ),
                                CircleShape
                            )
                    )
                    if (showLogos) {
                        Surface(
                            shape = RoundedCornerShape(28.dp),
                            color = Color(0xF2FFFFFF),
                            shadowElevation = 20.dp,
                            border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.72f)),
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .padding(
                                    end = if (isCompact) 24.dp else 68.dp,
                                    bottom = if (isCompact) 58.dp else 18.dp
                                )
                                .size(
                                    width = if (isCompact) 142.dp else 236.dp,
                                    height = if (isCompact) 86.dp else 138.dp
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
                                    .padding(horizontal = 16.dp, vertical = 12.dp)
                            )
                        }
                    }
                }
            } else {
                Image(
                    painter = painterResource(id = R.drawable.img_hero_backdrop_1797761958183),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        // Dynamic ambient brand tint matching the focused channel
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(accentGlow)
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(leftScrim)
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(topScrim)
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(bottomFade)
        )

        // Floating ambient top bar (Google TV style user profile avatar + first name & live clock)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(
                    start = if (isCompact) 20.dp else 28.dp,
                    end = if (isCompact) 20.dp else 32.dp,
                    top = 14.dp
                )
        ) {
            var profileFocused by remember { mutableStateOf(false) }
            val profileScale by animateFloatAsState(
                targetValue = if (profileFocused) 1.06f else 1f,
                animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium),
                label = "profile_pill_scale"
            )
            val context = LocalContext.current
            val displayFirstName = profileFirstName.trim().ifEmpty { "Play Store" }
            val hasPhoto = !profilePhotoUri.isNullOrBlank()
            val avatarRequest = remember(profilePhotoUri) {
                if (profilePhotoUri.isNullOrBlank()) null
                else ImageRequest.Builder(context)
                    .data(profilePhotoUri)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .crossfade(160)
                    .build()
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    onClick = onProfileClick,
                    shape = RoundedCornerShape(999.dp),
                    color = if (profileFocused) Color(0xCC16243D) else Color(0x70060D1B),
                    border = BorderStroke(
                        width = if (profileFocused) 2.dp else 1.dp,
                        color = if (profileFocused) Color.White else Color.White.copy(alpha = 0.22f)
                    ),
                    modifier = Modifier
                        .height(48.dp)
                        .graphicsLayer {
                            scaleX = profileScale
                            scaleY = profileScale
                        }
                        .onFocusChanged { profileFocused = it.isFocused }
                        .testTag("home_profile_button")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(start = 6.dp, end = 16.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = animatedAccent.copy(alpha = 0.88f),
                            border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.75f)),
                            modifier = Modifier.size(36.dp)
                        ) {
                            if (hasPhoto && avatarRequest != null) {
                                AsyncImage(
                                    model = avatarRequest,
                                    contentDescription = "Photo de profil de $displayFirstName",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(CircleShape)
                                )
                            } else if (profileFirstName.isNotBlank()) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                    Text(
                                        text = profileFirstName.trim().first().uppercase(),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                }
                            } else {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                    Icon(
                                        imageVector = Icons.Rounded.AccountCircle,
                                        contentDescription = "Connecter le profil Google",
                                        tint = Color.White,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                            }
                        }

                        Text(
                            text = displayFirstName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (!isCompact) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color(0x66060D1B),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f))
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .background(Color(0xFF34D399), CircleShape)
                            )
                            Text(
                                text = "DIRECT",
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.9.sp,
                                color = Color.White.copy(alpha = 0.92f)
                            )
                        }
                    }
                }
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = timeLabel,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White
                )
                if (!isCompact) {
                    Text(
                        text = dateLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.78f)
                    )
                }
            }
        }

        // Foreground editorial block
        Column(
            verticalArrangement = Arrangement.Bottom,
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start = if (isCompact) 20.dp else 28.dp,
                    end = if (isCompact) 20.dp else 32.dp,
                    top = 64.dp,
                    bottom = 34.dp
                )
        ) {
            // Status + quality metadata pills
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color(0xAA060D1B),
                    border = BorderStroke(
                        1.dp,
                        if (hasRealSnapshot) Color(0x9934D399) else animatedAccent.copy(alpha = 0.70f)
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
                                    if (hasRealSnapshot) Color(0xFF34D399) else animatedAccent,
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

                if (!qualityTag.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color(0x88101828),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f))
                    ) {
                        Text(
                            text = qualityTag,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White.copy(alpha = 0.94f),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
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
                        shape = RoundedCornerShape(18.dp),
                        color = Color(0xF8FFFFFF),
                        shadowElevation = 14.dp,
                        border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.85f)),
                        modifier = Modifier.size(
                            width = if (isCompact) 78.dp else 104.dp,
                            height = if (isCompact) 50.dp else 64.dp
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
                    verticalArrangement = Arrangement.spacedBy(4.dp),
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
                        color = Color(0xFFE4ECF8),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Action pills (clean Google TV layout)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = onPrimaryAction,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (btnFocused) animatedAccent else Color.White,
                        contentColor = if (btnFocused) Color.White else Color(0xFF060B14)
                    ),
                    shape = RoundedCornerShape(999.dp),
                    contentPadding = PaddingValues(horizontal = 26.dp, vertical = 0.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .graphicsLayer {
                            scaleX = primaryScale
                            scaleY = primaryScale
                        }
                        .then(
                            if (primaryFocusRequester != null) Modifier.focusRequester(primaryFocusRequester)
                            else Modifier
                        )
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

                if (hasChannel && onOpenDetails != null) {
                    val detailsScale by animateFloatAsState(
                        targetValue = if (detailsBtnFocused) 1.055f else 1f,
                        animationSpec = spring(dampingRatio = 0.74f, stiffness = Spring.StiffnessMedium),
                        label = "hero_details_scale"
                    )
                    Surface(
                        onClick = onOpenDetails,
                        shape = RoundedCornerShape(999.dp),
                        color = if (detailsBtnFocused) Color.White else Color(0x5E121B2C),
                        border = BorderStroke(
                            if (detailsBtnFocused) 2.dp else 1.dp,
                            if (detailsBtnFocused) Color.White else Color.White.copy(alpha = 0.30f)
                        ),
                        modifier = Modifier
                            .height(48.dp)
                            .graphicsLayer {
                                scaleX = detailsScale
                                scaleY = detailsScale
                            }
                            .onFocusChanged { detailsBtnFocused = it.isFocused }
                            .testTag("hero_details_button")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 20.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = "Détails de la chaîne",
                                tint = if (detailsBtnFocused) Color(0xFF060B14) else Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(7.dp))
                            Text(
                                text = "Détails",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = if (detailsBtnFocused) Color(0xFF060B14) else Color.White,
                                maxLines = 1
                            )
                        }
                    }
                }

                if (hasChannel) {
                    Surface(
                        onClick = onOpenAllChannels,
                        shape = RoundedCornerShape(999.dp),
                        color = if (gridBtnFocused) Color.White else Color(0x5E121B2C),
                        border = BorderStroke(
                            if (gridBtnFocused) 2.dp else 1.dp,
                            if (gridBtnFocused) Color.White else Color.White.copy(alpha = 0.30f)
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
 * Sleek Google TV 2027 frosted glass quick-jump capsule strip directly below the hero.
 */
@Composable
fun LauncherQuickPillsRow(
    pills: List<QuickJumpPill>,
    modifier: Modifier = Modifier
) {
    val palette = LocalAppColors.current
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
        modifier = modifier
    ) {
        items(pills, key = { it.id }) { pill ->
            var isFocused by remember { mutableStateOf(false) }
            val scale by animateFloatAsState(
                targetValue = if (isFocused) 1.055f else 1f,
                animationSpec = spring(dampingRatio = 0.74f, stiffness = Spring.StiffnessMedium),
                label = "quick_pill_scale"
            )
            Surface(
                onClick = pill.onClick,
                shape = RoundedCornerShape(999.dp),
                color = if (isFocused) {
                    palette.focusBorder
                } else {
                    palette.surface.copy(alpha = if (palette.isDark) 0.68f else 0.92f)
                },
                border = BorderStroke(
                    width = if (isFocused) 1.5.dp else 1.dp,
                    color = if (isFocused) {
                        palette.focusBorder
                    } else {
                        palette.glassBorder.copy(alpha = if (palette.isDark) 0.22f else 0.72f)
                    }
                ),
                shadowElevation = if (isFocused) 12.dp else if (palette.isDark) 4.dp else 2.dp,
                modifier = Modifier
                    .height(48.dp)
                    .zIndex(if (isFocused) 2f else 0f)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    }
                    .onFocusChanged { isFocused = it.isFocused }
                    .testTag(pill.testTag)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 18.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(26.dp)
                            .background(
                                color = if (isFocused) {
                                    pill.accent.copy(alpha = if (palette.isDark) 0.16f else 0.22f)
                                } else {
                                    pill.accent.copy(alpha = if (palette.isDark) 0.18f else 0.12f)
                                },
                                shape = CircleShape
                            )
                    ) {
                        Icon(
                            imageVector = pill.icon,
                            contentDescription = null,
                            tint = if (isFocused && !palette.isDark) palette.onFocusPill else pill.accent,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Text(
                        text = pill.label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (isFocused) FontWeight.Bold else FontWeight.SemiBold,
                        color = if (isFocused) palette.onFocusPill else palette.textPrimary,
                        maxLines = 1
                    )
                    if (!pill.badge.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (isFocused) {
                                palette.onFocusPill.copy(alpha = 0.12f)
                            } else {
                                pill.accent.copy(alpha = if (palette.isDark) 0.18f else 0.12f)
                            }
                        ) {
                            Text(
                                text = pill.badge,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (isFocused) palette.onFocusPill else pill.accent,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Logo-first Android TV app-row tile for the unified Maroc bouquet (SNRT + 2M variants).
 */
@Composable
fun LauncherMarocTile(
    entry: MarocBouquetEntry,
    showLogos: Boolean,
    onFocused: () -> Unit,
    onClick: () -> Unit
) {
    val palette = LocalAppColors.current
    var isFocused by remember { mutableStateOf(false) }

    val accent = remember(entry.accentColor) {
        runCatching { Color(android.graphics.Color.parseColor(entry.accentColor)) }
            .getOrDefault(Color(0xFF1E60D5))
    }

    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.075f else 1f,
        animationSpec = spring(dampingRatio = 0.76f, stiffness = Spring.StiffnessMedium),
        label = "launcher_maroc_tile_scale"
    )

    Column(
        horizontalAlignment = Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .width(178.dp)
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
                    elevation = if (isFocused) 24.dp else if (palette.isDark) 6.dp else 4.dp,
                    shape = LauncherLogoTileShape,
                    ambientColor = if (isFocused) accent.copy(alpha = 0.55f) else Color.Black.copy(alpha = 0.16f),
                    spotColor = if (isFocused) accent.copy(alpha = 0.55f) else Color.Black.copy(alpha = 0.16f)
                )
                .onFocusChanged {
                    isFocused = it.isFocused
                    if (it.isFocused) onFocused()
                }
                .testTag("home_snrt_${entry.id}")
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                BrandChannelBadge(
                    idKey = entry.id,
                    name = entry.name,
                    initials = entry.initials,
                    accentColorHex = entry.accentColor,
                    logoUrl = entry.logoUrl,
                    tvgId = entry.tvgId,
                    groupTitle = entry.groupTitle,
                    showLogos = showLogos,
                    modifier = Modifier.fillMaxSize()
                )

                // Top-left quality pill (logo-only card — live preview stays in the top hero)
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
                                .background(accent, CircleShape)
                        )
                        Text(
                            text = entry.qualityTag,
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
                text = entry.name,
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
                    tint = accent,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

/**
 * Clean logo-only Android TV channel card used in rows below the hero.
 * Live stream thumbnail previews appear exclusively in [LauncherAmbientHero].
 */
@Composable
fun LauncherChannelCard(
    channel: ChannelEntity,
    showLogos: Boolean,
    channelNumber: Int? = null,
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
                    elevation = if (isFocused) 22.dp else 4.dp,
                    shape = LauncherTileShape,
                    ambientColor = if (isFocused) palette.broadcastBlue.copy(alpha = 0.44f) else Color.Black.copy(alpha = 0.14f),
                    spotColor = if (isFocused) palette.broadcastBlue.copy(alpha = 0.44f) else Color.Black.copy(alpha = 0.14f)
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
                // Clean logo-only Android TV card with frosted white plate
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(14.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xF7FFFFFF))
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
                if (channelNumber != null) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = palette.badgeScrim,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp)
                    ) {
                        Text(
                            text = "%02d".format(channelNumber),
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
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
        targetValue = if (isFocused) 1.055f else 1f,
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
