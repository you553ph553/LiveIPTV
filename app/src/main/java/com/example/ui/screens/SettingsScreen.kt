package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.R
import com.example.data.AppSettings
import com.example.data.AspectMode
import com.example.data.BufferPreset
import com.example.data.GitHubUpdateManager
import com.example.data.PlaylistEntity
import com.example.data.ThemeMode
import com.example.data.UpdateUiState
import com.example.ui.components.AppIcons
import com.example.ui.components.TopTab
import com.example.ui.components.TvAlertDialog
import com.example.ui.components.TvDialogPillButton
import com.example.ui.components.TvSideNavScaffold
import com.example.ui.theme.LocalAppColors
import kotlinx.coroutines.delay

private val RECORD_LIMIT_OPTIONS = listOf(
    0 to R.string.rec_limit_unlimited,
    30 to R.string.rec_limit_30m,
    60 to R.string.rec_limit_1h,
    120 to R.string.rec_limit_2h,
    180 to R.string.rec_limit_3h
)

@Composable
private fun ThemeMode.localizedLabel(): String = when (this) {
    ThemeMode.DARK -> stringResource(R.string.theme_dark)
    ThemeMode.LIGHT -> stringResource(R.string.theme_light)
    ThemeMode.SYSTEM -> stringResource(R.string.theme_system)
}

@Composable
private fun ThemeMode.localizedDescription(): String = when (this) {
    ThemeMode.DARK -> stringResource(R.string.theme_dark_desc)
    ThemeMode.LIGHT -> stringResource(R.string.theme_light_desc)
    ThemeMode.SYSTEM -> stringResource(R.string.theme_system_desc)
}

@Composable
private fun AspectMode.localizedLabel(): String = when (this) {
    AspectMode.FIT -> stringResource(R.string.aspect_fit)
    AspectMode.ZOOM -> stringResource(R.string.aspect_zoom)
    AspectMode.FILL -> stringResource(R.string.aspect_fill)
}

@Composable
private fun BufferPreset.localizedLabel(): String = when (this) {
    BufferPreset.LOW -> stringResource(R.string.buffer_low)
    BufferPreset.NORMAL -> stringResource(R.string.buffer_normal)
    BufferPreset.HIGH -> stringResource(R.string.buffer_high)
}

private val OVERLAY_TIMEOUT_OPTIONS = listOf(2, 4, 6, 7, 10)

private enum class TvSettingsCategory(
    @StringRes val titleRes: Int,
    val icon: ImageVector
) {
    SOURCES(R.string.settings_cat_sources, AppIcons.PlaylistPlay),
    DISPLAY(R.string.settings_cat_display, AppIcons.GridView),
    PLAYBACK(R.string.settings_cat_playback, Icons.Rounded.PlayArrow),
    RECORDING(R.string.settings_cat_recording, AppIcons.FiberManualRecord),
    ABOUT(R.string.settings_cat_about, Icons.Rounded.Info)
}

/**
 * Authentic Google TV / Android TV two-panel Settings UI (TvSettings style):
 * - Matte charcoal background, crisp 3-meter legibility, zero noisy gradients
 * - Left pane: clean category list with high-contrast white focus pill (#F1F3F4 / #1F1F1F)
 * - Right pane: native-style Android TV preference rows, switches, radio selectors, and System Update block
 */
@Composable
fun SettingsScreen(
    settings: AppSettings,
    updateState: UpdateUiState,
    recordingsPath: String,
    feedbackMessage: String?,
    onClearFeedback: () -> Unit,
    onNavigateHome: () -> Unit,
    onNavigateChannels: () -> Unit = {},
    onNavigateFavorites: () -> Unit,
    onNavigateRecordings: () -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onResumeLastChange: (Boolean) -> Unit,
    onPipEnabledChange: (Boolean) -> Unit,
    onBgAudioEnabledChange: (Boolean) -> Unit,
    onShowLogosChange: (Boolean) -> Unit,
    onBufferPresetChange: (BufferPreset) -> Unit,
    onRecLimitMinutesChange: (Int) -> Unit,
    onClearRecents: () -> Unit,
    onAspectModeChange: (AspectMode) -> Unit,
    onKeepScreenOnChange: (Boolean) -> Unit,
    onAutoPlayNextChange: (Boolean) -> Unit,
    onOverlayTimeoutChange: (Int) -> Unit,
    onUserAgentChange: (String) -> Unit,
    onCheckUpdates: () -> Unit,
    onOpenUpdateDialog: () -> Unit = onCheckUpdates,
    isBusy: Boolean = false,
    playlists: List<PlaylistEntity> = emptyList(),
    onDeletePlaylist: (PlaylistEntity) -> Unit = {},
    onAddUrl: (url: String, customName: String?) -> Unit = { _, _ -> },
    onAddFileUri: (uri: Uri) -> Unit = {}
) {
    val palette = LocalAppColors.current
    val snackbarHostState = remember { SnackbarHostState() }
    var selectedCategory by rememberSaveable { mutableStateOf(TvSettingsCategory.SOURCES) }
    var focusInRightPane by remember { mutableStateOf(false) }
    var showAddUrlDialog by rememberSaveable { mutableStateOf(false) }
    var showUserAgentDialog by remember { mutableStateOf(false) }
    var showClearHistoryDialog by remember { mutableStateOf(false) }
    var pendingDeletePlaylist by remember { mutableStateOf<PlaylistEntity?>(null) }

    val leftActiveFocusRequester = remember { FocusRequester() }
    val rightFirstFocusRequester = remember { FocusRequester() }
    var pendingFocusRightPane by remember { mutableStateOf(false) }

    val surfaceBg = if (palette.isDark) Color(0xFF0E0F12) else palette.background
    val rightPaneBg = if (palette.isDark) Color(0xFF141519) else palette.surfaceVariant.copy(alpha = 0.55f)
    val dividerColor = if (palette.isDark) Color(0x1FFFFFFF) else palette.outlineSubtle

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onAddFileUri(uri)
    }

    LaunchedEffect(feedbackMessage) {
        if (!feedbackMessage.isNullOrBlank()) {
            snackbarHostState.showSnackbar(feedbackMessage)
            onClearFeedback()
        }
    }

    LaunchedEffect(Unit) {
        delay(60L)
        runCatching { leftActiveFocusRequester.requestFocus() }
    }

    LaunchedEffect(selectedCategory, pendingFocusRightPane) {
        if (pendingFocusRightPane) {
            delay(40L)
            runCatching { rightFirstFocusRequester.requestFocus() }
            pendingFocusRightPane = false
        }
    }

    // Back from right detail pane returns cleanly to the left category list first.
    BackHandler(enabled = focusInRightPane) {
        runCatching { leftActiveFocusRequester.requestFocus() }
    }

    val hasUpdateBadge = updateState is UpdateUiState.Available || updateState is UpdateUiState.ReadyToInstall
    val recLimitLabelRes = remember(settings.recLimitMinutes) {
        RECORD_LIMIT_OPTIONS.firstOrNull { it.first == settings.recLimitMinutes }?.second
            ?: R.string.rec_limit_unlimited
    }
    val recLimitLabel = stringResource(recLimitLabelRes)

    val sourcesSub = stringResource(R.string.settings_src_subtitle)
    val displaySub = settings.themeMode.localizedLabel()
    val playbackSub = "${settings.aspectMode.localizedLabel()} • ${settings.bufferPreset.localizedLabel()}"
    val aboutSub = when (updateState) {
        is UpdateUiState.Available -> stringResource(R.string.settings_update_available_short, updateState.release.tagName)
        is UpdateUiState.ReadyToInstall -> stringResource(R.string.settings_update_ready)
        UpdateUiState.Checking -> stringResource(R.string.settings_update_checking)
        is UpdateUiState.Downloading -> stringResource(
            R.string.settings_update_downloading_pct,
            (updateState.progress * 100).toInt()
        )
        else -> stringResource(R.string.settings_update_version_summary, BuildConfig.VERSION_NAME)
    }

    fun categorySubtitle(category: TvSettingsCategory): String = when (category) {
        TvSettingsCategory.SOURCES -> sourcesSub
        TvSettingsCategory.DISPLAY -> displaySub
        TvSettingsCategory.PLAYBACK -> playbackSub
        TvSettingsCategory.RECORDING -> recLimitLabel
        TvSettingsCategory.ABOUT -> aboutSub
    }

    Scaffold(
        containerColor = surfaceBg,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { innerPadding ->
        TvSideNavScaffold(
            activeTab = TopTab.SETTINGS,
            onNavigateHome = onNavigateHome,
            onNavigateChannels = onNavigateChannels,
            onNavigateFavorites = onNavigateFavorites,
            onNavigateRecordings = onNavigateRecordings,
            onNavigateSettings = {},
            modifier = Modifier
                .fillMaxSize()
                .background(surfaceBg)
                .padding(innerPadding)
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useTwoPane = maxWidth >= 680.dp

                if (useTwoPane) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 1320.dp)
                    ) {
                        // Left Pane: Authentic Google TV Settings Category Column
                        Column(
                            modifier = Modifier
                                .weight(0.38f)
                                .fillMaxHeight()
                                .padding(start = 24.dp, end = 20.dp, top = 24.dp, bottom = 20.dp)
                                .focusGroup()
                        ) {
                            Text(
                                text = stringResource(R.string.nav_settings),
                                style = MaterialTheme.typography.displaySmall,
                                fontWeight = FontWeight.Normal,
                                color = if (palette.isDark) Color(0xFFF1F3F4) else palette.textPrimary,
                                modifier = Modifier.padding(start = 18.dp, bottom = 16.dp)
                            )

                            LazyColumn(
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                contentPadding = PaddingValues(bottom = 24.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                items(TvSettingsCategory.entries, key = { it.name }) { category ->
                                    val isSelected = selectedCategory == category
                                    TvSettingsCategoryRow(
                                        title = stringResource(category.titleRes),
                                        subtitle = categorySubtitle(category),
                                        icon = category.icon,
                                        selected = isSelected,
                                        showDot = category == TvSettingsCategory.ABOUT && hasUpdateBadge,
                                        dotColor = palette.liveEmerald,
                                        modifier = if (isSelected) {
                                            Modifier.focusRequester(leftActiveFocusRequester)
                                        } else {
                                            Modifier
                                        },
                                        onFocused = {
                                            selectedCategory = category
                                            focusInRightPane = false
                                        },
                                        onClick = {
                                            selectedCategory = category
                                            pendingFocusRightPane = true
                                        }
                                    )
                                }
                            }
                        }

                        // Subtle system vertical hairline
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .fillMaxHeight()
                                .background(dividerColor)
                        )

                        // Right Pane: Authentic Android TV Detail / Preference Pane
                        Box(
                            modifier = Modifier
                                .weight(0.62f)
                                .fillMaxHeight()
                                .background(rightPaneBg)
                                .onFocusChanged { if (it.hasFocus) focusInRightPane = true }
                                .padding(start = 28.dp, end = 32.dp, top = 24.dp, bottom = 20.dp)
                                .focusGroup()
                        ) {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Text(
                                    text = stringResource(selectedCategory.titleRes),
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = if (palette.isDark) Color(0xFFF1F3F4) else palette.textPrimary,
                                    modifier = Modifier.padding(start = 16.dp)
                                )

                                if (isBusy && selectedCategory == TvSettingsCategory.SOURCES) {
                                    LinearProgressIndicator(
                                        color = if (palette.isDark) Color(0xFF8AB4F8) else palette.broadcastBlue,
                                        trackColor = if (palette.isDark) Color(0xFF282A2F) else palette.outlineSubtle,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp)
                                            .clip(RoundedCornerShape(999.dp))
                                    )
                                }

                                TvSettingsCategoryDetailPane(
                                    category = selectedCategory,
                                    settings = settings,
                                    updateState = updateState,
                                    recordingsPath = recordingsPath,
                                    recLimitLabel = recLimitLabel,
                                    isBusy = isBusy,
                                    playlists = playlists,
                                    firstItemFocusRequester = rightFirstFocusRequester,
                                    onRequestDeletePlaylist = { pendingDeletePlaylist = it },
                                    onOpenAddUrlDialog = { showAddUrlDialog = true },
                                    onOpenFilePicker = { filePickerLauncher.launch(arrayOf("*/*")) },
                                    onThemeModeChange = onThemeModeChange,
                                    onResumeLastChange = onResumeLastChange,
                                    onPipEnabledChange = onPipEnabledChange,
                                    onBgAudioEnabledChange = onBgAudioEnabledChange,
                                    onShowLogosChange = onShowLogosChange,
                                    onBufferPresetChange = onBufferPresetChange,
                                    onRecLimitMinutesChange = onRecLimitMinutesChange,
                                    onRequestClearHistory = { showClearHistoryDialog = true },
                                    onAspectModeChange = onAspectModeChange,
                                    onKeepScreenOnChange = onKeepScreenOnChange,
                                    onAutoPlayNextChange = onAutoPlayNextChange,
                                    onOverlayTimeoutChange = onOverlayTimeoutChange,
                                    onOpenUserAgentDialog = { showUserAgentDialog = true },
                                    onClickCheckUpdates = onCheckUpdates,
                                    onOpenUpdateDialog = onOpenUpdateDialog
                                )
                            }
                        }
                    }
                } else {
                    // Compact single-column fallback preserving the exact Google TV matte style
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 20.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        item(key = "compact_title") {
                            Text(
                                text = stringResource(R.string.nav_settings),
                                style = MaterialTheme.typography.headlineLarge,
                                color = if (palette.isDark) Color(0xFFF1F3F4) else palette.textPrimary,
                                modifier = Modifier.padding(start = 8.dp, bottom = 12.dp)
                            )
                        }
                        TvSettingsCategory.entries.forEach { category ->
                            item(key = "compact_hdr_${category.name}") {
                                TvPreferenceSectionHeader(title = stringResource(category.titleRes))
                            }
                            item(key = "compact_body_${category.name}") {
                                TvSettingsCategoryBodyItems(
                                    category = category,
                                    settings = settings,
                                    updateState = updateState,
                                    recordingsPath = recordingsPath,
                                    recLimitLabel = recLimitLabel,
                                    isBusy = isBusy,
                                    playlists = playlists,
                                    onRequestDeletePlaylist = { pendingDeletePlaylist = it },
                                    onOpenAddUrlDialog = { showAddUrlDialog = true },
                                    onOpenFilePicker = { filePickerLauncher.launch(arrayOf("*/*")) },
                                    onThemeModeChange = onThemeModeChange,
                                    onResumeLastChange = onResumeLastChange,
                                    onPipEnabledChange = onPipEnabledChange,
                                    onBgAudioEnabledChange = onBgAudioEnabledChange,
                                    onShowLogosChange = onShowLogosChange,
                                    onBufferPresetChange = onBufferPresetChange,
                                    onRecLimitMinutesChange = onRecLimitMinutesChange,
                                    onRequestClearHistory = { showClearHistoryDialog = true },
                                    onAspectModeChange = onAspectModeChange,
                                    onKeepScreenOnChange = onKeepScreenOnChange,
                                    onAutoPlayNextChange = onAutoPlayNextChange,
                                    onOverlayTimeoutChange = onOverlayTimeoutChange,
                                    onOpenUserAgentDialog = { showUserAgentDialog = true },
                                    onClickCheckUpdates = onCheckUpdates,
                                    onOpenUpdateDialog = onOpenUpdateDialog
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddUrlDialog) {
        SettingsAddUrlDialog(
            onDismiss = { showAddUrlDialog = false },
            onConfirm = { url, name ->
                showAddUrlDialog = false
                onAddUrl(url, name)
            }
        )
    }

    if (showUserAgentDialog) {
        var uaText by remember(settings.customUserAgent) { mutableStateOf(settings.customUserAgent) }
        TvAlertDialog(
            onDismissRequest = { showUserAgentDialog = false },
            title = stringResource(R.string.settings_about_user_agent),
            content = {
                OutlinedTextField(
                    value = uaText,
                    onValueChange = { uaText = it },
                    label = { Text(stringResource(R.string.settings_about_user_agent)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TvDialogPillButton(
                    label = stringResource(R.string.action_save),
                    isPrimary = true,
                    onClick = {
                        onUserAgentChange(uaText)
                        showUserAgentDialog = false
                    }
                )
            },
            dismissButton = {
                TvDialogPillButton(
                    label = stringResource(R.string.action_cancel),
                    onClick = { showUserAgentDialog = false }
                )
            }
        )
    }

    if (showClearHistoryDialog) {
        TvAlertDialog(
            onDismissRequest = { showClearHistoryDialog = false },
            title = stringResource(R.string.settings_clear_history_dialog_title),
            content = {
                Text(
                    text = stringResource(R.string.settings_clear_history_dialog_msg),
                    color = if (palette.isDark) Color(0xFFBDC1C6) else palette.textSecondary
                )
            },
            confirmButton = {
                TvDialogPillButton(
                    label = stringResource(R.string.action_clear),
                    isDestructive = true,
                    testTag = "confirm_clear_history_button",
                    onClick = {
                        showClearHistoryDialog = false
                        onClearRecents()
                    }
                )
            },
            dismissButton = {
                TvDialogPillButton(
                    label = stringResource(R.string.action_cancel),
                    onClick = { showClearHistoryDialog = false }
                )
            }
        )
    }

    pendingDeletePlaylist?.let { target ->
        TvAlertDialog(
            onDismissRequest = { pendingDeletePlaylist = null },
            title = stringResource(R.string.settings_delete_source_title),
            content = {
                Text(
                    text = stringResource(R.string.settings_delete_source_msg, target.name, target.channelCount),
                    color = if (palette.isDark) Color(0xFFBDC1C6) else palette.textSecondary
                )
            },
            confirmButton = {
                TvDialogPillButton(
                    label = stringResource(R.string.action_delete),
                    isDestructive = true,
                    testTag = "confirm_delete_source_button",
                    onClick = {
                        pendingDeletePlaylist = null
                        onDeletePlaylist(target)
                    }
                )
            },
            dismissButton = {
                TvDialogPillButton(
                    label = stringResource(R.string.action_cancel),
                    onClick = { pendingDeletePlaylist = null }
                )
            }
        )
    }
}

@Composable
private fun TvSettingsCategoryDetailPane(
    category: TvSettingsCategory,
    settings: AppSettings,
    updateState: UpdateUiState,
    recordingsPath: String,
    recLimitLabel: String,
    isBusy: Boolean,
    playlists: List<PlaylistEntity>,
    firstItemFocusRequester: FocusRequester? = null,
    onRequestDeletePlaylist: (PlaylistEntity) -> Unit,
    onOpenAddUrlDialog: () -> Unit,
    onOpenFilePicker: () -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onResumeLastChange: (Boolean) -> Unit,
    onPipEnabledChange: (Boolean) -> Unit,
    onBgAudioEnabledChange: (Boolean) -> Unit,
    onShowLogosChange: (Boolean) -> Unit,
    onBufferPresetChange: (BufferPreset) -> Unit,
    onRecLimitMinutesChange: (Int) -> Unit,
    onRequestClearHistory: () -> Unit,
    onAspectModeChange: (AspectMode) -> Unit,
    onKeepScreenOnChange: (Boolean) -> Unit,
    onAutoPlayNextChange: (Boolean) -> Unit,
    onOverlayTimeoutChange: (Int) -> Unit,
    onOpenUserAgentDialog: () -> Unit,
    onClickCheckUpdates: () -> Unit,
    onOpenUpdateDialog: () -> Unit
) {
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        contentPadding = PaddingValues(bottom = 32.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item(key = "pane_${category.name}") {
            TvSettingsCategoryBodyItems(
                category = category,
                settings = settings,
                updateState = updateState,
                recordingsPath = recordingsPath,
                recLimitLabel = recLimitLabel,
                isBusy = isBusy,
                playlists = playlists,
                firstItemFocusRequester = firstItemFocusRequester,
                onRequestDeletePlaylist = onRequestDeletePlaylist,
                onOpenAddUrlDialog = onOpenAddUrlDialog,
                onOpenFilePicker = onOpenFilePicker,
                onThemeModeChange = onThemeModeChange,
                onResumeLastChange = onResumeLastChange,
                onPipEnabledChange = onPipEnabledChange,
                onBgAudioEnabledChange = onBgAudioEnabledChange,
                onShowLogosChange = onShowLogosChange,
                onBufferPresetChange = onBufferPresetChange,
                onRecLimitMinutesChange = onRecLimitMinutesChange,
                onRequestClearHistory = onRequestClearHistory,
                onAspectModeChange = onAspectModeChange,
                onKeepScreenOnChange = onKeepScreenOnChange,
                onAutoPlayNextChange = onAutoPlayNextChange,
                onOverlayTimeoutChange = onOverlayTimeoutChange,
                onOpenUserAgentDialog = onOpenUserAgentDialog,
                onClickCheckUpdates = onClickCheckUpdates,
                onOpenUpdateDialog = onOpenUpdateDialog
            )
        }
    }
}

@Composable
private fun TvSettingsCategoryBodyItems(
    category: TvSettingsCategory,
    settings: AppSettings,
    updateState: UpdateUiState,
    recordingsPath: String,
    recLimitLabel: String,
    isBusy: Boolean,
    playlists: List<PlaylistEntity>,
    firstItemFocusRequester: FocusRequester? = null,
    onRequestDeletePlaylist: (PlaylistEntity) -> Unit,
    onOpenAddUrlDialog: () -> Unit,
    onOpenFilePicker: () -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onResumeLastChange: (Boolean) -> Unit,
    onPipEnabledChange: (Boolean) -> Unit,
    onBgAudioEnabledChange: (Boolean) -> Unit,
    onShowLogosChange: (Boolean) -> Unit,
    onBufferPresetChange: (BufferPreset) -> Unit,
    onRecLimitMinutesChange: (Int) -> Unit,
    onRequestClearHistory: () -> Unit,
    onAspectModeChange: (AspectMode) -> Unit,
    onKeepScreenOnChange: (Boolean) -> Unit,
    onAutoPlayNextChange: (Boolean) -> Unit,
    onOverlayTimeoutChange: (Int) -> Unit,
    onOpenUserAgentDialog: () -> Unit,
    onClickCheckUpdates: () -> Unit,
    onOpenUpdateDialog: () -> Unit
) {
    val firstFocusModifier = if (firstItemFocusRequester != null) {
        Modifier.focusRequester(firstItemFocusRequester)
    } else {
        Modifier
    }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        when (category) {
            TvSettingsCategory.SOURCES -> {
                TvPreferenceSectionHeader(title = stringResource(R.string.settings_import_header))
                TvPreferenceActionRow(
                    title = stringResource(R.string.add_m3u_url),
                    subtitle = stringResource(R.string.settings_add_url_desc),
                    icon = AppIcons.AddLink,
                    enabled = !isBusy,
                    showChevron = true,
                    modifier = firstFocusModifier,
                    testTag = "add_url_button",
                    onClick = onOpenAddUrlDialog
                )
                TvPreferenceActionRow(
                    title = stringResource(R.string.add_m3u_file),
                    subtitle = stringResource(R.string.settings_add_file_desc),
                    icon = AppIcons.FolderOpen,
                    enabled = !isBusy,
                    showChevron = true,
                    testTag = "add_file_button",
                    onClick = onOpenFilePicker
                )

                if (playlists.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    TvPreferenceSectionHeader(
                        title = stringResource(R.string.settings_my_sources_header, playlists.size)
                    )
                    playlists.forEach { playlist ->
                        TvPreferenceSourceRow(
                            playlist = playlist,
                            enabled = !isBusy,
                            onDelete = { onRequestDeletePlaylist(playlist) }
                        )
                    }
                }
            }

            TvSettingsCategory.DISPLAY -> {
                TvPreferenceSectionHeader(title = stringResource(R.string.settings_theme_header))
                ThemeMode.entries.forEachIndexed { idx, mode ->
                    val tag = when (mode) {
                        ThemeMode.DARK -> "theme_mode_dark"
                        ThemeMode.LIGHT -> "theme_mode_light"
                        ThemeMode.SYSTEM -> "theme_mode_system"
                    }
                    TvPreferenceRadioRow(
                        title = mode.localizedLabel(),
                        subtitle = mode.localizedDescription(),
                        selected = settings.themeMode == mode,
                        modifier = if (idx == 0) firstFocusModifier else Modifier,
                        testTag = tag,
                        onClick = { onThemeModeChange(mode) }
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                TvPreferenceSectionHeader(title = stringResource(R.string.settings_channels_header))
                TvPreferenceSwitchRow(
                    title = stringResource(R.string.settings_show_logos),
                    subtitle = stringResource(R.string.settings_show_logos_desc),
                    checked = settings.showLogos,
                    testTag = "setting_show_logos",
                    onToggle = { onShowLogosChange(!settings.showLogos) }
                )
            }

            TvSettingsCategory.PLAYBACK -> {
                TvPreferenceSectionHeader(title = stringResource(R.string.settings_behavior_header))
                TvPreferenceSwitchRow(
                    title = stringResource(R.string.settings_resume_last),
                    subtitle = stringResource(R.string.settings_resume_last_desc),
                    checked = settings.resumeLast,
                    modifier = firstFocusModifier,
                    testTag = "setting_resume_last",
                    onToggle = { onResumeLastChange(!settings.resumeLast) }
                )
                TvPreferenceSwitchRow(
                    title = stringResource(R.string.settings_pip),
                    subtitle = stringResource(R.string.settings_pip_desc),
                    checked = settings.pipEnabled,
                    testTag = "setting_pip",
                    onToggle = { onPipEnabledChange(!settings.pipEnabled) }
                )
                TvPreferenceSwitchRow(
                    title = stringResource(R.string.settings_bg_audio),
                    subtitle = stringResource(R.string.settings_bg_audio_desc),
                    checked = settings.bgAudioEnabled,
                    testTag = "setting_bg_audio",
                    onToggle = { onBgAudioEnabledChange(!settings.bgAudioEnabled) }
                )
                TvPreferenceSwitchRow(
                    title = stringResource(R.string.settings_keep_screen),
                    subtitle = stringResource(R.string.settings_keep_screen_desc),
                    checked = settings.keepScreenOn,
                    testTag = "setting_keep_screen_on",
                    onToggle = { onKeepScreenOnChange(!settings.keepScreenOn) }
                )
                TvPreferenceSwitchRow(
                    title = stringResource(R.string.settings_auto_next),
                    subtitle = stringResource(R.string.settings_auto_next_desc),
                    checked = settings.autoPlayNextOnError,
                    testTag = "setting_auto_next",
                    onToggle = { onAutoPlayNextChange(!settings.autoPlayNextOnError) }
                )

                Spacer(modifier = Modifier.height(10.dp))
                TvPreferenceSectionHeader(title = stringResource(R.string.settings_advanced_header))
                TvPreferenceActionRow(
                    title = stringResource(R.string.settings_buffer),
                    subtitle = stringResource(R.string.settings_buffer_desc),
                    valueText = settings.bufferPreset.localizedLabel(),
                    testTag = "setting_buffer",
                    onClick = {
                        val presets = BufferPreset.entries
                        val next = presets[(presets.indexOf(settings.bufferPreset) + 1) % presets.size]
                        onBufferPresetChange(next)
                    }
                )
                TvPreferenceActionRow(
                    title = stringResource(R.string.settings_aspect),
                    subtitle = stringResource(R.string.settings_aspect_desc),
                    valueText = settings.aspectMode.localizedLabel(),
                    testTag = "setting_aspect_mode",
                    onClick = {
                        val modes = AspectMode.entries
                        val next = modes[(modes.indexOf(settings.aspectMode) + 1) % modes.size]
                        onAspectModeChange(next)
                    }
                )
                TvPreferenceActionRow(
                    title = stringResource(R.string.settings_overlay_timeout),
                    subtitle = stringResource(R.string.settings_overlay_timeout_desc),
                    valueText = "${settings.overlayTimeoutSeconds} s",
                    testTag = "setting_overlay_timeout",
                    onClick = {
                        val idx = OVERLAY_TIMEOUT_OPTIONS.indexOf(settings.overlayTimeoutSeconds)
                        val next = OVERLAY_TIMEOUT_OPTIONS[(idx + 1) % OVERLAY_TIMEOUT_OPTIONS.size]
                        onOverlayTimeoutChange(next)
                    }
                )
            }

            TvSettingsCategory.RECORDING -> {
                TvPreferenceSectionHeader(title = stringResource(R.string.settings_rec_header))
                TvPreferenceActionRow(
                    title = stringResource(R.string.settings_rec_limit),
                    subtitle = stringResource(R.string.settings_rec_limit_desc),
                    valueText = recLimitLabel,
                    icon = AppIcons.FiberManualRecord,
                    modifier = firstFocusModifier,
                    testTag = "setting_rec_limit",
                    onClick = {
                        val idx = RECORD_LIMIT_OPTIONS.indexOfFirst { it.first == settings.recLimitMinutes }
                        val next = RECORD_LIMIT_OPTIONS[(idx + 1) % RECORD_LIMIT_OPTIONS.size].first
                        onRecLimitMinutesChange(next)
                    }
                )
                TvPreferenceActionRow(
                    title = stringResource(R.string.settings_rec_folder),
                    subtitle = recordingsPath,
                    icon = AppIcons.FolderOpen,
                    testTag = "setting_rec_folder",
                    onClick = {}
                )
            }

            TvSettingsCategory.ABOUT -> {
                TvPreferenceSectionHeader(title = stringResource(R.string.settings_about_update_header))
                SystemUpdateSummaryRow(
                    versionName = BuildConfig.VERSION_NAME,
                    updateState = updateState,
                    modifier = firstFocusModifier,
                    testTag = "setting_check_updates",
                    onClick = {
                        when (updateState) {
                            is UpdateUiState.Available,
                            is UpdateUiState.ReadyToInstall,
                            is UpdateUiState.NeedsInstallPermission,
                            is UpdateUiState.Downloading -> onOpenUpdateDialog()
                            else -> onClickCheckUpdates()
                        }
                    }
                )

                Spacer(modifier = Modifier.height(10.dp))
                TvPreferenceSectionHeader(title = stringResource(R.string.settings_about_app_info_header))
                TvPreferenceActionRow(
                    title = stringResource(R.string.settings_about_version),
                    subtitle = "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                    onClick = onClickCheckUpdates
                )

                Spacer(modifier = Modifier.height(10.dp))
                TvPreferenceSectionHeader(title = stringResource(R.string.settings_about_network_header))
                TvPreferenceActionRow(
                    title = stringResource(R.string.settings_about_user_agent),
                    subtitle = settings.customUserAgent,
                    icon = AppIcons.Public,
                    showChevron = true,
                    testTag = "setting_user_agent",
                    onClick = onOpenUserAgentDialog
                )

                Spacer(modifier = Modifier.height(10.dp))
                TvPreferenceSectionHeader(title = stringResource(R.string.settings_about_history_header))
                TvPreferenceActionRow(
                    title = stringResource(R.string.settings_clear_history_title),
                    subtitle = stringResource(R.string.settings_clear_history_desc),
                    icon = AppIcons.DeleteOutline,
                    testTag = "setting_clear_history",
                    onClick = onRequestClearHistory
                )
            }
        }
    }
}

@Composable
private fun TvSettingsCategoryRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    selected: Boolean,
    showDot: Boolean,
    dotColor: Color,
    modifier: Modifier = Modifier,
    onFocused: () -> Unit,
    onClick: () -> Unit
) {
    val palette = LocalAppColors.current
    var isFocused by remember { mutableStateOf(false) }

    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.02f else 1f,
        animationSpec = spring(dampingRatio = 0.80f, stiffness = Spring.StiffnessMedium),
        label = "tv_cat_scale"
    )
    val bgColor by animateColorAsState(
        targetValue = when {
            isFocused -> Color(0xFFF1F3F4)
            selected -> if (palette.isDark) Color(0xFF23252B) else palette.surfaceElevated
            else -> Color.Transparent
        },
        animationSpec = tween(140),
        label = "tv_cat_bg"
    )
    val primaryInk = when {
        isFocused -> Color(0xFF1F1F1F)
        palette.isDark -> Color(0xFFF1F3F4)
        else -> palette.textPrimary
    }
    val secondaryInk = when {
        isFocused -> Color(0xFF444746)
        palette.isDark -> Color(0xFF9AA0A6)
        else -> palette.textSecondary
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = bgColor,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .onFocusChanged {
                isFocused = it.isFocused
                if (it.isFocused) onFocused()
            }
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(32.dp)) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (isFocused) Color(0xFF1F1F1F) else if (selected) Color(0xFF8AB4F8) else secondaryInk,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = if (selected || isFocused) FontWeight.SemiBold else FontWeight.Medium,
                    color = primaryInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = secondaryInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (showDot) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(dotColor, CircleShape)
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = secondaryInk.copy(alpha = if (isFocused || selected) 0.95f else 0.5f),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun TvPreferenceSectionHeader(title: String) {
    val palette = LocalAppColors.current
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.2.sp,
        color = if (palette.isDark) Color(0xFF8AB4F8) else palette.broadcastBlue,
        modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 6.dp)
    )
}

@Composable
private fun TvPreferenceActionRow(
    title: String,
    subtitle: String = "",
    valueText: String = "",
    icon: ImageVector? = null,
    enabled: Boolean = true,
    showChevron: Boolean = false,
    modifier: Modifier = Modifier,
    testTag: String? = null,
    onClick: () -> Unit
) {
    val palette = LocalAppColors.current
    var isFocused by remember { mutableStateOf(false) }

    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.015f else 1f,
        animationSpec = spring(dampingRatio = 0.80f, stiffness = Spring.StiffnessMedium),
        label = "tv_pref_scale"
    )
    val bgColor = when {
        isFocused -> Color(0xFFF1F3F4)
        else -> Color.Transparent
    }
    val primaryInk = when {
        isFocused -> Color(0xFF1F1F1F)
        palette.isDark -> Color(0xFFF1F3F4)
        else -> palette.textPrimary
    }
    val secondaryInk = when {
        isFocused -> Color(0xFF444746)
        palette.isDark -> Color(0xFF9AA0A6)
        else -> palette.textSecondary
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = bgColor,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .onFocusChanged { isFocused = it.isFocused }
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (isFocused) Color(0xFF1F1F1F) else secondaryInk,
                    modifier = Modifier.size(21.dp)
                )
                Spacer(modifier = Modifier.width(14.dp))
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (isFocused) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (enabled) primaryInk else secondaryInk
                )
                if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = secondaryInk,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (valueText.isNotBlank()) {
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = valueText,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Medium,
                    color = if (isFocused) Color(0xFF1F1F1F) else Color(0xFF8AB4F8),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (showChevron) {
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = secondaryInk,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun TvPreferenceSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    modifier: Modifier = Modifier,
    testTag: String,
    onToggle: () -> Unit
) {
    val palette = LocalAppColors.current
    var isFocused by remember { mutableStateOf(false) }

    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.015f else 1f,
        animationSpec = spring(dampingRatio = 0.80f, stiffness = Spring.StiffnessMedium),
        label = "tv_switch_scale"
    )
    val primaryInk = if (isFocused) Color(0xFF1F1F1F) else if (palette.isDark) Color(0xFFF1F3F4) else palette.textPrimary
    val secondaryInk = if (isFocused) Color(0xFF444746) else if (palette.isDark) Color(0xFF9AA0A6) else palette.textSecondary

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isFocused) Color(0xFFF1F3F4) else Color.Transparent,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .onFocusChanged { isFocused = it.isFocused }
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onToggle)
            .testTag(testTag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (isFocused) FontWeight.SemiBold else FontWeight.Medium,
                    color = primaryInk
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = secondaryInk,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Switch(
                checked = checked,
                onCheckedChange = null,
                colors = SwitchDefaults.colors(
                    checkedTrackColor = if (isFocused) Color(0xFF1A73E8) else Color(0xFF8AB4F8),
                    checkedThumbColor = if (isFocused) Color.White else Color(0xFF0A192F),
                    uncheckedTrackColor = if (isFocused) Color(0xFFDADCE0) else Color(0xFF3C4043),
                    uncheckedThumbColor = if (isFocused) Color(0xFF5F6368) else Color(0xFFBDC1C6),
                    uncheckedBorderColor = Color.Transparent
                )
            )
        }
    }
}

@Composable
private fun TvPreferenceRadioRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    testTag: String,
    onClick: () -> Unit
) {
    val palette = LocalAppColors.current
    var isFocused by remember { mutableStateOf(false) }

    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.015f else 1f,
        animationSpec = spring(dampingRatio = 0.80f, stiffness = Spring.StiffnessMedium),
        label = "tv_radio_scale"
    )
    val primaryInk = if (isFocused) Color(0xFF1F1F1F) else if (palette.isDark) Color(0xFFF1F3F4) else palette.textPrimary
    val secondaryInk = if (isFocused) Color(0xFF444746) else if (palette.isDark) Color(0xFF9AA0A6) else palette.textSecondary

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isFocused) Color(0xFFF1F3F4) else Color.Transparent,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .onFocusChanged { isFocused = it.isFocused }
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(24.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = if (selected) {
                        if (isFocused) Color(0xFF1A73E8) else Color(0xFF8AB4F8)
                    } else {
                        Color.Transparent
                    },
                    border = BorderStroke(
                        2.dp,
                        if (selected) Color.Transparent else secondaryInk
                    ),
                    modifier = Modifier.size(20.dp)
                ) {
                    if (selected) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = if (isFocused) Color.White else Color(0xFF0A192F),
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (selected || isFocused) FontWeight.SemiBold else FontWeight.Medium,
                    color = primaryInk
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = secondaryInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun SystemUpdateSummaryRow(
    versionName: String,
    updateState: UpdateUiState,
    modifier: Modifier = Modifier,
    testTag: String,
    onClick: () -> Unit
) {
    val palette = LocalAppColors.current
    var isFocused by remember { mutableStateOf(false) }

    val statusTitle = when (updateState) {
        is UpdateUiState.Available -> stringResource(R.string.settings_update_available_title, updateState.release.tagName)
        UpdateUiState.Checking -> stringResource(R.string.settings_update_checking)
        is UpdateUiState.Downloading -> stringResource(
            R.string.settings_update_downloading_pct,
            (updateState.progress * 100).toInt()
        )
        is UpdateUiState.ReadyToInstall -> stringResource(R.string.settings_update_ready)
        is UpdateUiState.NeedsInstallPermission -> stringResource(R.string.settings_update_permission)
        is UpdateUiState.UpToDate -> stringResource(R.string.settings_update_uptodate)
        is UpdateUiState.Error -> updateState.title
        else -> stringResource(R.string.settings_about_update_header)
    }
    val statusSub = when (updateState) {
        is UpdateUiState.Available -> stringResource(R.string.settings_update_press_ok)
        is UpdateUiState.Error -> updateState.message
        else -> stringResource(
            R.string.settings_update_sub_default,
            versionName,
            GitHubUpdateManager.DEFAULT_GITHUB_REPO
        )
    }
    val badgeColor = when (updateState) {
        is UpdateUiState.Available,
        is UpdateUiState.ReadyToInstall -> palette.liveEmerald
        is UpdateUiState.Error -> palette.recordingRed
        else -> if (palette.isDark) Color(0xFF8AB4F8) else palette.broadcastBlue
    }

    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.015f else 1f,
        animationSpec = spring(dampingRatio = 0.80f, stiffness = Spring.StiffnessMedium),
        label = "sys_update_scale"
    )

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (isFocused) Color(0xFFF1F3F4) else if (palette.isDark) Color(0xFF1E1F24) else palette.surface,
        border = BorderStroke(
            1.dp,
            if (isFocused) Color.Transparent else if (palette.isDark) Color(0xFF2F3138) else palette.outlineSubtle
        ),
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .onFocusChanged { isFocused = it.isFocused }
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = if (isFocused) Color(0xFF1A73E8).copy(alpha = 0.14f) else badgeColor.copy(alpha = 0.16f),
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (updateState is UpdateUiState.UpToDate) Icons.Rounded.Check else AppIcons.SystemUpdate,
                        contentDescription = null,
                        tint = if (isFocused) Color(0xFF1A73E8) else badgeColor,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = statusTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isFocused) Color(0xFF1F1F1F) else if (palette.isDark) Color(0xFFF1F3F4) else palette.textPrimary
                )
                Text(
                    text = statusSub,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isFocused) Color(0xFF444746) else if (palette.isDark) Color(0xFF9AA0A6) else palette.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = if (isFocused) Color(0xFF1F1F1F) else Color(0xFF9AA0A6)
            )
        }
    }
}

@Composable
private fun SettingsAddUrlDialog(
    onDismiss: () -> Unit,
    onConfirm: (url: String, customName: String?) -> Unit
) {
    var url by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }

    TvAlertDialog(
        onDismissRequest = onDismiss,
        title = stringResource(R.string.settings_add_url_dialog_title),
        content = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text(stringResource(R.string.settings_url_label)) },
                    placeholder = { Text("https://example.com/playlist.m3u") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Uri,
                        imeAction = ImeAction.Next
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("url_input")
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.settings_name_optional_label)) },
                    placeholder = { Text(stringResource(R.string.settings_name_placeholder)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            if (url.isNotBlank()) onConfirm(url, name.ifBlank { null })
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("playlist_name_input")
                )
            }
        },
        confirmButton = {
            TvDialogPillButton(
                label = stringResource(R.string.action_add),
                isPrimary = true,
                enabled = url.isNotBlank(),
                testTag = "confirm_add_url_button",
                onClick = { onConfirm(url, name.ifBlank { null }) }
            )
        },
        dismissButton = {
            TvDialogPillButton(
                label = stringResource(R.string.action_cancel),
                onClick = onDismiss
            )
        }
    )
}

@Composable
private fun TvPreferenceSourceRow(
    playlist: PlaylistEntity,
    enabled: Boolean,
    onDelete: () -> Unit
) {
    val palette = LocalAppColors.current
    var isDeleteFocused by remember { mutableStateOf(false) }
    val deleteScale by animateFloatAsState(
        targetValue = if (isDeleteFocused) 1.08f else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
        label = "source_delete_scale"
    )
    val primaryInk = if (palette.isDark) Color(0xFFF1F3F4) else palette.textPrimary
    val secondaryInk = if (palette.isDark) Color(0xFF9AA0A6) else palette.textSecondary

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (palette.isDark) Color(0xFF1D1F25) else palette.surface,
        border = BorderStroke(
            width = if (isDeleteFocused) 1.5.dp else 1.dp,
            color = if (isDeleteFocused) palette.recordingRed else if (palette.isDark) Color(0xFF2D3038) else palette.outlineSubtle
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_source_row_${playlist.id}")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp)
        ) {
            Icon(
                imageVector = AppIcons.PlaylistPlay,
                contentDescription = null,
                tint = if (palette.isDark) Color(0xFF8AB4F8) else palette.broadcastBlue,
                modifier = Modifier.size(21.dp)
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = playlist.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                    color = primaryInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(R.string.settings_channels_count, playlist.channelCount),
                    style = MaterialTheme.typography.bodySmall,
                    color = secondaryInk,
                    maxLines = 1
                )
            }
            Surface(
                onClick = onDelete,
                enabled = enabled,
                shape = CircleShape,
                color = if (isDeleteFocused) palette.recordingRed else palette.recordingRed.copy(alpha = 0.14f),
                border = if (isDeleteFocused) BorderStroke(1.5.dp, Color.White) else null,
                modifier = Modifier
                    .size(48.dp)
                    .graphicsLayer {
                        scaleX = deleteScale
                        scaleY = deleteScale
                    }
                    .onFocusChanged { isDeleteFocused = it.isFocused }
                    .testTag("settings_delete_playlist_${playlist.id}")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = AppIcons.DeleteOutline,
                        contentDescription = stringResource(R.string.action_delete),
                        tint = if (isDeleteFocused) Color.White else palette.recordingRed,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }
        }
    }
}
