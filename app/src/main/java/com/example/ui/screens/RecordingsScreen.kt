package com.example.ui.screens

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.RecordingEntity
import com.example.ui.components.AppIcons
import com.example.ui.components.TopTab
import com.example.ui.components.TvSideNavScaffold
import com.example.ui.theme.LocalAppColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val RecordingCardShape = RoundedCornerShape(18.dp)

@Composable
fun RecordingsScreen(
    recordings: List<RecordingEntity>,
    recordingsPath: String,
    feedbackMessage: String?,
    onClearFeedback: () -> Unit,
    onNavigateHome: () -> Unit,
    onNavigateChannels: () -> Unit = {},
    onNavigateFavorites: () -> Unit,
    onNavigateSettings: () -> Unit,
    onPlayRecording: (RecordingEntity) -> Unit,
    onDeleteRecording: (RecordingEntity) -> Unit
) {
    val palette = LocalAppColors.current
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(feedbackMessage) {
        if (!feedbackMessage.isNullOrBlank()) {
            snackbarHostState.showSnackbar(feedbackMessage)
            onClearFeedback()
        }
    }

    val bgBrush = remember(palette.backgroundTop, palette.background) {
        Brush.verticalGradient(colors = listOf(palette.backgroundTop, palette.background))
    }

    Scaffold(
        containerColor = palette.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { innerPadding ->
        TvSideNavScaffold(
            activeTab = TopTab.RECORDINGS,
            onNavigateHome = onNavigateHome,
            onNavigateChannels = onNavigateChannels,
            onNavigateFavorites = onNavigateFavorites,
            onNavigateRecordings = {},
            onNavigateSettings = onNavigateSettings,
            modifier = Modifier
                .fillMaxSize()
                .background(bgBrush)
                .padding(innerPadding)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 1240.dp)
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Header
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = palette.recordingRed.copy(alpha = if (palette.isDark) 0.18f else 0.12f),
                        border = BorderStroke(1.dp, palette.recordingRed.copy(alpha = 0.34f)),
                        modifier = Modifier.size(52.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = AppIcons.VideoLibrary,
                                contentDescription = null,
                                tint = palette.recordingRed,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }

                    Column(
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.nav_recordings),
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                color = palette.textPrimary
                            )
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = palette.recordingRed.copy(alpha = if (palette.isDark) 0.20f else 0.12f),
                                border = BorderStroke(1.dp, palette.recordingRed.copy(alpha = 0.30f))
                            ) {
                                Text(
                                    text = "${recordings.size}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = palette.recordingRed,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = palette.surface.copy(alpha = if (palette.isDark) 0.62f else 0.88f),
                            border = BorderStroke(1.dp, palette.glassBorder.copy(alpha = if (palette.isDark) 0.18f else 0.65f))
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                            ) {
                                Icon(
                                    imageVector = AppIcons.FolderOpen,
                                    contentDescription = null,
                                    tint = palette.textSecondary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = recordingsPath,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                if (recordings.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(28.dp),
                        color = palette.surface.copy(alpha = if (palette.isDark) 0.66f else 0.94f),
                        border = BorderStroke(1.dp, palette.glassBorder.copy(alpha = if (palette.isDark) 0.22f else 0.72f)),
                        shadowElevation = if (palette.isDark) 10.dp else 2.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 28.dp, vertical = 48.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = palette.recordingRed.copy(alpha = if (palette.isDark) 0.16f else 0.12f),
                                modifier = Modifier.size(72.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = AppIcons.VideoLibrary,
                                        contentDescription = null,
                                        tint = palette.recordingRed,
                                        modifier = Modifier.size(34.dp)
                                    )
                                }
                            }
                            Text(
                                text = stringResource(R.string.recordings_empty),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = palette.textPrimary,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = "Pendant un direct, appuyez sur le bouton rouge ou Menu → Enregistrer pour sauvegarder un programme.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textSecondary,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.widthIn(max = 460.dp)
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(bottom = 28.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(recordings, key = { it.id }) { rec ->
                            RecordingRowCard(
                                recording = rec,
                                onPlay = { onPlayRecording(rec) },
                                onDelete = { onDeleteRecording(rec) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecordingRowCard(
    recording: RecordingEntity,
    onPlay: () -> Unit,
    onDelete: () -> Unit
) {
    val palette = LocalAppColors.current
    var isPlayFocused by remember { mutableStateOf(false) }
    var isDeleteFocused by remember { mutableStateOf(false) }
    val playFocus = remember { FocusRequester() }
    val deleteFocus = remember { FocusRequester() }

    val cardScale by animateFloatAsState(
        targetValue = if (isPlayFocused || isDeleteFocused) 1.015f else 1f,
        animationSpec = spring(dampingRatio = 0.80f, stiffness = Spring.StiffnessMedium),
        label = "recording_card_scale"
    )
    val deleteScale by animateFloatAsState(
        targetValue = if (isDeleteFocused) 1.10f else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
        label = "recording_delete_scale"
    )

    val sizeMb = String.format(Locale.getDefault(), "%.1f Mo", recording.fileSizeBytes / (1024f * 1024f))
    val secsTotal = (recording.durationMillis / 1000L).coerceAtLeast(0L)
    val durationLabel = String.format(Locale.getDefault(), "%02d:%02d", secsTotal / 60, secsTotal % 60)
    val dateLabel = remember(recording.createdAt) {
        SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date(recording.createdAt))
    }

    val cardBorderColor = when {
        isDeleteFocused -> palette.recordingRed
        isPlayFocused -> palette.focusBorder
        else -> palette.outlineSubtle.copy(alpha = if (palette.isDark) 0.55f else 0.80f)
    }

    Surface(
        shape = RecordingCardShape,
        color = if (isPlayFocused || isDeleteFocused) palette.surfaceVariant else palette.surface,
        border = BorderStroke(
            if (isPlayFocused || isDeleteFocused) 2.dp else 1.dp,
            cardBorderColor
        ),
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = cardScale
                scaleY = cardScale
            }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Play area (sibling to delete button so D-pad Right jumps straight to the trash icon)
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .focusRequester(playFocus)
                    .focusProperties { right = deleteFocus }
                    .onFocusChanged { isPlayFocused = it.isFocused }
                    .clickable(onClick = onPlay)
                    .padding(horizontal = 8.dp, vertical = 8.dp)
                    .testTag("recording_card_${recording.id}"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = if (isPlayFocused) palette.broadcastBlue else palette.broadcastBlue.copy(alpha = 0.14f),
                    modifier = Modifier.size(46.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = "Lire ${recording.channelName}",
                            tint = if (isPlayFocused) palette.onPrimaryAction else palette.broadcastBlue,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = recording.channelName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RecordingMetaPill(text = durationLabel)
                        RecordingMetaPill(text = sizeMb)
                        Text(
                            text = dateLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary,
                            maxLines = 1
                        )
                    }
                }
            }

            // Independently focusable trash delete button (no long-press required)
            Surface(
                onClick = onDelete,
                shape = CircleShape,
                color = if (isDeleteFocused) palette.recordingRed else palette.recordingRed.copy(alpha = 0.12f),
                border = if (isDeleteFocused) BorderStroke(1.5.dp, Color.White) else null,
                modifier = Modifier
                    .size(48.dp)
                    .graphicsLayer {
                        scaleX = deleteScale
                        scaleY = deleteScale
                    }
                    .focusRequester(deleteFocus)
                    .focusProperties { left = playFocus }
                    .onFocusChanged { isDeleteFocused = it.isFocused }
                    .testTag("delete_recording_${recording.id}")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = AppIcons.DeleteOutline,
                        contentDescription = "Supprimer ${recording.channelName}",
                        tint = if (isDeleteFocused) Color.White else palette.recordingRed,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun RecordingMetaPill(text: String) {
    val palette = LocalAppColors.current
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = palette.surfaceElevated.copy(alpha = if (palette.isDark) 0.75f else 0.90f)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = palette.textPrimary,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
        )
    }
}
