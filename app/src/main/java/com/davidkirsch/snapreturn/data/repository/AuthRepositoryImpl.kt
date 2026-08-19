package com.davidkirsch.snapreturn.data.repository

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Implementation of [AuthRepository] using Firebase Authentication.
 */
@Singleton
class AuthRepositoryImpl @Inject constructor(
    private val auth: FirebaseAuth,
    private val firestore: FirebaseFirestore,
    private val receiptRepository: ReceiptRepository
) : AuthRepository {

    override val currentUser: FirebaseUser?
        get() = auth.currentUser

    override val authStateFlow: Flow<FirebaseUser?> = callbackFlow {
        val authListener = FirebaseAuth.AuthStateListener {
            trySend(it.currentUser)
        }
        val tokenListener = FirebaseAuth.IdTokenListener {
            trySend(it.currentUser)
        }
        auth.addAuthStateListener(authListener)
        auth.addIdTokenListener(tokenListener)
        awaitClose {
            auth.removeAuthStateListener(authListener)
            auth.removeIdTokenListener(tokenListener)
        }
    }

    override suspend fun initializeAuth(): Result<FirebaseUser> {
        return try {
            val user = auth.currentUser
            if (user != null) {
                Result.success(user)
            } else {
                val authResult = auth.signInAnonymously().await()
                authResult.user?.let {
                    Result.success(it)
                } ?: Result.failure(Exception("Failed to sign in anonymously: User is null"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun signInWithGoogle(googleIdToken: String): Result<FirebaseUser> {
        return try {
            val credential = GoogleAuthProvider.getCredential(googleIdToken, null)
            val user = auth.currentUser
            
            if (user != null && user.isAnonymous) {
                // Check if this anonymous session actually has data
                val localCount = try { receiptRepository.getReceiptCount().first() } catch (e: Exception) { 0 }
                val hasRemoteData = try {
                    !firestore.collection("users").document(user.uid)
                        .collection("receipts").limit(1).get().await().isEmpty
                } catch (e: Exception) { false }

                if (localCount == 0 && !hasRemoteData) {
                    android.util.Log.d("AuthRepository", "Empty guest shell detected. Switching to Google account.")
                    // Fresh empty guest shell: Sign out and do a standard sign-in to avoid collision
                    auth.signOut()
                    val authResult = auth.signInWithCredential(credential).await()
                    val newUser = authResult.user
                    if (newUser != null) {
                        android.util.Log.i("AuthRepository", "Standard Sign-In successful for UID: ${newUser.uid}")
                        Result.success(newUser)
                    } else {
                        Result.failure(Exception("Standard Google Sign-In failed: User is null"))
                    }
                } else {
                    android.util.Log.d("AuthRepository", "Guest has data. Attempting to link accounts.")
                    // User has data: Attempt to link
                    try {
                        val authResult = user.linkWithCredential(credential).await()
                        authResult.user?.let {
                            Result.success(it)
                        } ?: Result.failure(Exception("Linking failed: User is null"))
                    } catch (e: FirebaseAuthUserCollisionException) {
                        android.util.Log.w("AuthRepository", "Collision detected. Google account already in use.")
                        // Collision: Google account is already used.
                        // In this case, we might want to sign out guest and sign in with Google,
                        // but that loses guest data. For now, return failure so UI can inform user.
                        Result.failure(Exception("This Google account is already linked to another profile."))
                    }
                }
            } else {
                // No user or already permanent: Standard sign-in
                val authResult = auth.signInWithCredential(credential).await()
                authResult.user?.let {
                    Result.success(it)
                } ?: Result.failure(Exception("Google Sign-In failed: User is null"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override fun signOut() {
        auth.signOut()
    }
}
