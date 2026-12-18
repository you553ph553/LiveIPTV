package com.example.ui.screens

import android.content.Context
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.BuildConfig
import com.example.R
import com.example.data.AppSettings
import com.example.data.AspectMode
import com.example.data.BufferPreset
import com.example.data.GitHubUpdateManager
import com.example.data.UpdateUiState
import com.example.ui.components.TopNavBar
import com.example.ui.components.TopTab
import com.example.ui.theme.BroadcastBlue
import com.example.ui.theme.CinemaBackground
import com.example.ui.theme.CinemaBackgroundTop
import com.example.ui.theme.CinemaSurface
import com.example.ui.theme.CinemaSurfaceVariant
import com.example.ui.theme.LiveEmerald
import com.example.ui.theme.RecordingRed
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.util.Locale

private val RECORD_LIMIT_OPTIONS = listOf(
    0 to "Illimitée",
    30 to "30 minutes",
    60 to "1 heure",
    120 to "2 heures",
    180 to "3 heures"
)

private val OVERLAY_TIMEOUT_OPTIONS = listOf(2, 4, 6, 7, 10)
private val SettingsBgBrush = Brush.verticalGradient(colors = listOf(CinemaBackgroundTop, CinemaBackground))
private val SettingCardShape = RoundedCornerShape(14.dp)
private val FocusedSettingBorder = BorderStroke(2.dp, Color.White)
private val UnfocusedSettingBorder = BorderStroke(1.dp, CinemaSurfaceVariant)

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
    onNavigateMultiView: () -> Unit,
    onNavigateRecordings: () -> Unit,
    onResumeLastChange: (Boolean) -> Unit,
    onPipEnabledChange: (Boolean) -> Unit,
    onBgAudioEnabledChange: (Boolean) -> Unit,
    onShowLogosChange: (Boolean) -> Unit,
    onBufferPresetChange: (BufferPreset) -> Unit,
    onMultiViewCountChange: (Int) -> Unit,
    onRecLimitMinutesChange: (Int) -> Unit,
    onClearRecents: () -> Unit,
    onAspectModeChange: (AspectMode) -> Unit,
    onKeepScreenOnChange: (Boolean) -> Unit,
    onAutoPlayNextChange: (Boolean) -> Unit,
    onOverlayTimeoutChange: (Int) -> Unit,
    onUserAgentChange: (String) -> Unit,
    onGithubRepoChange: (String) -> Unit,
    onCheckUpdates: () -> Unit,
    onDownloadAndInstallUpdate: (Context) -> Unit,
    onOpenInstallPermission: (Context) -> Unit,
    onRetryInstallUpdate: (Context) -> Unit,
    onDismissUpdateDialog: () -> Unit,
    autoOpenUpdateDialog: Boolean = false,
    onConsumeAutoOpenUpdate: () -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val snackbarHostState = remember { SnackbarHostState() }
    var showUserAgentDialog by remember { mutableStateOf(false) }
    var showGithubRepoDialog by remember { mutableStateOf(false) }
    var showUpdateDialog by remember { mutableStateOf(false) }
    var showClearHistoryDialog by remember { mutableStateOf(false) }
    val latestUpdateState by rememberUpdatedState(updateState)

    LaunchedEffect(autoOpenUpdateDialog) {
        if (autoOpenUpdateDialog) {
            onConsumeAutoOpenUpdate()
            showUpdateDialog = true
            if (latestUpdateState !is UpdateUiState.Available &&
                latestUpdateState !is UpdateUiState.Downloading &&
                latestUpdateState !is UpdateUiState.ReadyToInstall &&
                latestUpdateState !is UpdateUiState.NeedsInstallPermission
            ) {
                onCheckUpdates()
            }
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME &&
                latestUpdateState is UpdateUiState.NeedsInstallPermission &&
                GitHubUpdateManager.canInstallPackages(context)
            ) {
                onRetryInstallUpdate(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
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
                .background(SettingsBgBrush)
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
                    onNavigateMultiView = onNavigateMultiView,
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
                            }

                            SettingsListColumn(
                                settings = settings,
                                updateState = updateState,
                                recordingsPath = recordingsPath,
                                onResumeLastChange = onResumeLastChange,
                                onPipEnabledChange = onPipEnabledChange,
                                onBgAudioEnabledChange = onBgAudioEnabledChange,
                                onShowLogosChange = onShowLogosChange,
                                onBufferPresetChange = onBufferPresetChange,
                                onMultiViewCountChange = onMultiViewCountChange,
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
                                        showUpdateDialog = true
                                        if (updateState !is UpdateUiState.Available &&
                                            updateState !is UpdateUiState.Downloading &&
                                            updateState !is UpdateUiState.ReadyToInstall &&
                                            updateState !is UpdateUiState.NeedsInstallPermission
                                        ) {
                                            onCheckUpdates()
                                        }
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
                                onResumeLastChange = onResumeLastChange,
                                onPipEnabledChange = onPipEnabledChange,
                                onBgAudioEnabledChange = onBgAudioEnabledChange,
                                onShowLogosChange = onShowLogosChange,
                                onBufferPresetChange = onBufferPresetChange,
                                onMultiViewCountChange = onMultiViewCountChange,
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
                                        showUpdateDialog = true
                                        if (updateState !is UpdateUiState.Available &&
                                            updateState !is UpdateUiState.Downloading &&
                                            updateState !is UpdateUiState.ReadyToInstall &&
                                            updateState !is UpdateUiState.NeedsInstallPermission
                                        ) {
                                            onCheckUpdates()
                                        }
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
                        showUpdateDialog = true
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

    if (showUpdateDialog) {
        AlertDialog(
            onDismissRequest = {
                if (updateState !is UpdateUiState.Downloading) {
                    showUpdateDialog = false
                    onDismissUpdateDialog()
                }
            },
            title = { Text(stringResource(R.string.update_section_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    when (updateState) {
                        UpdateUiState.Idle,
                        UpdateUiState.Checking -> {
                            Text("Recherche de la dernière release sur ${settings.githubRepo}…")
                            LinearProgressIndicator(
                                modifier = Modifier.fillMaxWidth(),
                                color = BroadcastBlue
                            )
                        }
                        is UpdateUiState.UpToDate -> {
                            Text(
                                text = "Votre application est à jour (v${updateState.currentVersion}).\nDernière release GitHub : ${updateState.latestVersion}",
                                color = LiveEmerald
                            )
                        }
                        is UpdateUiState.Available -> {
                            Text(
                                text = "Nouvelle version disponible : ${updateState.release.tagName} (actuelle v${updateState.currentVersion})",
                                color = TextPrimary
                            )
                            val sizeText = if (updateState.release.apkSizeBytes > 0L) {
                                String.format(Locale.US, " (%.1f Mo)", updateState.release.apkSizeBytes / (1024f * 1024f))
                            } else {
                                ""
                            }
                            Text(
                                text = "Fichier : ${updateState.release.apkName}$sizeText",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                            if (updateState.release.notes.isNotBlank()) {
                                Text(
                                    text = updateState.release.notes.take(800),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary,
                                    modifier = Modifier
                                        .heightIn(max = 150.dp)
                                        .verticalScroll(rememberScrollState())
                                )
                            }
                        }
                        is UpdateUiState.Downloading -> {
                            Text("Téléchargement de ${updateState.release.tagName}…")
                            if (updateState.totalMb > 0f) {
                                LinearProgressIndicator(
                                    progress = { updateState.progress },
                                    modifier = Modifier.fillMaxWidth(),
                                    color = BroadcastBlue
                                )
                                Text(
                                    text = String.format(
                                        Locale.US,
                                        "%.1f Mo / %.1f Mo (%d%%)",
                                        updateState.downloadedMb,
                                        updateState.totalMb,
                                        (updateState.progress * 100).toInt()
                                    ),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary
                                )
                            } else {
                                LinearProgressIndicator(
                                    modifier = Modifier.fillMaxWidth(),
                                    color = BroadcastBlue
                                )
                            }
                        }
                        is UpdateUiState.ReadyToInstall -> {
                            Text(
                                text = "APK ${updateState.release.tagName} prêt à installer.",
                                color = LiveEmerald
                            )
                        }
                        is UpdateUiState.NeedsInstallPermission -> {
                            Text(
                                text = "Autorisez « Installer des applis inconnues » pour Live IPTV dans les paramètres Android, puis appuyez sur Installer.",
                                color = TextPrimary
                            )
                        }
                        is UpdateUiState.Error -> {
                            Text(
                                text = updateState.message,
                                color = RecordingRed
                            )
                        }
                    }
                }
            },
            confirmButton = {
                when (updateState) {
                    is UpdateUiState.Available -> {
                        Button(
                            onClick = { onDownloadAndInstallUpdate(context) },
                            modifier = Modifier.testTag("install_update_button")
                        ) {
                            Text(stringResource(R.string.update_install_action))
                        }
                    }
                    is UpdateUiState.ReadyToInstall -> {
                        Button(
                            onClick = { onRetryInstallUpdate(context) },
                            modifier = Modifier.testTag("launch_apk_install_button")
                        ) {
                            Text("Installer l'APK")
                        }
                    }
                    is UpdateUiState.NeedsInstallPermission -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = { onOpenInstallPermission(context) }) {
                                Text("Autoriser")
                            }
                            Button(onClick = { onRetryInstallUpdate(context) }) {
                                Text("Installer")
                            }
                        }
                    }
                    is UpdateUiState.Error -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(
                                onClick = {
                                    val repo = settings.githubRepo.ifBlank { GitHubUpdateManager.DEFAULT_GITHUB_REPO }
                                    GitHubUpdateManager.openUrlInBrowser(
                                        context,
                                        "https://github.com/$repo/releases"
                                    )
                                }
                            ) {
                                Text("GitHub")
                            }
                            Button(onClick = onCheckUpdates) {
                                Text("Revérifier")
                            }
                        }
                    }
                    is UpdateUiState.UpToDate -> {
                        Button(onClick = onCheckUpdates) {
                            Text("Revérifier")
                        }
                    }
                    else -> Unit
                }
            },
            dismissButton = {
                if (updateState !is UpdateUiState.Downloading) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (updateState is UpdateUiState.Available) {
                            TextButton(onClick = onCheckUpdates) {
                                Text("Revérifier")
                            }
                        }
                        TextButton(
                            onClick = {
                                showUpdateDialog = false
                                onDismissUpdateDialog()
                            }
                        ) {
                            Text(stringResource(R.string.action_cancel))
                        }
                    }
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
    onResumeLastChange: (Boolean) -> Unit,
    onPipEnabledChange: (Boolean) -> Unit,
    onBgAudioEnabledChange: (Boolean) -> Unit,
    onShowLogosChange: (Boolean) -> Unit,
    onBufferPresetChange: (BufferPreset) -> Unit,
    onMultiViewCountChange: (Int) -> Unit,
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
        else -> "Vérifier"
    }
    val updateValueColor = when (updateState) {
        is UpdateUiState.Available,
        is UpdateUiState.ReadyToInstall -> LiveEmerald
        else -> BroadcastBlue
    }

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(bottom = 16.dp),
        modifier = modifier
    ) {
        item(key = "github_update_check") {
            SettingValueRow(
                title = stringResource(R.string.update_section_title),
                description = if (settings.githubRepo.isBlank()) {
                    "Appuyez pour configurer votre dépôt GitHub et installer les nouvelles versions."
                } else {
                    "Dépôt : ${settings.githubRepo} • Version actuelle v${BuildConfig.VERSION_NAME}"
                },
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

        item(key = "show_logos") {
            SettingSwitchRow(
                title = "Afficher les logos des chaînes",
                description = "Désactivez pour accélérer les très grandes listes.",
                checked = settings.showLogos,
                testTag = "setting_show_logos",
                onToggle = { onShowLogosChange(!settings.showLogos) }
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

        item(key = "multi_count") {
            SettingValueRow(
                title = "Fenêtres du multi-écran",
                description = "Nombre de chaînes affichées en même temps (2 à 4).",
                valueText = "${settings.multiViewCount} fenêtres",
                testTag = "setting_multi_count",
                onClick = {
                    val next = if (settings.multiViewCount >= 4) 2 else settings.multiViewCount + 1
                    onMultiViewCountChange(next)
                }
            )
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
private fun SettingValueRow(
    title: String,
    description: String,
    valueText: String,
    valueColor: Color = BroadcastBlue,
    testTag: String,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }

    Surface(
        shape = SettingCardShape,
        color = if (isFocused) CinemaSurfaceVariant else CinemaSurface,
        border = if (isFocused) FocusedSettingBorder else UnfocusedSettingBorder,
        modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged { isFocused = it.isFocused }
            .clip(SettingCardShape)
            .clickable(onClick = onClick)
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
                if (description.isNotBlank()) {
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(text = description, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                }
            }
            if (valueText.isNotBlank()) {
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = valueText,
                    style = MaterialTheme.typography.labelLarge,
                    color = valueColor
                )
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
    var isFocused by remember { mutableStateOf(false) }

    Surface(
        shape = SettingCardShape,
        color = if (isFocused) CinemaSurfaceVariant else CinemaSurface,
        border = if (isFocused) FocusedSettingBorder else UnfocusedSettingBorder,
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
