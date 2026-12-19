package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.player.VideoQualityHelper
import com.example.player.VideoQualityOption
import com.example.ui.theme.LocalAppColors
import kotlinx.coroutines.delay

@Composable
fun PlayerQualityDialog(
    qualities: List<VideoQualityOption>,
    selectedQualityHeight: Int?,
    currentVideoWidth: Int,
    currentVideoHeight: Int,
    onSelectQuality: (VideoQualityOption?) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalAppColors.current
    val activeOptionFocus = remember { FocusRequester() }
    val closeFocus = remember { FocusRequester() }
    val hasMultiple = qualities.size > 1

    LaunchedEffect(hasMultiple, selectedQualityHeight) {
        delay(50L)
        val target = if (hasMultiple) activeOptionFocus else closeFocus
        runCatching { target.requestFocus() }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.scrimOverlay)
            .testTag("player_quality_dialog"),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = palette.surface,
            border = BorderStroke(1.dp, palette.outlineSubtle),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 20.dp)
                .widthIn(max = 460.dp)
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .focusGroup(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = null,
                        tint = palette.broadcastBlue,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.player_quality_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = palette.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .focusRequester(closeFocus)
                            .testTag("player_quality_close_icon")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.player_quality_close),
                            tint = palette.textSecondary
                        )
                    }
                }

                if (!hasMultiple) {
                    val detected = qualities.firstOrNull()
                    val resolvedWidth = detected?.width?.takeIf { it > 0 } ?: currentVideoWidth
                    val resolvedHeight = detected?.height?.takeIf { it > 0 } ?: currentVideoHeight
                    val title = if (resolvedHeight > 0) {
                        "${stringResource(R.string.player_quality_single_title)} • ${VideoQualityHelper.formatHeightLabel(resolvedHeight)}"
                    } else {
                        stringResource(R.string.player_quality_single_title)
                    }
                    val subtitle = when {
                        detected != null -> "${detected.details}\n${stringResource(R.string.player_quality_single_desc)}"
                        resolvedHeight > 0 && resolvedWidth > 0 ->
                            "${resolvedWidth}×${resolvedHeight}\n${stringResource(R.string.player_quality_single_desc)}"
                        else -> stringResource(R.string.player_quality_loading_desc)
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = palette.surfaceElevated,
                        border = BorderStroke(1.dp, palette.outlineSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.textPrimary
                            )
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textSecondary
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("player_quality_close_button")
                        ) {
                            Text(stringResource(R.string.player_quality_close), color = palette.broadcastBlue)
                        }
                    }
                } else {
                    val autoSubtitle = if (selectedQualityHeight == null && currentVideoHeight > 0) {
                        "${VideoQualityHelper.formatShortBadge(currentVideoHeight)} actif • ${stringResource(R.string.player_quality_auto_desc)}"
                    } else {
                        stringResource(R.string.player_quality_auto_desc)
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        QualityOptionRow(
                            label = stringResource(R.string.player_quality_auto),
                            subtitle = autoSubtitle,
                            isSelected = selectedQualityHeight == null,
                            testTag = "quality_option_auto",
                            modifier = if (selectedQualityHeight == null) {
                                Modifier.focusRequester(activeOptionFocus)
                            } else {
                                Modifier
                            },
                            onClick = { onSelectQuality(null) }
                        )

                        qualities.forEach { option ->
                            val isSelected = selectedQualityHeight == option.height
                            QualityOptionRow(
                                label = option.label,
                                subtitle = option.details,
                                isSelected = isSelected,
                                testTag = "quality_option_${option.height}p",
                                modifier = if (isSelected) {
                                    Modifier.focusRequester(activeOptionFocus)
                                } else {
                                    Modifier
                                },
                                onClick = { onSelectQuality(option) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QualityOptionRow(
    label: String,
    subtitle: String,
    isSelected: Boolean,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val palette = LocalAppColors.current
    var isFocused by remember { mutableStateOf(false) }

    val containerColor = when {
        isFocused -> palette.surfaceElevated
        isSelected -> palette.broadcastBlue.copy(alpha = 0.14f)
        else -> palette.surfaceVariant
    }
    val borderColor = when {
        isFocused -> palette.focusBorder
        isSelected -> palette.broadcastBlue
        else -> palette.outlineSubtle
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        border = BorderStroke(if (isFocused) 2.dp else 1.dp, borderColor),
        modifier = modifier
            .fillMaxWidth()
            .onFocusChanged { isFocused = it.isFocused }
            .testTag(testTag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                    color = if (isSelected) palette.broadcastBlue else palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (isSelected) {
                Spacer(modifier = Modifier.width(12.dp))
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = "Sélectionnée",
                    tint = palette.broadcastBlue,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}
