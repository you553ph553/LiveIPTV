package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.example.R
import com.example.ui.theme.LocalAppColors

/**
 * Clean Google TV dialog displaying the mirrored Play Store account and allowing
 * one-tap selection via Android's zero-permission system account chooser.
 */
@Composable
fun UserProfileDialog(
    initialFirstName: String,
    initialPhotoUri: String?,
    isGoogleLinked: Boolean,
    isGoogleConnecting: Boolean,
    statusMessage: String?,
    onConnectGoogle: () -> Unit,
    onSaveProfile: (firstName: String, photoUri: String?, isGoogleLinked: Boolean) -> Unit,
    onDisconnect: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val palette = LocalAppColors.current
    val displayName = initialFirstName.trim()
    val hasAccount = displayName.isNotBlank()

    val avatarRequest = remember(initialPhotoUri) {
        if (initialPhotoUri.isNullOrBlank()) null
        else ImageRequest.Builder(context)
            .data(initialPhotoUri)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .build()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = if (palette.isDark) Color(0xFF1E1F22) else palette.surface,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = "Compte Play Store",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = if (palette.isDark) Color(0xFFF1F3F4) else palette.textPrimary
            )
        },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    shape = CircleShape,
                    color = if (palette.isDark) Color(0xFF243552) else palette.broadcastBlue.copy(alpha = 0.16f),
                    border = BorderStroke(
                        1.5.dp,
                        if (palette.isDark) Color(0xFF8AB4F8).copy(alpha = 0.6f) else palette.broadcastBlue
                    ),
                    modifier = Modifier.size(72.dp)
                ) {
                    if (avatarRequest != null) {
                        AsyncImage(
                            model = avatarRequest,
                            contentDescription = "Photo du compte Play Store",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                        )
                    } else if (hasAccount) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxSize()
                                .background(if (palette.isDark) Color(0xFF243552) else palette.broadcastBlue)
                        ) {
                            Text(
                                text = displayName.take(1).uppercase(),
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (palette.isDark) Color(0xFF8AB4F8) else Color.White
                            )
                        }
                    } else {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            Icon(
                                imageVector = Icons.Rounded.AccountCircle,
                                contentDescription = null,
                                tint = if (palette.isDark) Color(0xFF8AB4F8) else palette.broadcastBlue,
                                modifier = Modifier.size(44.dp)
                            )
                        }
                    }
                }

                Text(
                    text = if (hasAccount) displayName else "Aucun compte sélectionné",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (palette.isDark) Color(0xFFF1F3F4) else palette.textPrimary
                )

                Text(
                    text = if (hasAccount && isGoogleLinked) {
                        "Compte Play Store synchronisé sur cet appareil."
                    } else {
                        "Android exige une confirmation unique dans le sélecteur système pour refléter le compte connecté sur Google Play."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (palette.isDark) Color(0xFF9AA0A6) else palette.textSecondary,
                    textAlign = TextAlign.Center
                )

                if (!statusMessage.isNullOrBlank()) {
                    Text(
                        text = statusMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (palette.isDark) Color(0xFF8AB4F8) else palette.broadcastBlue,
                        textAlign = TextAlign.Center
                    )
                }

                Button(
                    onClick = onConnectGoogle,
                    enabled = !isGoogleConnecting,
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (palette.isDark) Color(0xFF8AB4F8) else Color(0xFF1A73E8),
                        contentColor = if (palette.isDark) Color(0xFF0A192F) else Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("profile_mirror_playstore_button")
                ) {
                    if (isGoogleConnecting) {
                        CircularProgressIndicator(
                            color = if (palette.isDark) Color(0xFF0A192F) else Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                    } else {
                        Text(
                            text = if (hasAccount) "Changer de compte Play Store" else "Afficher mon compte Play Store",
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                if (hasAccount) {
                    TextButton(
                        onClick = {
                            onDisconnect()
                            onDismiss()
                        },
                        modifier = Modifier.testTag("profile_disconnect_button")
                    ) {
                        Text(
                            text = "Retirer le compte affiché",
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.player_quality_close))
            }
        }
    )
}
