package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.LocalAppColors

/**
 * Compact, centered Google TV / Android TV modal dialog sized for 10-foot 16:9 screens.
 * Never stretches edge-to-edge or overflows vertically on 540dp-tall TV displays.
 */
@Composable
fun TvAlertDialog(
    onDismissRequest: () -> Unit,
    title: String,
    modifier: Modifier = Modifier,
    maxWidth: Dp = 390.dp,
    scrollableContent: Boolean = true,
    content: @Composable () -> Unit,
    confirmButton: (@Composable () -> Unit)? = null,
    dismissButton: (@Composable () -> Unit)? = null
) {
    val palette = LocalAppColors.current
    val surfaceColor = if (palette.isDark) Color(0xFF1E1F22) else palette.surface
    val borderColor = if (palette.isDark) Color(0xFF2F3136) else palette.outlineSubtle
    val titleColor = if (palette.isDark) Color(0xFFF1F3F4) else palette.textPrimary

    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
            usePlatformDefaultWidth = false
        )
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .background(if (palette.isDark) Color(0xB8000000) else Color(0x660F172A))
                .padding(horizontal = 24.dp, vertical = 16.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = surfaceColor,
                border = BorderStroke(1.dp, borderColor),
                shadowElevation = if (palette.isDark) 0.dp else 12.dp,
                modifier = modifier
                    .fillMaxWidth()
                    .widthIn(min = 280.dp, max = maxWidth)
            ) {
                Column(
                    modifier = Modifier
                        .padding(horizontal = 20.dp, vertical = 16.dp)
                        .focusGroup(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Medium,
                        color = titleColor,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (scrollableContent) {
                                    Modifier
                                        .heightIn(max = 220.dp)
                                        .verticalScroll(rememberScrollState())
                                } else {
                                    Modifier.heightIn(max = 260.dp)
                                }
                            )
                    ) {
                        content()
                    }

                    if (dismissButton != null || confirmButton != null) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp)
                        ) {
                            dismissButton?.invoke()
                            confirmButton?.invoke()
                        }
                    }
                }
            }
        }
    }
}

/**
 * Pill-shaped D-pad friendly button matching Google TV / Android TV dialog controls.
 */
@Composable
fun TvDialogPillButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isPrimary: Boolean = false,
    isDestructive: Boolean = false,
    enabled: Boolean = true,
    testTag: String? = null
) {
    val palette = LocalAppColors.current
    var isFocused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.04f else 1f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium),
        label = "tv_dialog_btn_scale"
    )
    val bg = when {
        !enabled -> if (palette.isDark) Color(0xFF282A2F) else palette.surfaceVariant.copy(alpha = 0.6f)
        isFocused -> Color(0xFFF1F3F4)
        isDestructive -> palette.recordingRed
        isPrimary -> if (palette.isDark) Color(0xFF8AB4F8) else Color(0xFF1A73E8)
        else -> if (palette.isDark) Color(0xFF2B2D33) else palette.surfaceVariant
    }
    val fg = when {
        !enabled -> if (palette.isDark) Color(0xFF70757A) else palette.textSecondary
        isFocused -> Color(0xFF1F1F1F)
        isDestructive -> Color.White
        isPrimary -> if (palette.isDark) Color(0xFF0A192F) else Color.White
        else -> if (palette.isDark) Color(0xFFE8EAED) else palette.textPrimary
    }

    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(999.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = bg,
            contentColor = fg,
            disabledContainerColor = bg,
            disabledContentColor = fg
        ),
        modifier = modifier
            .heightIn(min = 48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .onFocusChanged { isFocused = it.isFocused }
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
    ) {
        Text(
            text = label,
            fontWeight = if (isPrimary || isDestructive) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 6.dp)
        )
    }
}
