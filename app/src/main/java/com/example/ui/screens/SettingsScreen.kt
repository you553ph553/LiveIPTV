package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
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
import com.example.data.ThemeMode
import com.example.data.UpdateUiState
import com.example.ui.components.AppIcons
import com.example.ui.components.TopTab
import com.example.ui.components.TvSideNavScaffold
import com.example.ui.theme.LocalAppColors

private val RECORD_LIMIT_OPTIONS = listOf(
    0 to "Illimitée",
    30 to "30 minutes",
    60 to "1 heure",
    120 to "2 heures",
    180 to "3 heures"
)

private val OVERLAY_TIMEOUT_OPTIONS = listOf(2, 4, 6, 7, 10)
private val SettingCardShape = RoundedCornerShape(18.dp)
private val ThemePillShape = RoundedCornerShape(12.dp)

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
    onAddUrl: (url: String, customName: String?) -> Unit = { _, _ -> },
    onAddFileUri: (uri: Uri) -> Unit = {}
) {
    val palette = LocalAppColors.current
    val bgBrush = remember(palette.backgroundTop, palette.background) {
        Brush.verticalGradient(colors = listOf(palette.backgroundTop, palette.background))
    }
    val snackbarHostState = remember { SnackbarHostState() }
    var showAddUrlDialog by rememberSaveable { mutableStateOf(false) }
    var showUserAgentDialog by remember { mutableStateOf(false) }
    var showClearHistoryDialog by remember { mutableStateOf(false) }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onAddFileUri(uri)
        }
    }

    LaunchedEffect(feedbackMessage) {
        if (!feedbackMessage.isNullOrBlank()) {
            snackbarHostState.showSnackbar(feedbackMessage)
            onClearFeedback()
        }
    }

    Scaffold(
        containerColor = palette.background,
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
                .background(bgBrush)
                .padding(innerPadding)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 1240.dp)
            ) {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 20.dp, vertical = 16.dp)
                ) {
                    val useTwoColumns = maxWidth >= 740.dp
                    if (useTwoColumns) {
                        Row(modifier = Modifier.fillMaxSize()) {
                            // Left TV branding & quick status panel
                            Column(
                                modifier = Modifier
                                    .width(292.dp)
                                    .fillMaxHeight()
                                    .padding(top = 12.dp, end = 26.dp),
                                verticalArrangement = Arrangement.spacedBy(18.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(22.dp),
                                    color = palette.broadcastBlue.copy(alpha = if (palette.isDark) 0.18f else 0.12f),
                                    border = BorderStroke(
                                        1.dp,
                                        Brush.verticalGradient(
                                            colors = listOf(
                                                Color.White.copy(alpha = if (palette.isDark) 0.36f else 0.72f),
                                                palette.broadcastBlue.copy(alpha = 0.32f)
                                            )
                                        )
                                    ),
                                    shadowElevation = if (palette.isDark) 8.dp else 2.dp,
                                    modifier = Modifier.size(64.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.Settings,
                                            contentDescription = null,
                                            tint = palette.broadcastBlue,
                                            modifier = Modifier.size(32.dp)
                                        )
                                    }
                                }

                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = stringResource(R.string.nav_settings),
                                        style = MaterialTheme.typography.headlineLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = palette.textPrimary
                                    )
                                    Text(
                                        text = stringResource(R.string.settings_subtitle),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = palette.textSecondary
                                    )
                                }

                                // Status summary frosted glass card
                                Surface(
                                    shape = RoundedCornerShape(26.dp),
                                    color = palette.surface.copy(alpha = if (palette.isDark) 0.68f else 0.94f),
                                    border = BorderStroke(1.dp, palette.glassBorder.copy(alpha = if (palette.isDark) 0.22f else 0.72f)),
                                    shadowElevation = if (palette.isDark) 10.dp else 2.dp
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        SidebarStatRow(
                                            label = "Version",
                                            value = "v${BuildConfig.VERSION_NAME}",
                                            valueColor = palette.liveEmerald
                                        )
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(1.dp)
                                                .background(palette.outlineSubtle.copy(alpha = 0.5f))
                                        )
                                        SidebarStatRow(
                                            label = "Thème",
                                            value = settings.themeMode.label,
                                            valueColor = palette.broadcastBlue
                                        )
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(1.dp)
                                                .background(palette.outlineSubtle.copy(alpha = 0.5f))
                                        )
                                        SidebarStatRow(
                                            label = "Format vidéo",
                                            value = settings.aspectMode.label,
                                            valueColor = palette.textPrimary
                                        )
                                    }
                                }
                            }

                            SettingsListColumn(
                                settings = settings,
                                updateState = updateState,
                                recordingsPath = recordingsPath,
                                isBusy = isBusy,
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
                                modifier = Modifier.weight(1f)
                            )
                        }
                    } else {
                        Column(modifier = Modifier.fillMaxSize()) {
                            Text(
                                text = stringResource(R.string.nav_settings),
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                color = palette.textPrimary
                            )
                            Text(
                                text = stringResource(R.string.settings_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            SettingsListColumn(
                                settings = settings,
                                updateState = updateState,
                                recordingsPath = recordingsPath,
                                isBusy = isBusy,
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
                                modifier = Modifier.weight(1f)
                            )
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
        AlertDialog(
            onDismissRequest = { showUserAgentDialog = false },
            title = { Text("User-Agent HTTP") },
            text = {
                OutlinedTextField(
                    value = uaText,
                    onValueChange = { uaText = it },
                    label = { Text("User-Agent") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUserAgentChange(uaText)
                        showUserAgentDialog = false
                    }
                ) {
                    Text(stringResource(R.string.action_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showUserAgentDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    if (showClearHistoryDialog) {
        AlertDialog(
            onDismissRequest = { showClearHistoryDialog = false },
            title = { Text("Effacer l'historique ?") },
            text = {
                Text("Supprime la liste « Récemment regardées » et la reprise automatique de la dernière chaîne.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showClearHistoryDialog = false
                        onClearRecents()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.recordingRed),
                    modifier = Modifier.testTag("confirm_clear_history_button")
                ) {
                    Text("Effacer")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearHistoryDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun SidebarStatRow(
    label: String,
    value: String,
    valueColor: Color
) {
    val palette = LocalAppColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = palette.textSecondary
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = valueColor,
            maxLines = 1
        )
    }
}

@Composable
private fun SettingsListColumn(
    settings: AppSettings,
    updateState: UpdateUiState,
    recordingsPath: String,
    isBusy: Boolean,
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
    modifier: Modifier = Modifier
) {
    val palette = LocalAppColors.current
    val recLimitLabel = remember(settings.recLimitMinutes) {
        RECORD_LIMIT_OPTIONS.firstOrNull { it.first == settings.recLimitMinutes }?.second ?: "Illimitée"
    }
    val updateValueText = when (updateState) {
        is UpdateUiState.Available -> "Maj ${updateState.release.tagName}"
        UpdateUiState.Checking -> "Vérification…"
        is UpdateUiState.Downloading -> "${(updateState.progress * 100).toInt()}%"
        is UpdateUiState.ReadyToInstall -> "Installer"
        is UpdateUiState.Error -> "Réessayer"
        else -> "Vérifier"
    }
    val updateValueColor = when (updateState) {
        is UpdateUiState.Available,
        is UpdateUiState.ReadyToInstall -> palette.liveEmerald
        is UpdateUiState.Error -> palette.recordingRed
        else -> palette.broadcastBlue
    }
    val updateDescription = when (updateState) {
        is UpdateUiState.Error -> "${updateState.title} — ${updateState.message}"
        else -> "Dépôt officiel fixe • ${GitHubUpdateManager.DEFAULT_GITHUB_REPO}"
    }

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(bottom = 32.dp),
        modifier = modifier
    ) {
        item(key = "header_playlists") {
            SettingsSectionHeader(title = "Listes de lecture (M3U)", topPadding = 0)
        }

        if (isBusy) {
            item(key = "playlists_busy") {
                LinearProgressIndicator(
                    color = palette.broadcastBlue,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(4.dp))
                )
            }
        }

        item(key = "add_m3u_url") {
            SettingValueRow(
                title = stringResource(R.string.add_m3u_url),
                description = "Importez une playlist IPTV depuis un lien HTTP ou HTTPS.",
                valueText = "Ajouter",
                valueColor = palette.broadcastBlue,
                leadingIcon = AppIcons.AddLink,
                enabled = !isBusy,
                testTag = "add_url_button",
                onClick = onOpenAddUrlDialog
            )
        }

        item(key = "add_m3u_file") {
            SettingValueRow(
                title = stringResource(R.string.add_m3u_file),
                description = "Sélectionnez un fichier .m3u ou .m3u8 sur l'appareil.",
                valueText = "Importer",
                valueColor = palette.liveEmerald,
                leadingIcon = AppIcons.FolderOpen,
                enabled = !isBusy,
                testTag = "add_file_button",
                onClick = onOpenFilePicker
            )
        }

        item(key = "header_updates") {
            SettingsSectionHeader(title = "Version & Mises à jour")
        }

        item(key = "github_update_check") {
            VersionUpdateSpotlightCard(
                versionName = BuildConfig.VERSION_NAME,
                description = updateDescription,
                actionLabel = updateValueText,
                accentColor = updateValueColor,
                testTag = "setting_check_updates",
                onClick = onClickCheckUpdates
            )
        }

        item(key = "header_appearance") {
            SettingsSectionHeader(title = "Apparence")
        }

        item(key = "theme_mode") {
            ThemeModeSelectorCard(
                selectedMode = settings.themeMode,
                onSelectMode = onThemeModeChange
            )
        }

        item(key = "show_logos") {
            SettingSwitchRow(
                title = "Afficher les logos des chaînes",
                description = "Désactivez pour accélérer les très grandes listes.",
                leadingIcon = AppIcons.Tv,
                checked = settings.showLogos,
                testTag = "setting_show_logos",
                onToggle = { onShowLogosChange(!settings.showLogos) }
            )
        }

        item(key = "header_playback") {
            SettingsSectionHeader(title = "Lecture & Lecteur")
        }

        item(key = "resume_last") {
            SettingSwitchRow(
                title = "Reprendre la dernière chaîne",
                description = "Ouvre directement la dernière chaîne regardée au lancement.",
                leadingIcon = Icons.Rounded.PlayArrow,
                checked = settings.resumeLast,
                testTag = "setting_resume_last",
                onToggle = { onResumeLastChange(!settings.resumeLast) }
            )
        }

        item(key = "pip") {
            SettingSwitchRow(
                title = "Picture-in-Picture (PiP)",
                description = "La chaîne continue dans une fenêtre flottante quand vous quittez.",
                leadingIcon = AppIcons.PictureInPictureAlt,
                checked = settings.pipEnabled,
                testTag = "setting_pip",
                onToggle = { onPipEnabledChange(!settings.pipEnabled) }
            )
        }

        item(key = "bg_audio") {
            SettingSwitchRow(
                title = "Audio en arrière-plan",
                description = "Le son continue dans les menus d'Android TV (sans PiP).",
                leadingIcon = AppIcons.LiveTv,
                checked = settings.bgAudioEnabled,
                testTag = "setting_bg_audio",
                onToggle = { onBgAudioEnabledChange(!settings.bgAudioEnabled) }
            )
        }

        item(key = "buffer") {
            SettingValueRow(
                title = "Mémoire tampon (buffer)",
                description = "Plus élevée = lecture plus stable, démarrage plus lent.",
                valueText = settings.bufferPreset.label,
                leadingIcon = AppIcons.PlaylistPlay,
                testTag = "setting_buffer",
                onClick = {
                    val presets = BufferPreset.entries
                    val next = presets[(presets.indexOf(settings.bufferPreset) + 1) % presets.size]
                    onBufferPresetChange(next)
                }
            )
        }

        item(key = "aspect_mode") {
            SettingValueRow(
                title = "Format vidéo",
                description = "Ajuster, remplir ou étirer l'image du lecteur.",
                valueText = settings.aspectMode.label,
                leadingIcon = AppIcons.GridView,
                testTag = "setting_aspect_mode",
                onClick = {
                    val modes = AspectMode.entries
                    val next = modes[(modes.indexOf(settings.aspectMode) + 1) % modes.size]
                    onAspectModeChange(next)
                }
            )
        }

        item(key = "keep_screen_on") {
            SettingSwitchRow(
                title = "Garder l'écran allumé",
                description = "Empêcher la mise en veille pendant la lecture TV.",
                leadingIcon = AppIcons.Tv,
                checked = settings.keepScreenOn,
                testTag = "setting_keep_screen_on",
                onToggle = { onKeepScreenOnChange(!settings.keepScreenOn) }
            )
        }

        item(key = "auto_next") {
            SettingSwitchRow(
                title = "Zapping automatique sur erreur",
                description = "Passe à la chaîne suivante si un flux ne répond pas.",
                leadingIcon = AppIcons.LiveTv,
                checked = settings.autoPlayNextOnError,
                testTag = "setting_auto_next",
                onToggle = { onAutoPlayNextChange(!settings.autoPlayNextOnError) }
            )
        }

        item(key = "overlay_timeout") {
            SettingValueRow(
                title = "Durée de l'overlay lecteur",
                description = "Délai avant le masquage automatique des contrôles.",
                valueText = "${settings.overlayTimeoutSeconds} s",
                leadingIcon = AppIcons.ViewList,
                testTag = "setting_overlay_timeout",
                onClick = {
                    val idx = OVERLAY_TIMEOUT_OPTIONS.indexOf(settings.overlayTimeoutSeconds)
                    val next = OVERLAY_TIMEOUT_OPTIONS[(idx + 1) % OVERLAY_TIMEOUT_OPTIONS.size]
                    onOverlayTimeoutChange(next)
                }
            )
        }

        item(key = "header_system") {
            SettingsSectionHeader(title = "Enregistrements & Système")
        }

        item(key = "rec_limit") {
            SettingValueRow(
                title = "Durée maximale d'enregistrement",
                description = "Arrêt automatique passé ce délai.",
                valueText = recLimitLabel,
                valueColor = palette.recordingRed,
                leadingIcon = AppIcons.FiberManualRecord,
                testTag = "setting_rec_limit",
                onClick = {
                    val idx = RECORD_LIMIT_OPTIONS.indexOfFirst { it.first == settings.recLimitMinutes }
                    val next = RECORD_LIMIT_OPTIONS[(idx + 1) % RECORD_LIMIT_OPTIONS.size].first
                    onRecLimitMinutesChange(next)
                }
            )
        }

        item(key = "user_agent") {
            SettingValueRow(
                title = "User-Agent réseau",
                description = "En-tête HTTP par défaut pour les flux et listes M3U.",
                valueText = settings.customUserAgent,
                leadingIcon = AppIcons.Public,
                testTag = "setting_user_agent",
                onClick = onOpenUserAgentDialog
            )
        }

        item(key = "rec_folder") {
            SettingValueRow(
                title = "Dossier des enregistrements",
                description = recordingsPath,
                valueText = "",
                leadingIcon = AppIcons.FolderOpen,
                testTag = "setting_rec_folder",
                onClick = {}
            )
        }

        item(key = "clear_history") {
            SettingValueRow(
                title = "Effacer l'historique « Récemment regardées »",
                description = "Supprime aussi la reprise automatique de la dernière chaîne.",
                valueText = "Effacer",
                valueColor = palette.recordingRed,
                leadingIcon = AppIcons.DeleteOutline,
                testTag = "setting_clear_history",
                onClick = onRequestClearHistory
            )
        }
    }
}

@Composable
private fun SettingsSectionHeader(
    title: String,
    topPadding: Int = 14
) {
    val palette = LocalAppColors.current
    Text(
        text = title.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.sp,
        color = palette.broadcastBlue,
        modifier = Modifier.padding(start = 6.dp, top = topPadding.dp, bottom = 2.dp)
    )
}

@Composable
private fun VersionUpdateSpotlightCard(
    versionName: String,
    description: String,
    actionLabel: String,
    accentColor: Color,
    testTag: String,
    onClick: () -> Unit
) {
    val palette = LocalAppColors.current
    var isFocused by remember { mutableStateOf(false) }

    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.015f else 1f,
        animationSpec = spring(dampingRatio = 0.80f, stiffness = Spring.StiffnessMedium),
        label = "update_card_scale"
    )
    val bgBrush = remember(isFocused, palette.surface, palette.surfaceElevated, palette.broadcastBlueDeep, palette.isDark) {
        if (isFocused) {
            Brush.horizontalGradient(listOf(palette.broadcastBlueDeep, palette.surfaceElevated))
        } else {
            Brush.horizontalGradient(
                listOf(
                    palette.surface,
                    if (palette.isDark) palette.surfaceVariant else palette.surfaceElevated.copy(alpha = 0.5f)
                )
            )
        }
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = Color.Transparent,
        border = BorderStroke(
            if (isFocused) 2.dp else 1.dp,
            if (isFocused) palette.focusBorder else accentColor.copy(alpha = 0.36f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .onFocusChanged { isFocused = it.isFocused }
            .clip(RoundedCornerShape(20.dp))
            .background(bgBrush)
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = accentColor.copy(alpha = if (palette.isDark) 0.18f else 0.14f),
                modifier = Modifier.size(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = AppIcons.SystemUpdate,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Live IPTV v$versionName",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary
                    )
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .background(accentColor, CircleShape)
                    )
                }
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = accentColor.copy(alpha = if (palette.isDark) 0.22f else 0.15f)
            ) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = accentColor,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                )
            }
        }
    }
}

@Composable
private fun ThemeModeSelectorCard(
    selectedMode: ThemeMode,
    onSelectMode: (ThemeMode) -> Unit
) {
    val palette = LocalAppColors.current
    Surface(
        shape = SettingCardShape,
        color = palette.surface,
        border = BorderStroke(1.dp, palette.outlineSubtle.copy(alpha = 0.72f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Thème de l'interface",
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.textPrimary
                )
                Text(
                    text = selectedMode.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ThemeMode.entries.forEach { mode ->
                    var isFocused by remember { mutableStateOf(false) }
                    val isSelected = mode == selectedMode
                    val scale by animateFloatAsState(
                        targetValue = if (isFocused) 1.04f else 1f,
                        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium),
                        label = "theme_pill_scale"
                    )
                    val bgColor = when {
                        isFocused -> palette.focusBorder
                        isSelected -> palette.broadcastBlue.copy(alpha = if (palette.isDark) 0.22f else 0.14f)
                        else -> palette.surfaceVariant
                    }
                    val border = when {
                        isFocused -> BorderStroke(2.dp, palette.focusBorder)
                        isSelected -> BorderStroke(1.5.dp, palette.broadcastBlue)
                        else -> BorderStroke(1.dp, palette.outlineSubtle.copy(alpha = 0.65f))
                    }
                    val labelColor = when {
                        isFocused -> palette.onFocusPill
                        isSelected -> palette.broadcastBlue
                        else -> palette.textPrimary
                    }
                    val tag = when (mode) {
                        ThemeMode.DARK -> "theme_mode_dark"
                        ThemeMode.LIGHT -> "theme_mode_light"
                        ThemeMode.SYSTEM -> "theme_mode_system"
                    }

                    Surface(
                        shape = ThemePillShape,
                        color = bgColor,
                        border = border,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                            }
                            .onFocusChanged { isFocused = it.isFocused }
                            .clip(ThemePillShape)
                            .clickable { onSelectMode(mode) }
                            .testTag(tag)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp)
                        ) {
                            Text(
                                text = mode.label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (isSelected || isFocused) FontWeight.Bold else FontWeight.Medium,
                                color = labelColor,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingValueRow(
    title: String,
    description: String,
    valueText: String,
    valueColor: Color = LocalAppColors.current.broadcastBlue,
    leadingIcon: ImageVector? = null,
    enabled: Boolean = true,
    testTag: String,
    onClick: () -> Unit
) {
    val palette = LocalAppColors.current
    var isFocused by remember { mutableStateOf(false) }

    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.012f else 1f,
        animationSpec = spring(dampingRatio = 0.80f, stiffness = Spring.StiffnessMedium),
        label = "setting_row_scale"
    )

    Surface(
        shape = SettingCardShape,
        color = if (isFocused) palette.surfaceVariant else palette.surface,
        border = BorderStroke(
            if (isFocused) 2.dp else 1.dp,
            if (isFocused) palette.focusBorder else palette.outlineSubtle.copy(alpha = if (palette.isDark) 0.55f else 0.78f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .onFocusChanged { isFocused = it.isFocused }
            .clip(SettingCardShape)
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (leadingIcon != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = valueColor.copy(alpha = if (palette.isDark) 0.14f else 0.11f),
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = leadingIcon,
                            contentDescription = null,
                            tint = if (enabled) valueColor else palette.textSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(14.dp))
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.textPrimary
                )
                if (description.isNotBlank()) {
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (valueText.isNotBlank()) {
                Spacer(modifier = Modifier.width(12.dp))
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = valueColor.copy(alpha = if (palette.isDark) 0.16f else 0.12f)
                ) {
                    Text(
                        text = valueText,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = valueColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .widthIn(max = 180.dp)
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    description: String,
    checked: Boolean,
    testTag: String,
    leadingIcon: ImageVector? = null,
    onToggle: () -> Unit
) {
    val palette = LocalAppColors.current
    var isFocused by remember { mutableStateOf(false) }

    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.012f else 1f,
        animationSpec = spring(dampingRatio = 0.80f, stiffness = Spring.StiffnessMedium),
        label = "setting_switch_scale"
    )
    val tint = if (checked) palette.broadcastBlue else palette.textSecondary

    Surface(
        shape = SettingCardShape,
        color = if (isFocused) palette.surfaceVariant else palette.surface,
        border = BorderStroke(
            if (isFocused) 2.dp else 1.dp,
            if (isFocused) palette.focusBorder else palette.outlineSubtle.copy(alpha = if (palette.isDark) 0.55f else 0.78f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .onFocusChanged { isFocused = it.isFocused }
            .clip(SettingCardShape)
            .clickable(onClick = onToggle)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (leadingIcon != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = tint.copy(alpha = if (palette.isDark) 0.14f else 0.11f),
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = leadingIcon,
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(14.dp))
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.textPrimary
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Switch(
                checked = checked,
                onCheckedChange = null,
                colors = SwitchDefaults.colors(
                    checkedTrackColor = palette.broadcastBlue,
                    checkedThumbColor = palette.onPrimaryAction
                )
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

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Ajouter une adresse M3U") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("URL M3U / M3U8") },
                    placeholder = { Text("https://exemple.com/playlist.m3u") },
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
                    label = { Text("Nom (optionnel)") },
                    placeholder = { Text("Ma liste TV") },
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
            Button(
                onClick = { onConfirm(url, name.ifBlank { null }) },
                enabled = url.isNotBlank(),
                modifier = Modifier.testTag("confirm_add_url_button")
            ) {
                Text(stringResource(R.string.action_add))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}
