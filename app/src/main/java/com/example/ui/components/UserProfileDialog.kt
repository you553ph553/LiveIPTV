package com.example.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.example.R
import com.example.data.GoogleProfileHelper
import com.example.ui.theme.LocalAppColors
import kotlinx.coroutines.launch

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
    val scope = rememberCoroutineScope()

    var nameInput by remember(initialFirstName) { mutableStateOf(initialFirstName) }
    var photoUri by remember(initialPhotoUri) { mutableStateOf(initialPhotoUri) }
    var photoChangedLocally by remember { mutableStateOf(false) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val copied = GoogleProfileHelper.copyAvatarToInternal(context, uri)
                if (copied != null) {
                    photoUri = copied
                    photoChangedLocally = true
                }
            }
        }
    }

    val avatarRequest = remember(photoUri) {
        if (photoUri.isNullOrBlank()) null
        else ImageRequest.Builder(context)
            .data(photoUri)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .build()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Profil Google",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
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
                    color = palette.broadcastBlue.copy(alpha = 0.2f),
                    border = BorderStroke(2.dp, palette.broadcastBlue),
                    modifier = Modifier.size(76.dp)
                ) {
                    if (avatarRequest != null) {
                        AsyncImage(
                            model = avatarRequest,
                            contentDescription = "Photo de profil",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                        )
                    } else {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            Icon(
                                imageVector = Icons.Rounded.AccountCircle,
                                contentDescription = null,
                                tint = palette.broadcastBlue,
                                modifier = Modifier.size(52.dp)
                            )
                        }
                    }
                }

                // Official Google Sign-In via Credential Manager
                Button(
                    onClick = onConnectGoogle,
                    enabled = !isGoogleConnecting,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.broadcastBlue,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("profile_google_signin_button")
                ) {
                    if (isGoogleConnecting) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Connexion…")
                    } else {
                        Text(
                            text = if (isGoogleLinked) "Changer de compte Google" else "Connecter mon compte Google",
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                if (!GoogleProfileHelper.isGoogleSignInConfigured()) {
                    Text(
                        text = "Pour importer automatiquement le prénom et la photo depuis Google Play, ajoutez GOOGLE_WEB_CLIENT_ID dans les Secrets AI Studio. Vous pouvez aussi personnaliser votre profil ci-dessous.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                }

                if (!statusMessage.isNullOrBlank()) {
                    Text(
                        text = statusMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.broadcastBlue
                    )
                }

                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    label = { Text("Prénom") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_first_name_input")
                )

                OutlinedButton(
                    onClick = {
                        photoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("profile_pick_photo_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Choisir une photo")
                }

                if (initialFirstName.isNotBlank() || !initialPhotoUri.isNullOrBlank()) {
                    Row(
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        TextButton(
                            onClick = {
                                onDisconnect()
                                onDismiss()
                            },
                            modifier = Modifier.testTag("profile_disconnect_button")
                        ) {
                            Text(
                                text = "Réinitialiser le profil",
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = nameInput.trim()
                    val stillGoogle = isGoogleLinked && !photoChangedLocally && trimmed == initialFirstName
                    onSaveProfile(trimmed, photoUri, stillGoogle)
                    onDismiss()
                },
                modifier = Modifier.testTag("profile_save_button")
            ) {
                Text(stringResource(R.string.action_save))
            }
        }
    )
}
