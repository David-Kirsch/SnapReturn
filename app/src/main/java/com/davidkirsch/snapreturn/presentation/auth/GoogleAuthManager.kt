package com.davidkirsch.snapreturn.presentation.auth

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class GoogleAuthManager @Inject constructor(
    @ApplicationContext private val appContext: Context
) {
    private val TAG = "GoogleAuthManager"
    private val credentialManager = CredentialManager.create(appContext)

    /**
     * Obtains a Google ID token using Credential Manager.
     * 
     * @param webClientId The server's client ID.
     * @return The ID token string if successful, or null.
     */
    suspend fun getGoogleIdToken(webClientId: String): String? {
        val googleIdOption = GetSignInWithGoogleOption.Builder(webClientId)
            .build()

        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()

        return try {
            val result = credentialManager.getCredential(appContext, request)
            val credential = result.credential
            android.util.Log.d("GoogleAuthManager", "Credential received: ${credential.type}")
            
            if (credential is androidx.credentials.CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
                googleIdTokenCredential.idToken
            } else {
                null
            }
        } catch (e: GetCredentialException) {
            android.util.Log.e("AuthError", "Failed to get Google ID token: ${e.type} - ${e.message}")
            null
        }
    }
}
