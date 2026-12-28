package com.example.data

import android.accounts.AccountManager
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.example.BuildConfig
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

sealed interface GoogleProfileResult {
    data class Success(
        val firstName: String,
        val photoUri: String?
    ) : GoogleProfileResult

    data object MissingClientId : GoogleProfileResult
    data object NoCredential : GoogleProfileResult
    data object Cancelled : GoogleProfileResult
    data class Error(val message: String) : GoogleProfileResult
}

/**
 * Mirrors the device's Play Store Google account using either:
 * 1. Android's zero-permission system account picker (AccountManager.newChooseAccountIntent),
 *    which works on any Android / Android TV device without a Web Client ID or GET_ACCOUNTS.
 * 2. Jetpack Credential Manager when GOOGLE_WEB_CLIENT_ID is configured (to also fetch photo).
 */
object GoogleProfileHelper {

    fun isGoogleSignInConfigured(): Boolean = BuildConfig.GOOGLE_WEB_CLIENT_ID.isNotBlank()

    /**
     * Zero-permission system chooser displaying the Google account(s) signed into Play Store.
     */
    fun createSystemGoogleAccountPickerIntent(): Intent =
        AccountManager.newChooseAccountIntent(
            /* selectedAccount = */ null,
            /* allowableAccounts = */ null,
            /* allowableAccountTypes = */ arrayOf("com.google"),
            /* descriptionOverrideText = */ "Sélectionnez votre compte Play Store",
            /* addAccountAuthTokenType = */ null,
            /* addAccountRequiredFeatures = */ null,
            /* addAccountOptions = */ null
        )

    fun extractFirstNameFromAccountResult(data: Intent?): String? {
        val accountName = data?.getStringExtra(AccountManager.KEY_ACCOUNT_NAME)?.trim()
        if (accountName.isNullOrEmpty()) return null
        return extractFirstName(givenName = null, displayName = null, email = accountName)
    }

    fun findActivity(context: Context): Activity? {
        var ctx: Context? = context
        while (ctx is ContextWrapper) {
            if (ctx is Activity) return ctx
            ctx = ctx.baseContext
        }
        return null
    }

    suspend fun fetchGoogleProfile(
        activity: Activity,
        filterByAuthorizedAccounts: Boolean
    ): GoogleProfileResult {
        val clientId = BuildConfig.GOOGLE_WEB_CLIENT_ID.trim()
        if (clientId.isEmpty()) return GoogleProfileResult.MissingClientId

        val credentialManager = CredentialManager.create(activity)
        val request = if (filterByAuthorizedAccounts) {
            val googleIdOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(true)
                .setServerClientId(clientId)
                .setAutoSelectEnabled(true)
                .build()
            GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
                .build()
        } else {
            val signInOption = GetSignInWithGoogleOption.Builder(clientId).build()
            GetCredentialRequest.Builder()
                .addCredentialOption(signInOption)
                .build()
        }

        return try {
            val result = credentialManager.getCredential(
                request = request,
                context = activity
            )
            val credential = result.credential
            if (credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleCred = GoogleIdTokenCredential.createFrom(credential.data)
                val firstName = extractFirstName(
                    givenName = googleCred.givenName,
                    displayName = googleCred.displayName,
                    email = googleCred.id
                )
                GoogleProfileResult.Success(
                    firstName = firstName,
                    photoUri = googleCred.profilePictureUri?.toString()
                )
            } else {
                GoogleProfileResult.Error("Type d'identifiant Google non pris en charge.")
            }
        } catch (_: GetCredentialCancellationException) {
            GoogleProfileResult.Cancelled
        } catch (_: NoCredentialException) {
            GoogleProfileResult.NoCredential
        } catch (e: GetCredentialException) {
            GoogleProfileResult.Error(e.message ?: "Impossible de récupérer le compte Google.")
        } catch (e: Exception) {
            GoogleProfileResult.Error(e.message ?: "Erreur lors de la connexion Google.")
        }
    }

    suspend fun clearGoogleCredentialState(context: Context) {
        runCatching {
            val manager = CredentialManager.create(context.applicationContext)
            manager.clearCredentialState(ClearCredentialStateRequest())
        }
    }

    suspend fun copyAvatarToInternal(context: Context, sourceUri: Uri): String? =
        withContext(Dispatchers.IO) {
            runCatching {
                val target = File(context.applicationContext.filesDir, "profile_avatar.jpg")
                context.contentResolver.openInputStream(sourceUri)?.use { input ->
                    target.outputStream().use { output ->
                        input.copyTo(output)
                    }
                } ?: return@runCatching null
                Uri.fromFile(target).toString()
            }.getOrNull()
        }

    fun deleteLocalAvatar(context: Context) {
        runCatching {
            File(context.applicationContext.filesDir, "profile_avatar.jpg").delete()
        }
    }

    internal fun extractFirstName(
        givenName: String?,
        displayName: String?,
        email: String?
    ): String {
        val direct = givenName?.trim()?.takeIf { it.isNotEmpty() }
        if (direct != null) return direct.replaceFirstChar { it.titlecase() }

        val fromDisplay = displayName
            ?.trim()
            ?.substringBefore(' ')
            ?.takeIf { it.isNotEmpty() }
        if (fromDisplay != null) return fromDisplay.replaceFirstChar { it.titlecase() }

        val fromEmail = email
            ?.substringBefore('@')
            ?.substringBefore('.')
            ?.substringBefore('_')
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
        return fromEmail?.replaceFirstChar { it.titlecase() } ?: "Profil"
    }
}
