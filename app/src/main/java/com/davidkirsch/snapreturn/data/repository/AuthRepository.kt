package com.davidkirsch.snapreturn.data.repository

import com.google.firebase.auth.FirebaseUser

import kotlinx.coroutines.flow.Flow

/**
 * Repository interface for Authentication operations.
 * Handles anonymous sign-in and account linking with Google.
 */
interface AuthRepository {
    /**
     * The currently authenticated user, or null if no session exists.
     */
    val currentUser: FirebaseUser?

    /**
     * Flow that emits the current FirebaseUser when authentication state changes.
     */
    val authStateFlow: Flow<FirebaseUser?>

    /**
     * Initializes the authentication state.
     * If no user is logged in, performs an anonymous sign-in.
     *
     * @return Result containing the FirebaseUser or an exception.
     */
    suspend fun initializeAuth(): Result<FirebaseUser>

    /**
     * Signs in with a Google ID token.
     * If an anonymous user is current active, links the account to preserve data.
     * Otherwise, performs a standard sign-in.
     *
     * @param googleIdToken The ID token from Credential Manager.
     * @return Result containing the FirebaseUser or an exception.
     */
    suspend fun signInWithGoogle(googleIdToken: String): Result<FirebaseUser>

    /**
     * Checks if the current anonymous user has any data that needs merging.
     */
    suspend fun hasGuestData(): Boolean

    /**
     * Signs in with a Google ID token and merges existing guest data into the account.
     */
    suspend fun signInAndMerge(googleIdToken: String): Result<FirebaseUser>

    /**
     * Signs in with email/password and merges existing guest data into the account.
     */
    suspend fun signInAndMergeWithEmail(email: String, password: String): Result<FirebaseUser>

    /**
     * Signs in with email and password.
     */
    suspend fun signInWithEmail(email: String, password: String): Result<FirebaseUser>

    /**
     * Signs up with email and password. 
     * If an anonymous user is active, links the account.
     */
    suspend fun signUpWithEmail(email: String, password: String): Result<FirebaseUser>

    /**
     * Sends a password reset email to the specified email address.
     */
    suspend fun sendPasswordResetEmail(email: String): Result<Unit>

    /**
     * Signs out the current user, clears local data, and restores a fresh guest session.
     */
    suspend fun signOut()

    /**
     * Permanently deletes the user account and all associated cloud data.
     */
    suspend fun deleteAccount(): Result<Unit>

    /**
     * Checks Firebase Auth photoUrl and Firebase Storage for a profile photo,
     * and updates the user profile if found.
     */
    suspend fun syncProfilePhoto(): String?
}
