package com.example.ui.screens

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.data.AppSettings
import com.example.data.AspectMode
import com.example.data.BufferPreset
import com.example.data.GitHubUpdateManager
import com.example.data.ThemeMode
import com.example.data.UpdateUiState
import com.example.ui.components.AppIcons
import com.example.ui.components.TopNavBar
import com.example.ui.components.TopTab
import com.example.ui.theme.AlertRed
import com.example.ui.theme.BroadcastBlue
import com.example.ui.theme.CinemaBackground
import com.example.ui.theme.CinemaBackgroundTop
import com.example.ui.theme.CinemaSurface
import com.example.ui.theme.CinemaSurfaceElevated
import com.example.ui.theme.CinemaSurfaceVariant
import com.example.ui.theme.LiveEmerald
import com.example.ui.theme.LocalAppColors
import com.example.ui.theme.OnFocusPillColor
import com.example.ui.theme.RecordingRed
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

private val RECORD_LIMIT_OPTIONS = listOf(
    0 to "Illimitée",
    30 to "30 minutes",
    60 to "1 heure",
    120 to "2 heures",
    180 to "3 heures"
)

private val OVERLAY_TIMEOUT_OPTIONS = listOf(2, 4, 6, 7, 10)
private val SettingCardShape = RoundedCornerShape(14.dp)
private val ThemePillShape = RoundedCornerShape(10.dp)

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
    onGithubRepoChange: (String) -> Unit,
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
    var showGithubRepoDialog by remember { mutableStateOf(false) }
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
        containerColor = CinemaBackground,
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
                    activeTab = TopTab.SETTINGS,
                    onNavigateHome = onNavigateHome,
                    onNavigateChannels = onNavigateChannels,
                    onNavigateFavorites = onNavigateFavorites,
                    onNavigateRecordings = onNavigateRecordings,
                    onNavigateSettings = {}
                )

                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp, vertical = 12.dp)
                ) {
                    val useTwoColumns = maxWidth >= 720.dp
                    if (useTwoColumns) {
                        Row(modifier = Modifier.fillMaxSize()) {
                            Column(
                                modifier = Modifier
                                    .width(300.dp)
                                    .fillMaxHeight()
                                    .padding(top = 16.dp, end = 24.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Settings,
                                    contentDescription = null,
                                    tint = TextSecondary,
                                    modifier = Modifier.size(56.dp)
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                                Text(
                                    text = stringResource(R.string.nav_settings),
                                    style = MaterialTheme.typography.headlineLarge,
                                    color = TextPrimary
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = stringResource(R.string.settings_subtitle),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = TextSecondary
                                )
                                Spacer(modifier = Modifier.height(20.dp))
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = CinemaSurface,
                                    border = BorderStroke(1.dp, palette.outlineSubtle)
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = "Thème : ${settings.themeMode.label}",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = BroadcastBlue
                                        )
                                        Text(
                                            text = "Live IPTV v${BuildConfig.VERSION_NAME}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextSecondary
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
                                onOpenGithubRepoDialog = { showGithubRepoDialog = true },
                                onClickCheckUpdates = {
                                    if (settings.githubRepo.isBlank()) {
                                        showGithubRepoDialog = true
                                    } else {
                                        onCheckUpdates()
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    } else {
                        Column(modifier = Modifier.fillMaxSize()) {
                            Text(
                                text = stringResource(R.string.nav_settings),
                                style = MaterialTheme.typography.headlineMedium,
                                color = TextPrimary
                            )
                            Text(
                                text = stringResource(R.string.settings_subtitle),
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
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
                                onOpenGithubRepoDialog = { showGithubRepoDialog = true },
                                onClickCheckUpdates = {
                                    if (settings.githubRepo.isBlank()) {
                                        showGithubRepoDialog = true
                                    } else {
                                        onCheckUpdates()
                                    }
                                },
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

    if (showGithubRepoDialog) {
        var repoText by remember(settings.githubRepo) { mutableStateOf(settings.githubRepo) }
        AlertDialog(
            onDismissRequest = { showGithubRepoDialog = false },
            title = { Text(stringResource(R.string.update_section_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Entrez votre dépôt GitHub (utilisateur/depot ou URL complète) pour vérifier les Releases.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                    OutlinedTextField(
                        value = repoText,
                        onValueChange = { repoText = it },
                        label = { Text(stringResource(R.string.update_repo_hint)) },
                        placeholder = { Text(GitHubUpdateManager.DEFAULT_GITHUB_REPO) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("github_repo_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showGithubRepoDialog = false
                        onGithubRepoChange(repoText)
                        onOpenUpdateDialog()
                    },
                    modifier = Modifier.testTag("confirm_github_repo_button")
                ) {
                    Text(stringResource(R.string.action_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showGithubRepoDialog = false }) {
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
                    colors = ButtonDefaults.buttonColors(containerColor = RecordingRed),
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
    onOpenGithubRepoDialog: () -> Unit,
    onClickCheckUpdates: () -> Unit,
    modifier: Modifier = Modifier
) {
    val recLimitLabel = remember(settings.recLimitMinutes) {
        RECORD_LIMIT_OPTIONS.firstOrNull { it.first == settings.recLimitMinutes }?.second ?: "Illimitée"
    }
    val versionLabel = "${stringResource(R.string.settings_version_value)} v${BuildConfig.VERSION_NAME}"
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
        is UpdateUiState.ReadyToInstall -> LiveEmerald
        is UpdateUiState.Error -> AlertRed
        else -> BroadcastBlue
    }
    val updateDescription = when (updateState) {
        is UpdateUiState.Error -> "${updateState.title} — ${updateState.message}"
        else -> if (settings.githubRepo.isBlank()) {
            "Appuyez pour configurer votre dépôt GitHub et installer les nouvelles versions."
        } else {
            "Dépôt : ${settings.githubRepo} • Version actuelle v${BuildConfig.VERSION_NAME}"
        }
    }

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(bottom = 24.dp),
        modifier = modifier
    ) {
        item(key = "header_playlists") {
            SettingsSectionHeader(title = "Listes de lecture (M3U)", topPadding = 0)
        }

        if (isBusy) {
            item(key = "playlists_busy") {
                LinearProgressIndicator(
                    color = BroadcastBlue,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(4.dp))
                )
            }
        }

        item(key = "add_m3u_url") {
            SettingValueRow(
                title = stringResource(R.string.add_m3u_url),
                description = "Importez une playlist IPTV à partir d'un lien HTTP ou HTTPS.",
                valueText = "Ajouter",
                valueColor = BroadcastBlue,
                leadingIcon = AppIcons.AddLink,
                enabled = !isBusy,
                testTag = "add_url_button",
                onClick = onOpenAddUrlDialog
            )
        }

        item(key = "add_m3u_file") {
            SettingValueRow(
                title = stringResource(R.string.add_m3u_file),
                description = "Sélectionnez un fichier .m3u ou .m3u8 enregistré sur l'appareil.",
                valueText = "Importer",
                valueColor = LiveEmerald,
                leadingIcon = AppIcons.FolderOpen,
                enabled = !isBusy,
                testTag = "add_file_button",
                onClick = onOpenFilePicker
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
                checked = settings.showLogos,
                testTag = "setting_show_logos",
                onToggle = { onShowLogosChange(!settings.showLogos) }
            )
        }

        item(key = "header_updates") {
            SettingsSectionHeader(title = "Mises à jour")
        }

        item(key = "github_update_check") {
            SettingValueRow(
                title = stringResource(R.string.update_section_title),
                description = updateDescription,
                valueText = updateValueText,
                valueColor = updateValueColor,
                testTag = "setting_check_updates",
                onClick = onClickCheckUpdates
            )
        }

        item(key = "github_repo") {
            SettingValueRow(
                title = "Dépôt GitHub des Releases",
                description = "Source utilisée pour vérifier et installer les mises à jour APK.",
                valueText = settings.githubRepo.ifBlank { "Configurer" },
                testTag = "setting_github_repo",
                onClick = onOpenGithubRepoDialog
            )
        }

        item(key = "header_playback") {
            SettingsSectionHeader(title = "Lecture & Lecteur")
        }

        item(key = "resume_last") {
            SettingSwitchRow(
                title = "Reprendre la dernière chaîne",
                description = "Au lancement, l'application s'ouvre directement sur la dernière chaîne regardée.",
                checked = settings.resumeLast,
                testTag = "setting_resume_last",
                onToggle = { onResumeLastChange(!settings.resumeLast) }
            )
        }

        item(key = "pip") {
            SettingSwitchRow(
                title = "Picture-in-Picture (PIP)",
                description = "Quand vous quittez l'application (bouton Accueil), la chaîne continue dans une petite fenêtre.",
                checked = settings.pipEnabled,
                testTag = "setting_pip",
                onToggle = { onPipEnabledChange(!settings.pipEnabled) }
            )
        }

        item(key = "bg_audio") {
            SettingSwitchRow(
                title = "Audio en arrière-plan",
                description = "Le son continue quand vous allez dans les menus d'Android TV (sans PIP).",
                checked = settings.bgAudioEnabled,
                testTag = "setting_bg_audio",
                onToggle = { onBgAudioEnabledChange(!settings.bgAudioEnabled) }
            )
        }

        item(key = "buffer") {
            SettingValueRow(
                title = "Mémoire tampon (buffer)",
                description = "Plus élevée = lecture plus stable, mais démarrage plus lent.",
                valueText = settings.bufferPreset.label,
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
                description = "Ajuster à l'écran, remplir ou étirer l'image du lecteur.",
                valueText = settings.aspectMode.label,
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
                checked = settings.keepScreenOn,
                testTag = "setting_keep_screen_on",
                onToggle = { onKeepScreenOnChange(!settings.keepScreenOn) }
            )
        }

        item(key = "auto_next") {
            SettingSwitchRow(
                title = "Zapper automatiquement en cas d'erreur",
                description = "Passer à la chaîne suivante si un flux ne répond pas.",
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
                title = "Durée maximale d'un enregistrement",
                description = "L'enregistrement s'arrête tout seul passé ce délai.",
                valueText = recLimitLabel,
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
                description = "En-tête HTTP utilisé par défaut pour les flux et listes M3U.",
                valueText = settings.customUserAgent,
                testTag = "setting_user_agent",
                onClick = onOpenUserAgentDialog
            )
        }

        item(key = "rec_folder") {
            SettingValueRow(
                title = "Dossier des enregistrements",
                description = recordingsPath,
                valueText = "",
                testTag = "setting_rec_folder",
                onClick = {}
            )
        }

        item(key = "clear_history") {
            SettingValueRow(
                title = "Effacer l'historique « Récemment regardées »",
                description = "Supprime aussi la reprise automatique de la dernière chaîne.",
                valueText = "Effacer",
                valueColor = RecordingRed,
                testTag = "setting_clear_history",
                onClick = onRequestClearHistory
            )
        }

        item(key = "version") {
            SettingValueRow(
                title = "Version",
                description = "$versionLabel (${BuildConfig.APPLICATION_ID})",
                valueText = BuildConfig.VERSION_NAME,
                testTag = "setting_version",
                onClick = {}
            )
        }
    }
}

@Composable
private fun SettingsSectionHeader(
    title: String,
    topPadding: Int = 10
) {
    Text(
        text = title.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        color = BroadcastBlue,
        modifier = Modifier.padding(start = 6.dp, top = topPadding.dp, bottom = 2.dp)
    )
}

@Composable
private fun ThemeModeSelectorCard(
    selectedMode: ThemeMode,
    onSelectMode: (ThemeMode) -> Unit
) {
    val palette = LocalAppColors.current
    Surface(
        shape = SettingCardShape,
        color = CinemaSurface,
        border = BorderStroke(1.dp, palette.outlineSubtle),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = "Thème de l'interface",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
                Text(
                    text = selectedMode.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ThemeMode.entries.forEach { mode ->
                    var isFocused by remember { mutableStateOf(false) }
                    val isSelected = mode == selectedMode
                    val bgColor = when {
                        isFocused -> palette.focusBorder
                        isSelected -> BroadcastBlue.copy(alpha = if (palette.isDark) 0.22f else 0.14f)
                        else -> CinemaSurfaceElevated
                    }
                    val border = when {
                        isFocused -> BorderStroke(2.dp, palette.focusBorder)
                        isSelected -> BorderStroke(1.5.dp, BroadcastBlue)
                        else -> BorderStroke(1.dp, palette.outlineSubtle)
                    }
                    val labelColor = when {
                        isFocused -> OnFocusPillColor
                        isSelected -> BroadcastBlue
                        else -> TextPrimary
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
    valueColor: Color = BroadcastBlue,
    leadingIcon: ImageVector? = null,
    enabled: Boolean = true,
    testTag: String,
    onClick: () -> Unit
) {
    val palette = LocalAppColors.current
    var isFocused by remember { mutableStateOf(false) }

    Surface(
        shape = SettingCardShape,
        color = if (isFocused) CinemaSurfaceVariant else CinemaSurface,
        border = if (isFocused) BorderStroke(2.dp, palette.focusBorder) else BorderStroke(1.dp, palette.outlineSubtle),
        modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged { isFocused = it.isFocused }
            .clip(SettingCardShape)
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = if (enabled) valueColor else TextSecondary,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(14.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                if (description.isNotBlank()) {
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(text = description, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                }
            }
            if (valueText.isNotBlank()) {
                Spacer(modifier = Modifier.width(12.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = valueColor.copy(alpha = if (palette.isDark) 0.16f else 0.12f)
                ) {
                    Text(
                        text = valueText,
                        style = MaterialTheme.typography.labelLarge,
                        color = valueColor,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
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
    onToggle: () -> Unit
) {
    val palette = LocalAppColors.current
    var isFocused by remember { mutableStateOf(false) }

    Surface(
        shape = SettingCardShape,
        color = if (isFocused) CinemaSurfaceVariant else CinemaSurface,
        border = if (isFocused) BorderStroke(2.dp, palette.focusBorder) else BorderStroke(1.dp, palette.outlineSubtle),
        modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged { isFocused = it.isFocused }
            .clip(SettingCardShape)
            .clickable(onClick = onToggle)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Spacer(modifier = Modifier.height(3.dp))
                Text(text = description, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
            }
            Spacer(modifier = Modifier.width(12.dp))
            Switch(
                checked = checked,
                onCheckedChange = null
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
