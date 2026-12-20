package com.blendra.app.auth

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential

/** Shows Google's own account chooser and returns an ID token. The app never sees a password. */
object GoogleSignIn {
    /** The Web application client ID from Google Cloud Console (public, not a secret). */
    const val WEB_CLIENT_ID = "732332977845-l60e2t91soc9d67dvodsd2rhn7ibvoe8.apps.googleusercontent.com"

    /** [activity] must be an Activity context so the chooser can open. */
    suspend fun idToken(activity: Context): String {
        val request = GetCredentialRequest.Builder().addCredentialOption(GetSignInWithGoogleOption.Builder(WEB_CLIENT_ID).build()).build()
        val credential = try {
            CredentialManager.create(activity).getCredential(activity, request).credential
        } catch (e: GetCredentialCancellationException) {
            throw AuthException("Sign-in was cancelled")
        } catch (e: NoCredentialException) {
            throw AuthException("No Google account found on this phone")
        } catch (e: GetCredentialException) {
            throw AuthException(e.message ?: "Google sign-in failed")
        }
        if (credential is CustomCredential && credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            return GoogleIdTokenCredential.createFrom(credential.data).idToken
        }
        throw AuthException("Google sign-in returned an unexpected result")
    }
}
