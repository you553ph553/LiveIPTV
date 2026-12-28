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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.UpdateUiState
import com.example.ui.theme.LocalAppColors
import kotlinx.coroutines.delay
import java.util.Locale

/**
 * Authentic Google TV / Android TV System Update dialog.
 * Mirrors the calm matte charcoal surface, circular system icon, uppercase eyebrow label,
 * clean linear progress bar, and pill-shaped D-pad buttons (#F1F3F4 / #1F1F1F focus inversion).
 */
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

    val dialogSurface = if (palette.isDark) Color(0xFF1E1F22) else Color.White
    val dialogBorder = if (palette.isDark) Color(0xFF2F3136) else palette.outlineSubtle
    val insetSurface = if (palette.isDark) Color(0xFF141518) else palette.surfaceVariant
    val primaryText = if (palette.isDark) Color(0xFFF1F3F4) else palette.textPrimary
    val secondaryText = if (palette.isDark) Color(0xFF9AA0A6) else palette.textSecondary
    val systemBlue = if (palette.isDark) Color(0xFF8AB4F8) else Color(0xFF1A73E8)

    LaunchedEffect(updateState::class) {
        delay(80L)
        runCatching { primaryActionFocus.requestFocus() }
    }

    Dialog(
        onDismissRequest = { if (!isDownloading) onDismiss() },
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
                .background(if (palette.isDark) Color(0xCC000000) else Color(0x700F172A))
                .padding(horizontal = 28.dp, vertical = 20.dp)
                .testTag("ota_update_dialog")
        ) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = dialogSurface,
                border = BorderStroke(1.dp, dialogBorder),
                shadowElevation = if (palette.isDark) 0.dp else 16.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 580.dp)
            ) {
                Column(
                    modifier = Modifier
                        .padding(horizontal = 32.dp, vertical = 28.dp)
                        .focusGroup(),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    // Authentic Google TV System Update Header
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val iconBg = when (updateState) {
                            is UpdateUiState.Error -> Color(0xFF422226)
                            is UpdateUiState.UpToDate,
                            is UpdateUiState.ReadyToInstall -> Color(0xFF18382B)
                            is UpdateUiState.NeedsInstallPermission -> Color(0xFF3E3019)
                            else -> if (palette.isDark) Color(0xFF243552) else Color(0xFFE8F0FE)
                        }
                        val iconTint = when (updateState) {
                            is UpdateUiState.Error -> palette.recordingRed
                            is UpdateUiState.UpToDate,
                            is UpdateUiState.ReadyToInstall -> palette.liveEmerald
                            is UpdateUiState.NeedsInstallPermission -> palette.warningText
                            else -> systemBlue
                        }

                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(iconBg)
                        ) {
                            Icon(
                                imageVector = when (updateState) {
                                    is UpdateUiState.UpToDate -> Icons.Rounded.Check
                                    is UpdateUiState.Error -> AppIcons.WarningAmber
                                    else -> AppIcons.SystemUpdate
                                },
                                contentDescription = null,
                                tint = iconTint,
                                modifier = Modifier.size(28.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(18.dp))

                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = "MISE À JOUR DU SYSTÈME",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                letterSpacing = 1.1.sp,
                                color = secondaryText
                            )
                            Text(
                                text = when (updateState) {
                                    is UpdateUiState.Available -> stringResource(R.string.update_dialog_title)
                                    is UpdateUiState.Downloading -> "Téléchargement de la mise à jour…"
                                    is UpdateUiState.ReadyToInstall -> "Prête à être installée"
                                    is UpdateUiState.NeedsInstallPermission -> "Autorisation d'installation requise"
                                    is UpdateUiState.UpToDate -> "Votre application est à jour"
                                    is UpdateUiState.Error -> updateState.title
                                    else -> "Recherche de mises à jour…"
                                },
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Medium,
                                color = primaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Body content matching Android TV OS layout
                    when (updateState) {
                        UpdateUiState.Idle,
                        UpdateUiState.Checking -> {
                            Text(
                                text = "Vérification auprès du serveur de mises à jour ($githubRepo)…",
                                style = MaterialTheme.typography.bodyLarge,
                                color = secondaryText
                            )
                            LinearProgressIndicator(
                                color = systemBlue,
                                trackColor = if (palette.isDark) Color(0xFF303238) else palette.surfaceVariant,
                                strokeCap = StrokeCap.Round,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                            )
                        }

                        is UpdateUiState.UpToDate -> {
                            Text(
                                text = "Vous disposez déjà de la version la plus récente de Live IPTV (v${updateState.currentVersion}).",
                                style = MaterialTheme.typography.bodyLarge,
                                color = primaryText
                            )
                            Text(
                                text = "Dernière vérification : ${updateState.latestVersion}  •  $githubRepo",
                                style = MaterialTheme.typography.bodySmall,
                                color = secondaryText
                            )
                        }

                        is UpdateUiState.Available -> {
                            val rel = updateState.release
                            val sizeLabel = if (rel.apkSizeBytes > 0L) {
                                String.format(Locale.US, "%.1f Mo", rel.apkSizeBytes / (1024f * 1024f))
                            } else {
                                "Taille inconnue"
                            }

                            Text(
                                text = "Une nouvelle version de Live IPTV est prête à être téléchargée et installée. Vos listes, favoris et réglages seront conservés.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = secondaryText
                            )

                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = insetSurface,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = "Live IPTV  •  v${updateState.currentVersion} → ${rel.tagName}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = primaryText
                                    )
                                    Text(
                                        text = buildString {
                                            append("${rel.apkName}  •  $sizeLabel")
                                            if (!rel.sha256.isNullOrBlank()) append("  •  SHA-256 vérifié")
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = secondaryText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            if (rel.notes.isNotBlank()) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = "Contenu de la mise à jour",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Medium,
                                        color = primaryText
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = insetSurface,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = rel.notes.take(1500),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = secondaryText,
                                            modifier = Modifier
                                                .heightIn(max = 150.dp)
                                                .verticalScroll(rememberScrollState())
                                                .padding(14.dp)
                                        )
                                    }
                                }
                            }
                        }

                        is UpdateUiState.Downloading -> {
                            Text(
                                text = "Téléchargement de ${updateState.release.tagName}. Ne quittez pas cette fenêtre avant la fin de la récupération.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = secondaryText
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            if (updateState.totalMb > 0f) {
                                val pct = (updateState.progress * 100).toInt().coerceIn(0, 100)
                                LinearProgressIndicator(
                                    progress = { updateState.progress.coerceIn(0f, 1f) },
                                    color = systemBlue,
                                    trackColor = if (palette.isDark) Color(0xFF303238) else palette.surfaceVariant,
                                    strokeCap = StrokeCap.Round,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .testTag("ota_download_progress")
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = String.format(
                                            Locale.US,
                                            "%.1f Mo sur %.1f Mo",
                                            updateState.downloadedMb,
                                            updateState.totalMb
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = secondaryText
                                    )
                                    Text(
                                        text = "$pct%",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Medium,
                                        color = systemBlue
                                    )
                                }
                            } else {
                                LinearProgressIndicator(
                                    color = systemBlue,
                                    trackColor = if (palette.isDark) Color(0xFF303238) else palette.surfaceVariant,
                                    strokeCap = StrokeCap.Round,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .testTag("ota_download_progress")
                                )
                                if (updateState.downloadedMb > 0f) {
                                    Text(
                                        text = String.format(Locale.US, "%.1f Mo téléchargés…", updateState.downloadedMb),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = secondaryText
                                    )
                                }
                            }
                        }

                        is UpdateUiState.ReadyToInstall -> {
                            Text(
                                text = "Le paquet ${updateState.release.tagName} est prêt. Sélectionnez « Installer » pour terminer la mise à jour sans perdre vos listes ni vos favoris.",
                                style = MaterialTheme.typography.bodyLarge,
                                color = primaryText
                            )
                        }

                        is UpdateUiState.NeedsInstallPermission -> {
                            Text(
                                text = "Pour installer la mise à jour sur Android TV, autorisez « Installer des applications inconnues » pour Live IPTV dans les paramètres système. L'installation reprendra automatiquement à votre retour.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = primaryText
                            )
                        }

                        is UpdateUiState.Error -> {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = insetSurface,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("ota_error_card")
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = updateState.message,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = primaryText
                                    )
                                    if (updateState.hint.isNotBlank()) {
                                        Text(
                                            text = updateState.hint,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = secondaryText
                                        )
                                    }
                                    if (!updateState.technicalDetail.isNullOrBlank()) {
                                        Surface(
                                            onClick = { showTechDetails = !showTechDetails },
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (palette.isDark) Color(0xFF23252B) else palette.surface,
                                            modifier = Modifier.testTag("ota_error_details_toggle")
                                        ) {
                                            Text(
                                                text = if (showTechDetails) {
                                                    updateState.technicalDetail
                                                } else {
                                                    "Afficher les détails techniques"
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = secondaryText,
                                                maxLines = if (showTechDetails) 3 else 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Authentic Google TV bottom action bar (pill buttons)
                    if (!isDownloading) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            when (updateState) {
                                is UpdateUiState.Available -> {
                                    OtaSystemSecondaryButton(
                                        label = stringResource(R.string.update_action_later),
                                        testTag = "ota_later_button",
                                        onClick = onDismiss
                                    )
                                    OtaSystemPrimaryButton(
                                        label = stringResource(R.string.update_action_now),
                                        testTag = "install_update_button",
                                        modifier = Modifier.focusRequester(primaryActionFocus),
                                        onClick = onUpdateNow
                                    )
                                }

                                is UpdateUiState.ReadyToInstall -> {
                                    OtaSystemSecondaryButton(
                                        label = stringResource(R.string.update_action_later),
                                        testTag = "ota_later_button",
                                        onClick = onDismiss
                                    )
                                    OtaSystemPrimaryButton(
                                        label = stringResource(R.string.update_action_install),
                                        testTag = "launch_apk_install_button",
                                        modifier = Modifier.focusRequester(primaryActionFocus),
                                        onClick = onRetryInstall
                                    )
                                }

                                is UpdateUiState.NeedsInstallPermission -> {
                                    OtaSystemSecondaryButton(
                                        label = stringResource(R.string.update_action_later),
                                        testTag = "ota_later_button",
                                        onClick = onDismiss
                                    )
                                    OtaSystemSecondaryButton(
                                        label = stringResource(R.string.update_action_install),
                                        testTag = "ota_retry_install_button",
                                        onClick = onRetryInstall
                                    )
                                    OtaSystemPrimaryButton(
                                        label = stringResource(R.string.update_action_authorize),
                                        testTag = "ota_authorize_button",
                                        modifier = Modifier.focusRequester(primaryActionFocus),
                                        onClick = onOpenInstallPermission
                                    )
                                }

                                is UpdateUiState.Error -> {
                                    OtaSystemSecondaryButton(
                                        label = stringResource(R.string.update_action_close),
                                        testTag = "ota_close_button",
                                        onClick = onDismiss
                                    )
                                    OtaSystemSecondaryButton(
                                        label = "GitHub",
                                        testTag = "ota_github_button",
                                        onClick = onOpenGithub
                                    )
                                    OtaSystemPrimaryButton(
                                        label = stringResource(R.string.action_retry),
                                        testTag = "ota_retry_button",
                                        modifier = Modifier.focusRequester(primaryActionFocus),
                                        onClick = onCheckAgain
                                    )
                                }

                                is UpdateUiState.UpToDate -> {
                                    OtaSystemSecondaryButton(
                                        label = stringResource(R.string.update_action_recheck),
                                        testTag = "ota_recheck_button",
                                        onClick = onCheckAgain
                                    )
                                    OtaSystemPrimaryButton(
                                        label = stringResource(R.string.update_action_close),
                                        testTag = "ota_close_button",
                                        modifier = Modifier.focusRequester(primaryActionFocus),
                                        onClick = onDismiss
                                    )
                                }

                                else -> {
                                    OtaSystemSecondaryButton(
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
private fun OtaSystemPrimaryButton(
    label: String,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val palette = LocalAppColors.current
    var isFocused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.04f else 1f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium),
        label = "ota_primary_scale"
    )
    val bg = when {
        isFocused -> Color(0xFFF1F3F4)
        palette.isDark -> Color(0xFF8AB4F8)
        else -> Color(0xFF1A73E8)
    }
    val fg = when {
        isFocused -> Color(0xFF1F1F1F)
        palette.isDark -> Color(0xFF0A192F)
        else -> Color.White
    }

    Button(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        colors = ButtonDefaults.buttonColors(containerColor = bg, contentColor = fg),
        modifier = modifier
            .heightIn(min = 48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .onFocusChanged { isFocused = it.isFocused }
            .testTag(testTag)
    ) {
        Text(
            text = label,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 8.dp)
        )
    }
}

@Composable
private fun OtaSystemSecondaryButton(
    label: String,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val palette = LocalAppColors.current
    var isFocused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.04f else 1f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium),
        label = "ota_secondary_scale"
    )
    val bg = when {
        isFocused -> Color(0xFFF1F3F4)
        palette.isDark -> Color(0xFF2B2D33)
        else -> palette.surfaceVariant
    }
    val fg = when {
        isFocused -> Color(0xFF1F1F1F)
        palette.isDark -> Color(0xFFE8EAED)
        else -> palette.textPrimary
    }

    Button(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        colors = ButtonDefaults.buttonColors(containerColor = bg, contentColor = fg),
        modifier = modifier
            .heightIn(min = 48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .onFocusChanged { isFocused = it.isFocused }
            .testTag(testTag)
    ) {
        Text(
            text = label,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 6.dp)
        )
    }
}
