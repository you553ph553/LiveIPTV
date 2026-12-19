package com.example.ui.screens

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.RecordingEntity
import com.example.ui.components.AppIcons
import com.example.ui.components.TopNavBar
import com.example.ui.components.TopTab
import com.example.ui.theme.BroadcastBlue
import com.example.ui.theme.CinemaBackground
import com.example.ui.theme.CinemaBackgroundTop
import com.example.ui.theme.CinemaSurface
import com.example.ui.theme.CinemaSurfaceVariant
import com.example.ui.theme.FocusBorderColor
import com.example.ui.theme.LocalAppColors
import com.example.ui.theme.OutlineSubtle
import com.example.ui.theme.RecordingRed
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val RecordingCardShape = RoundedCornerShape(14.dp)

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
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(feedbackMessage) {
        if (!feedbackMessage.isNullOrBlank()) {
            snackbarHostState.showSnackbar(feedbackMessage)
            onClearFeedback()
        }
    }

    val bgTop = CinemaBackgroundTop
    val bgBottom = CinemaBackground
    val bgBrush = remember(bgTop, bgBottom) { Brush.verticalGradient(colors = listOf(bgTop, bgBottom)) }

    Scaffold(
        containerColor = bgBottom,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(bgBrush)
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 1140.dp)
            ) {
                TopNavBar(
                    activeTab = TopTab.RECORDINGS,
                    onNavigateHome = onNavigateHome,
                    onNavigateChannels = onNavigateChannels,
                    onNavigateFavorites = onNavigateFavorites,
                    onNavigateRecordings = {},
                    onNavigateSettings = onNavigateSettings
                )

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = stringResource(R.string.nav_recordings),
                        style = MaterialTheme.typography.headlineMedium,
                        color = TextPrimary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = recordingsPath,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    if (recordings.isEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = CinemaSurface,
                            border = BorderStroke(1.dp, OutlineSubtle),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = AppIcons.VideoLibrary,
                                    contentDescription = null,
                                    tint = RecordingRed,
                                    modifier = Modifier.size(40.dp)
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = stringResource(R.string.recordings_empty),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = TextSecondary
                                )
                            }
                        }
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(bottom = 24.dp),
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
}

@Composable
private fun RecordingRowCard(
    recording: RecordingEntity,
    onPlay: () -> Unit,
    onDelete: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val sizeMb = String.format(Locale.getDefault(), "%.1f Mo", recording.fileSizeBytes / (1024f * 1024f))
    val secsTotal = (recording.durationMillis / 1000L).coerceAtLeast(0L)
    val durationLabel = String.format(Locale.getDefault(), "%02d:%02d", secsTotal / 60, secsTotal % 60)
    val dateLabel = remember(recording.createdAt) {
        SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date(recording.createdAt))
    }

    val palette = LocalAppColors.current
    val focusedBorder = remember(palette.focusBorder) { BorderStroke(2.dp, palette.focusBorder) }
    val unfocusedBorder = remember(palette.outlineSubtle) { BorderStroke(1.dp, palette.outlineSubtle) }

    Surface(
        shape = RecordingCardShape,
        color = if (isFocused) CinemaSurfaceVariant else CinemaSurface,
        border = if (isFocused) focusedBorder else unfocusedBorder,
        modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged { isFocused = it.isFocused }
            .clip(RecordingCardShape)
            .clickable(onClick = onPlay)
            .testTag("recording_card_${recording.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = "Lire ${recording.channelName}",
                tint = BroadcastBlue,
                modifier = Modifier.size(28.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = recording.channelName,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "$durationLabel • $sizeMb • $dateLabel",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("delete_recording_${recording.id}")
            ) {
                Icon(
                    imageVector = AppIcons.DeleteOutline,
                    contentDescription = "Supprimer",
                    tint = RecordingRed
                )
            }
        }
    }
}
