package com.example.dermax.auth

import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.example.dermax.BuildConfig
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException

/**
 * Real "Sign in with Google" using Android's Credential Manager.
 * It needs GOOGLE_WEB_CLIENT_ID in local.properties (see the setup steps).
 */
class GoogleSignInHelper {

    data class GoogleAccount(val name: String, val email: String)

    sealed class SignInResult {
        data class Success(val account: GoogleAccount) : SignInResult()
        object Cancelled : SignInResult()
        data class Failure(val message: String) : SignInResult()
    }

    /** [activityContext] must be an Activity (the Google sheet is shown on top of it). */
    suspend fun signIn(activityContext: Context): SignInResult {
        if (BuildConfig.GOOGLE_WEB_CLIENT_ID.isBlank()) {
            return SignInResult.Failure(
                "Google sign-in is not set up yet. Add GOOGLE_WEB_CLIENT_ID to local.properties and rebuild."
            )
        }

        val option = GetSignInWithGoogleOption.Builder(BuildConfig.GOOGLE_WEB_CLIENT_ID).build()
        val request = GetCredentialRequest.Builder().addCredentialOption(option).build()

        return try {
            val response = CredentialManager.create(activityContext)
                .getCredential(activityContext, request)
            val credential = response.credential

            if (credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val google = GoogleIdTokenCredential.createFrom(credential.data)
                val email = google.id // for Google accounts the id is the email address
                val name = google.displayName?.takeIf { it.isNotBlank() } ?: email.substringBefore("@")
                SignInResult.Success(GoogleAccount(name = name, email = email))
            } else {
                SignInResult.Failure("Google sign-in returned something unexpected. Please try again.")
            }
        } catch (e: GetCredentialCancellationException) {
            SignInResult.Cancelled
        } catch (e: NoCredentialException) {
            SignInResult.Failure("No Google account found on this phone. Add one in Settings > Accounts and try again.")
        } catch (e: GoogleIdTokenParsingException) {
            SignInResult.Failure("Could not read the Google account. Please try again.")
        } catch (e: GetCredentialException) {
            SignInResult.Failure("Google sign-in failed. Check your internet connection and the Google setup, then try again.")
        }
    }

    /** Makes Google forget the chosen account, so the next sign-in shows the account list again. */
    suspend fun signOut(context: Context) {
        runCatching {
            CredentialManager.create(context.applicationContext)
                .clearCredentialState(ClearCredentialStateRequest())
        }
    }
}