package com.davidkirsch.snapreturn.presentation.auth

import android.content.Context
import android.util.Log
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetCredentialResponse
import androidx.credentials.exceptions.GetCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class GoogleAuthManager @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val auth: FirebaseAuth
) {
    private val TAG = "GoogleAuthManager"
    private val credentialManager = CredentialManager.create(appContext)

    suspend fun signInWithGoogle(webClientId: String): Boolean {
        // Swap GetGoogleIdOption for GetSignInWithGoogleOption to prevent physical device freezes
        val googleIdOption = GetSignInWithGoogleOption.Builder(webClientId)
            .build()

        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()

        return try {
            val result = credentialManager.getCredential(appContext, request)
            handleSignIn(result)
        } catch (e: GetCredentialException) {
            android.util.Log.e("AuthError", "Sign-in failed: ${e.type} - ${e.message}")
            false
        }
    }

    private suspend fun handleSignIn(result: GetCredentialResponse): Boolean {
        val credential = result.credential
        if (credential is androidx.credentials.CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
            val googleToken = googleIdTokenCredential.idToken

            val firebaseCredential = GoogleAuthProvider.getCredential(googleToken, null)
            val authResult = auth.signInWithCredential(firebaseCredential).await()
            return authResult.user != null
        }
        return false
    }

    fun signOut() {
        auth.signOut()
    }
}
