package com.example.ui.screens

import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.DiagnosticReport
import com.example.R
import com.example.ui.components.AppIcons
import com.example.ui.components.TvDialogPillButton
import com.example.ui.theme.LocalAppColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun DiagnosticScreen(
    report: DiagnosticReport,
    onContinue: () -> Unit,
    onClearAndContinue: () -> Unit
) {
    val palette = LocalAppColors.current
    val scrollState = rememberScrollState()
    val coroutineScope = rememberCoroutineScope()
    val logFocusRequester = remember { FocusRequester() }
    val continueFocusRequester = remember { FocusRequester() }
    var isLogFocused by remember { mutableStateOf(false) }

    val density = LocalDensity.current
    val stepPx = with(density) { 120.dp.toPx() }

    BackHandler(onBack = onContinue)

    LaunchedEffect(Unit) {
        delay(80L)
        runCatching { logFocusRequester.requestFocus() }
    }

    val subtitle = when {
        report.hasCrashFile && report.hasTraceFailure -> stringResource(R.string.diagnostic_subtitle_crash_and_trace)
        report.hasCrashFile -> stringResource(R.string.diagnostic_subtitle_crash)
        else -> stringResource(R.string.diagnostic_subtitle_trace)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .testTag("diagnostic_screen"),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 1280.dp)
                .padding(horizontal = 28.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header row with immediate action buttons so they stay reachable on TV
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Icon(
                    imageVector = AppIcons.WarningAmber,
                    contentDescription = null,
                    tint = palette.recordingRed,
                    modifier = Modifier.size(34.dp)
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(R.string.diagnostic_title),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                TvDialogPillButton(
                    label = stringResource(R.string.diagnostic_clear_and_continue),
                    isPrimary = false,
                    testTag = "diagnostic_clear_button",
                    modifier = Modifier.focusProperties { down = logFocusRequester },
                    onClick = onClearAndContinue
                )

                TvDialogPillButton(
                    label = stringResource(R.string.diagnostic_continue),
                    isPrimary = true,
                    testTag = "diagnostic_continue_button",
                    modifier = Modifier
                        .focusRequester(continueFocusRequester)
                        .focusProperties { down = logFocusRequester },
                    onClick = onContinue
                )
            }

            // D-pad scrollable diagnostic content container
            val borderColor = if (isLogFocused) palette.focusBorder else palette.outlineSubtle
            val borderWidth = if (isLogFocused) 2.5.dp else 1.dp

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.surface)
                    .border(BorderStroke(borderWidth, borderColor), RoundedCornerShape(14.dp))
                    .focusRequester(logFocusRequester)
                    .onFocusChanged { isLogFocused = it.isFocused }
                    .onPreviewKeyEvent { event ->
                        if (event.nativeKeyEvent.action != KeyEvent.ACTION_DOWN) return@onPreviewKeyEvent false
                        val viewport = scrollState.viewportSize.toFloat().coerceAtLeast(stepPx * 2f)
                        when (event.nativeKeyEvent.keyCode) {
                            KeyEvent.KEYCODE_DPAD_DOWN -> {
                                if (scrollState.value < scrollState.maxValue) {
                                    val target = (scrollState.value + stepPx).toInt().coerceAtMost(scrollState.maxValue)
                                    coroutineScope.launch { scrollState.scrollTo(target) }
                                    true
                                } else {
                                    false
                                }
                            }
                            KeyEvent.KEYCODE_DPAD_UP -> {
                                if (scrollState.value > 0) {
                                    val target = (scrollState.value - stepPx).toInt().coerceAtLeast(0)
                                    coroutineScope.launch { scrollState.scrollTo(target) }
                                    true
                                } else {
                                    runCatching { continueFocusRequester.requestFocus() }
                                    true
                                }
                            }
                            KeyEvent.KEYCODE_PAGE_DOWN,
                            KeyEvent.KEYCODE_CHANNEL_DOWN -> {
                                val target = (scrollState.value + (viewport * 0.85f)).toInt()
                                    .coerceAtMost(scrollState.maxValue)
                                coroutineScope.launch { scrollState.scrollTo(target) }
                                true
                            }
                            KeyEvent.KEYCODE_PAGE_UP,
                            KeyEvent.KEYCODE_CHANNEL_UP -> {
                                val target = (scrollState.value - (viewport * 0.85f)).toInt()
                                    .coerceAtLeast(0)
                                coroutineScope.launch { scrollState.scrollTo(target) }
                                true
                            }
                            else -> false
                        }
                    }
                    .focusable()
                    .testTag("diagnostic_log_container")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(scrollState)
                        .padding(start = 18.dp, end = 22.dp, top = 16.dp, bottom = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (!report.crashContent.isNullOrBlank()) {
                        DiagnosticSectionBlock(
                            title = stringResource(R.string.diagnostic_section_crash),
                            accent = palette.recordingRed,
                            content = report.crashContent
                        )
                    }

                    if (!report.crashContent.isNullOrBlank() && !report.traceContent.isNullOrBlank()) {
                        HorizontalDivider(color = palette.outlineSubtle.copy(alpha = 0.6f))
                    }

                    if (!report.traceContent.isNullOrBlank()) {
                        DiagnosticSectionBlock(
                            title = stringResource(R.string.diagnostic_section_trace),
                            accent = palette.broadcastBlue,
                            content = report.traceContent
                        )
                    }
                }

                // Slim vertical scroll position indicator
                if (scrollState.maxValue > 0) {
                    val progress = (scrollState.value.toFloat() / scrollState.maxValue.toFloat()).coerceIn(0f, 1f)
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .fillMaxHeight()
                            .padding(vertical = 12.dp, horizontal = 6.dp)
                            .width(4.dp)
                            .clip(RoundedCornerShape(99.dp))
                            .background(Color.White.copy(alpha = 0.12f))
                    ) {
                        val thumbFraction = (scrollState.viewportSize.toFloat() /
                            (scrollState.viewportSize + scrollState.maxValue).toFloat()).coerceIn(0.08f, 1f)
                        Column(modifier = Modifier.fillMaxSize()) {
                            val beforeWeight = progress * (1f - thumbFraction)
                            val afterWeight = (1f - progress) * (1f - thumbFraction)
                            if (beforeWeight > 0.001f) {
                                Spacer(modifier = Modifier.weight(beforeWeight))
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(thumbFraction)
                                    .clip(RoundedCornerShape(99.dp))
                                    .background(if (isLogFocused) palette.focusBorder else palette.textSecondary.copy(alpha = 0.6f))
                            )
                            if (afterWeight > 0.001f) {
                                Spacer(modifier = Modifier.weight(afterWeight))
                            }
                        }
                    }
                }
            }

            // Bottom remote hint
            Text(
                text = stringResource(R.string.diagnostic_scroll_hint),
                style = MaterialTheme.typography.labelMedium,
                color = palette.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun DiagnosticSectionBlock(
    title: String,
    accent: Color,
    content: String
) {
    val palette = LocalAppColors.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = accent.copy(alpha = 0.16f),
            border = BorderStroke(1.dp, accent.copy(alpha = 0.45f))
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = accent,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }
        Text(
            text = content.trimEnd(),
            fontFamily = FontFamily.Monospace,
            fontSize = 12.sp,
            lineHeight = 17.sp,
            color = palette.textPrimary
        )
    }
}
