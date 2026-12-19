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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.UpdateUiState
import com.example.ui.theme.LocalAppColors
import kotlinx.coroutines.delay
import java.util.Locale

@Composable
fun OtaUpdateDialog(
    updateState: UpdateUiState,
    githubRepo: String,
    onUpdateNow: () -> Unit,
    onCheckAgain: () -> Unit,
    onOpenInstallPermission: () -> Unit,
    onRetryInstall: () -> Unit,
    onOpenGithub: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalAppColors.current
    val primaryActionFocus = remember { FocusRequester() }
    val isDownloading = updateState is UpdateUiState.Downloading
    var showTechDetails by remember(updateState) { mutableStateOf(false) }

    LaunchedEffect(updateState::class) {
        delay(80L)
        runCatching { primaryActionFocus.requestFocus() }
    }

    Dialog(
        onDismissRequest = {
            if (!isDownloading) onDismiss()
        },
        properties = DialogProperties(
            dismissOnBackPress = !isDownloading,
            dismissOnClickOutside = !isDownloading,
            usePlatformDefaultWidth = false
        )
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .background(palette.scrimOverlay)
                .padding(horizontal = 24.dp, vertical = 18.dp)
                .testTag("ota_update_dialog")
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = palette.surface,
                border = BorderStroke(1.dp, palette.outlineSubtle),
                shadowElevation = if (palette.isDark) 0.dp else 12.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
            ) {
                Column(
                    modifier = Modifier
                        .padding(24.dp)
                        .focusGroup(),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Header
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val iconBg = when (updateState) {
                            is UpdateUiState.Error -> palette.errorContainer
                            is UpdateUiState.UpToDate,
                            is UpdateUiState.ReadyToInstall -> palette.successContainer
                            is UpdateUiState.NeedsInstallPermission -> palette.warningContainer
                            else -> palette.broadcastBlue.copy(alpha = 0.14f)
                        }
                        val iconTint = when (updateState) {
                            is UpdateUiState.Error -> palette.recordingRed
                            is UpdateUiState.UpToDate,
                            is UpdateUiState.ReadyToInstall -> palette.liveEmerald
                            is UpdateUiState.NeedsInstallPermission -> palette.warningText
                            else -> palette.broadcastBlue
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = iconBg,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = when (updateState) {
                                        is UpdateUiState.UpToDate -> Icons.Rounded.Check
                                        is UpdateUiState.Error -> AppIcons.WarningAmber
                                        else -> AppIcons.SystemUpdate
                                    },
                                    contentDescription = null,
                                    tint = iconTint,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = when (updateState) {
                                    is UpdateUiState.Available -> stringResource(R.string.update_dialog_title)
                                    is UpdateUiState.Downloading -> "Téléchargement en cours…"
                                    is UpdateUiState.ReadyToInstall -> "Mise à jour prête"
                                    is UpdateUiState.NeedsInstallPermission -> "Autorisation requise"
                                    is UpdateUiState.UpToDate -> "Application à jour"
                                    is UpdateUiState.Error -> updateState.title
                                    else -> stringResource(R.string.update_section_title)
                                },
                                style = MaterialTheme.typography.headlineSmall,
                                color = palette.textPrimary,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = githubRepo,
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Body
                    when (updateState) {
                        UpdateUiState.Idle,
                        UpdateUiState.Checking -> {
                            Text(
                                text = "Vérification de la dernière release sur GitHub…",
                                style = MaterialTheme.typography.bodyLarge,
                                color = palette.textSecondary
                            )
                            LinearProgressIndicator(
                                color = palette.broadcastBlue,
                                trackColor = palette.surfaceElevated,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                            )
                        }

                        is UpdateUiState.UpToDate -> {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = palette.successContainer,
                                border = BorderStroke(1.dp, palette.successBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Vous utilisez déjà la dernière version (v${updateState.currentVersion}).\nDernière release GitHub : ${updateState.latestVersion}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = palette.liveEmerald,
                                    modifier = Modifier.padding(14.dp)
                                )
                            }
                        }

                        is UpdateUiState.Available -> {
                            val rel = updateState.release
                            val sizeLabel = if (rel.apkSizeBytes > 0L) {
                                String.format(Locale.US, "%.1f Mo", rel.apkSizeBytes / (1024f * 1024f))
                            } else {
                                "Taille inconnue"
                            }

                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = palette.surfaceElevated,
                                border = BorderStroke(1.dp, palette.outlineSubtle),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = "v${updateState.currentVersion}",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = palette.textSecondary
                                        )
                                        Text(
                                            text = "→",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = palette.broadcastBlue
                                        )
                                        Text(
                                            text = rel.tagName,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = palette.liveEmerald
                                        )
                                    }
                                    Text(
                                        text = "${rel.apkName} • $sizeLabel",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (!rel.sha256.isNullOrBlank()) {
                                        Text(
                                            text = "Intégrité SHA-256 vérifiée automatiquement",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = palette.broadcastBlue,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }
                            }

                            if (rel.notes.isNotBlank()) {
                                Text(
                                    text = "Notes de version",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = palette.textPrimary
                                )
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = palette.panelInset,
                                    border = BorderStroke(1.dp, palette.outlineSubtle),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = rel.notes.take(1500),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = palette.textSecondary,
                                        modifier = Modifier
                                            .heightIn(max = 160.dp)
                                            .verticalScroll(rememberScrollState())
                                            .padding(12.dp)
                                    )
                                }
                            }
                        }

                        is UpdateUiState.Downloading -> {
                            Text(
                                text = "Récupération de ${updateState.release.apkName} (${updateState.release.tagName})…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (updateState.totalMb > 0f) {
                                LinearProgressIndicator(
                                    progress = { updateState.progress.coerceIn(0f, 1f) },
                                    color = palette.broadcastBlue,
                                    trackColor = palette.surfaceElevated,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .testTag("ota_download_progress")
                                )
                                Text(
                                    text = String.format(
                                        Locale.US,
                                        "%.1f Mo / %.1f Mo  •  %d%%",
                                        updateState.downloadedMb,
                                        updateState.totalMb,
                                        (updateState.progress * 100).toInt().coerceIn(0, 100)
                                    ),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = palette.broadcastBlue
                                )
                            } else {
                                LinearProgressIndicator(
                                    color = palette.broadcastBlue,
                                    trackColor = palette.surfaceElevated,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .testTag("ota_download_progress")
                                )
                                if (updateState.downloadedMb > 0f) {
                                    Text(
                                        text = String.format(Locale.US, "%.1f Mo téléchargés…", updateState.downloadedMb),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = palette.broadcastBlue
                                    )
                                }
                            }
                        }

                        is UpdateUiState.ReadyToInstall -> {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = palette.successContainer,
                                border = BorderStroke(1.dp, palette.successBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Le fichier ${updateState.release.tagName} est prêt. L'installation va mettre à jour Live IPTV sans supprimer vos listes ni vos favoris.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = palette.textPrimary,
                                    modifier = Modifier.padding(14.dp)
                                )
                            }
                        }

                        is UpdateUiState.NeedsInstallPermission -> {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = palette.warningContainer,
                                border = BorderStroke(1.dp, palette.warningText.copy(alpha = 0.45f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Pour installer la mise à jour sur Android TV, autorisez « Installer des applications inconnues » pour Live IPTV dans les paramètres système. L'installation reprendra automatiquement à votre retour.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = palette.textPrimary,
                                    modifier = Modifier.padding(14.dp)
                                )
                            }
                        }

                        is UpdateUiState.Error -> {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = palette.errorContainer,
                                border = BorderStroke(1.dp, palette.errorBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("ota_error_card")
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = updateState.message,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium,
                                        color = palette.textPrimary
                                    )
                                    if (updateState.hint.isNotBlank()) {
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = palette.surface.copy(alpha = 0.85f),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = "Conseil : ${updateState.hint}",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = palette.textSecondary,
                                                modifier = Modifier.padding(10.dp)
                                            )
                                        }
                                    }
                                    if (!updateState.technicalDetail.isNullOrBlank()) {
                                        Surface(
                                            onClick = { showTechDetails = !showTechDetails },
                                            shape = RoundedCornerShape(8.dp),
                                            color = palette.panelInset,
                                            modifier = Modifier.testTag("ota_error_details_toggle")
                                        ) {
                                            Text(
                                                text = if (showTechDetails) {
                                                    "Détail : ${updateState.technicalDetail}"
                                                } else {
                                                    "Afficher le détail technique"
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = palette.textSecondary,
                                                maxLines = if (showTechDetails) 3 else 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Actions
                    if (!isDownloading) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            when (updateState) {
                                is UpdateUiState.Available -> {
                                    OtaSecondaryButton(
                                        label = stringResource(R.string.update_action_later),
                                        testTag = "ota_later_button",
                                        onClick = onDismiss
                                    )
                                    OtaPrimaryButton(
                                        label = stringResource(R.string.update_action_now),
                                        testTag = "install_update_button",
                                        modifier = Modifier.focusRequester(primaryActionFocus),
                                        onClick = onUpdateNow
                                    )
                                }

                                is UpdateUiState.ReadyToInstall -> {
                                    OtaSecondaryButton(
                                        label = stringResource(R.string.update_action_later),
                                        testTag = "ota_later_button",
                                        onClick = onDismiss
                                    )
                                    OtaPrimaryButton(
                                        label = stringResource(R.string.update_action_install),
                                        testTag = "launch_apk_install_button",
                                        modifier = Modifier.focusRequester(primaryActionFocus),
                                        onClick = onRetryInstall
                                    )
                                }

                                is UpdateUiState.NeedsInstallPermission -> {
                                    OtaSecondaryButton(
                                        label = stringResource(R.string.update_action_later),
                                        testTag = "ota_later_button",
                                        onClick = onDismiss
                                    )
                                    OtaSecondaryButton(
                                        label = stringResource(R.string.update_action_install),
                                        testTag = "ota_retry_install_button",
                                        onClick = onRetryInstall
                                    )
                                    OtaPrimaryButton(
                                        label = stringResource(R.string.update_action_authorize),
                                        testTag = "ota_authorize_button",
                                        modifier = Modifier.focusRequester(primaryActionFocus),
                                        onClick = onOpenInstallPermission
                                    )
                                }

                                is UpdateUiState.Error -> {
                                    OtaSecondaryButton(
                                        label = stringResource(R.string.update_action_close),
                                        testTag = "ota_close_button",
                                        onClick = onDismiss
                                    )
                                    OtaSecondaryButton(
                                        label = "GitHub",
                                        testTag = "ota_github_button",
                                        onClick = onOpenGithub
                                    )
                                    OtaPrimaryButton(
                                        label = stringResource(R.string.action_retry),
                                        testTag = "ota_retry_button",
                                        modifier = Modifier.focusRequester(primaryActionFocus),
                                        onClick = onCheckAgain
                                    )
                                }

                                is UpdateUiState.UpToDate -> {
                                    OtaSecondaryButton(
                                        label = stringResource(R.string.update_action_recheck),
                                        testTag = "ota_recheck_button",
                                        onClick = onCheckAgain
                                    )
                                    OtaPrimaryButton(
                                        label = stringResource(R.string.update_action_close),
                                        testTag = "ota_close_button",
                                        modifier = Modifier.focusRequester(primaryActionFocus),
                                        onClick = onDismiss
                                    )
                                }

                                else -> {
                                    OtaSecondaryButton(
                                        label = stringResource(R.string.update_action_close),
                                        testTag = "ota_close_button",
                                        modifier = Modifier.focusRequester(primaryActionFocus),
                                        onClick = onDismiss
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OtaPrimaryButton(
    label: String,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val palette = LocalAppColors.current
    var isFocused by remember { mutableStateOf(false) }
    val bg = when {
        isFocused && palette.isDark -> palette.textPrimary
        isFocused -> palette.textPrimary
        else -> palette.broadcastBlue
    }
    val fg = when {
        isFocused -> palette.onFocusPill
        else -> palette.onPrimaryAction
    }
    Button(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = bg,
            contentColor = fg
        ),
        border = if (isFocused) BorderStroke(2.dp, palette.broadcastBlue) else null,
        modifier = modifier
            .heightIn(min = 48.dp)
            .onFocusChanged { isFocused = it.isFocused }
            .testTag(testTag)
    ) {
        Text(
            text = label,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

@Composable
private fun OtaSecondaryButton(
    label: String,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val palette = LocalAppColors.current
    var isFocused by remember { mutableStateOf(false) }
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(
            if (isFocused) 2.dp else 1.dp,
            if (isFocused) palette.focusBorder else palette.outlineSubtle
        ),
        modifier = modifier
            .heightIn(min = 48.dp)
            .onFocusChanged { isFocused = it.isFocused }
            .testTag(testTag)
    ) {
        Text(
            text = label,
            color = if (isFocused) palette.textPrimary else palette.textSecondary,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}
