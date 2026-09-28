package com.davidkirsch.snapreturn.data.repository

import android.content.Context
import android.net.Uri
import com.davidkirsch.snapreturn.data.local.PreferenceManager
import dagger.hilt.android.qualifiers.ApplicationContext
import com.davidkirsch.snapreturn.data.local.dao.ReceiptDao
import com.davidkirsch.snapreturn.domain.model.Receipt
import com.davidkirsch.snapreturn.domain.model.WishlistItem
import com.google.firebase.auth.*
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
    private val firestoreRepository: FirestoreRepository,
    private val receiptDao: ReceiptDao,
    private val receiptRepository: ReceiptRepository,
    private val storageRepository: StorageRepository,
    private val preferenceManager: PreferenceManager,
    private val billingRepository: BillingRepository,
    @ApplicationContext private val context: Context
) : AuthRepository {

    /**
     * Clears the CURRENTLY signed-in account's Firestore subscription fields, but only if
     * that account is anonymous. MUST be called before whatever auth call is about to switch
     * to a different account, while the anon user is still auth.currentUser.
     *
     * This used to live in an AuthStateListener that reacted to the account switch AFTER it
     * already happened -- which looked right, but Firestore's security rules only allow a
     * client to write to its OWN signed-in uid's document. By the time that listener fired,
     * auth.currentUser was already the NEW account, so the write to the OLD anon uid's doc was
     * silently rejected as a permission error every time (caught, logged, and never surfaced).
     * Calling this beforehand, while still authenticated as the anon account being abandoned,
     * is the only way the client is actually allowed to perform this clear.
     */
    private suspend fun clearOutgoingAnonSubscription() {
        val user = auth.currentUser
        if (user != null && user.isAnonymous) {
            try {
                firestoreRepository.clearSubscription()
            } catch (e: Exception) {
                android.util.Log.e("AuthRepository", "Failed to clear anon subscription before account switch", e)
            }
        }
    }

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
                // SAFETY DOUBLE-CHECK: Ensure we really are empty before wiping
                val localItemCount = try { receiptDao.getItemCount().first() } catch (e: Exception) { 0 }
                val localReceiptCount = try { receiptDao.getReceiptCount().first() } catch (e: Exception) { 0 }
                
                val hasRemoteData = try {
                    !firestore.collection("users").document(user.uid)
                        .collection("receipts").limit(1).get().await().isEmpty
                } catch (e: Exception) { false }

                android.util.Log.d("AuthRepository", "Guest check - Local Items: $localItemCount, Local Receipts: $localReceiptCount, Remote: $hasRemoteData")

                // Only perform the "Safe Switch" if we are absolutely certain there is no data
                if (localItemCount == 0 && localReceiptCount == 0 && !hasRemoteData) {
                    android.util.Log.d("AuthRepository", "Verified empty guest shell. Switching to Google account.")
                    clearOutgoingAnonSubscription()
                    auth.signOut()
                    val authResult = auth.signInWithCredential(credential).await()
                    val newUser = authResult.user
                    if (newUser != null) {
                        preferenceManager.resetSubscriptionSyncStatus()
                        Result.success(newUser)
                    } else {
                        Result.failure(Exception("Standard Google Sign-In failed"))
                    }
                } else {
                    // If there is ANY data (even just 1 receipt or 1 remote record), 
                    // we MUST NOT wipe. We attempt to link.
                    android.util.Log.d("AuthRepository", "Guest has data or verification failed. Attempting to link.")
                    try {
                        val authResult = user.linkWithCredential(credential).await()
                        authResult.user?.let {
                            Result.success(it)
                        } ?: Result.failure(Exception("Linking failed"))
                    } catch (e: FirebaseAuthUserCollisionException) {
                        // ... existing collision logic
                        android.util.Log.w("AuthRepository", "Collision detected. Google account already in use.")
                        
                        // RESILIENCE FIX: If local data is empty, we don't care about the collision.
                        // We sign out of the guest and sign into the existing account.
                        if (localItemCount == 0) {
                            android.util.Log.i("AuthRepository", "Local data is empty despite remote collision. Forcing account switch.")
                            clearOutgoingAnonSubscription()
                            auth.signOut()
                            if (localReceiptCount > 0) receiptDao.clearAllLocalData()
                            
                            val authResult = auth.signInWithCredential(credential).await()
                            authResult.user?.let {
                                preferenceManager.resetSubscriptionSyncStatus()
                                Result.success(it)
                            } ?: Result.failure(Exception("Forced sign-in failed: User is null"))
                        } else {
                            // Collision: Google account is already used and guest HAS data.
                            // Return failure so UI can inform user (manual merge or data loss required).
                            Result.failure(Exception("This Google account is already linked to another profile."))
                        }
                    }
                }
            } else {
                // No user or already permanent: Standard sign-in
                val authResult = auth.signInWithCredential(credential).await()
                authResult.user?.let {
                    preferenceManager.resetSubscriptionSyncStatus()
                    Result.success(it)
                } ?: Result.failure(Exception("Google Sign-In failed: User is null"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun hasGuestData(): Boolean {
        val user = auth.currentUser ?: return false
        if (!user.isAnonymous) return false

        val localItemCount = try { receiptDao.getItemCount().first() } catch (e: Exception) { 0 }
        if (localItemCount > 0) return true

        val hasRemoteData = try {
            !firestore.collection("users").document(user.uid)
                .collection("receipts").limit(1).get().await().isEmpty
        } catch (e: Exception) { false }

        if (hasRemoteData) return true

        val hasWishlistData = try {
            !firestore.collection("users").document(user.uid)
                .collection("wishlist").limit(1).get().await().isEmpty
        } catch (e: Exception) { false }

        return hasWishlistData
    }

    private suspend fun getGuestReceipts(guestUid: String): List<Receipt> {
        val localReceipts = try {
            receiptRepository.getAllReceiptsWithItems().first()
        } catch (e: Exception) {
            android.util.Log.e("AuthRepository", "Failed to fetch local receipts for guest merge", e)
            emptyList()
        }

        val remoteReceipts = try {
            val snapshot = firestore.collection("users").document(guestUid)
                .collection("receipts").get().await()
            snapshot.documents.mapNotNull { doc ->
                doc.toObject(Receipt::class.java)?.copy(id = doc.id)
            }
        } catch (e: Exception) {
            android.util.Log.e("AuthRepository", "Failed to fetch remote receipts for guest merge", e)
            emptyList()
        }

        val combined = mutableListOf<Receipt>()
        combined.addAll(localReceipts)
        val localIds = localReceipts.map { it.id }.toSet()
        remoteReceipts.forEach { remote ->
            if (remote.id.isNotEmpty() && remote.id !in localIds) {
                combined.add(remote)
            }
        }
        return combined
    }

    private suspend fun getGuestWishlistItems(guestUid: String): List<WishlistItem> {
        return try {
            val snapshot = firestore.collection("users").document(guestUid)
                .collection("wishlist").get().await()
            snapshot.documents.mapNotNull { doc ->
                doc.toObject(WishlistItem::class.java)?.copy(id = doc.id)
            }
        } catch (e: Exception) {
            android.util.Log.e("AuthRepository", "Failed to fetch guest wishlist items for merge", e)
            emptyList()
        }
    }

    override suspend fun signInAndMerge(googleIdToken: String): Result<FirebaseUser> {
        return try {
            val credential = GoogleAuthProvider.getCredential(googleIdToken, null)
            val guestUser = auth.currentUser ?: return Result.failure(IllegalStateException("No guest user to merge"))
            val guestUid = guestUser.uid

            // 1. Fetch Guest Data (receipts + wishlist) before switching accounts
            val allGuestReceipts = getGuestReceipts(guestUid)
            val allGuestWishlist = getGuestWishlistItems(guestUid)

            // 1b. Clear the guest's own Firestore subscription fields while it's still the
            // signed-in account -- security rules won't allow this write once we've switched.
            clearOutgoingAnonSubscription()

            // 2. Sign in to Google account
            val authResult = auth.signInWithCredential(credential).await()
            val permanentUser = authResult.user ?: return Result.failure(Exception("Google Sign-In failed"))
            
            preferenceManager.resetSubscriptionSyncStatus()

            // 3. Migrate data to permanent account in Firestore
            migrateData(guestUid, permanentUser.uid, allGuestReceipts, allGuestWishlist)

            Result.success(permanentUser)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun signInAndMergeWithEmail(email: String, password: String): Result<FirebaseUser> {
        return try {
            val guestUser = auth.currentUser ?: return Result.failure(IllegalStateException("No guest user to merge"))
            val guestUid = guestUser.uid

            // 1. Fetch Guest Data (receipts + wishlist) before switching accounts
            val allGuestReceipts = getGuestReceipts(guestUid)
            val allGuestWishlist = getGuestWishlistItems(guestUid)

            // 1b. Clear the guest's own Firestore subscription fields while it's still the
            // signed-in account -- security rules won't allow this write once we've switched.
            clearOutgoingAnonSubscription()

            // 2. Sign in to Email account
            val authResult = auth.signInWithEmailAndPassword(email, password).await()
            val permanentUser = authResult.user ?: return Result.failure(Exception("Email Sign-In failed"))
            
            preferenceManager.resetSubscriptionSyncStatus()

            // 3. Migrate data to permanent account in Firestore
            migrateData(guestUid, permanentUser.uid, allGuestReceipts, allGuestWishlist)

            Result.success(permanentUser)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun migrateData(
        guestUid: String,
        permanentUid: String,
        guestReceipts: List<Receipt>,
        guestWishlistItems: List<WishlistItem>
    ) {
        if (guestUid == permanentUid) return

        if (guestReceipts.isNotEmpty()) {
            try {
                val userReceiptsRef = firestore.collection("users").document(permanentUid).collection("receipts")
                val batch = firestore.batch()
                guestReceipts.forEach { receipt ->
                    val docId = receipt.id.ifEmpty { userReceiptsRef.document().id }
                    val receiptToSave = receipt.copy(id = docId)
                    val newDocRef = userReceiptsRef.document(docId)
                    batch.set(newDocRef, receiptToSave)
                }
                batch.commit().await()
                android.util.Log.i("AuthRepository", "Successfully migrated ${guestReceipts.size} receipts to permanent account ($permanentUid).")
            } catch (e: Exception) {
                android.util.Log.e("AuthRepository", "Error migrating receipts to permanent account", e)
                throw e
            }
        }

        if (guestWishlistItems.isNotEmpty()) {
            try {
                val userWishlistRef = firestore.collection("users").document(permanentUid).collection("wishlist")
                val batch = firestore.batch()
                guestWishlistItems.forEach { item ->
                    val docId = item.id.ifEmpty { userWishlistRef.document().id }
                    val itemToSave = item.copy(id = docId)
                    val newDocRef = userWishlistRef.document(docId)
                    batch.set(newDocRef, itemToSave)
                }
                batch.commit().await()
                android.util.Log.i("AuthRepository", "Successfully migrated ${guestWishlistItems.size} wishlist items to permanent account ($permanentUid).")
            } catch (e: Exception) {
                android.util.Log.e("AuthRepository", "Error migrating wishlist items to permanent account", e)
                throw e
            }
        }
    }

    override suspend fun signInWithEmail(email: String, password: String): Result<FirebaseUser> {
        return try {
            val user = auth.currentUser
            
            // Similar logic to Google: if current guest is empty, sign out first
            if (user != null && user.isAnonymous) {
                // Unlike signInWithGoogle, this function always calls
                // signInWithEmailAndPassword below regardless of which branch runs here --
                // it never attempts a link -- so the anon account is abandoned either way.
                // Clear its Firestore subscription fields now, while it's still current.
                clearOutgoingAnonSubscription()
                val localItemCount = try { receiptDao.getItemCount().first() } catch (e: Exception) { 0 }
                val hasRemoteData = try {
                    !firestore.collection("users").document(user.uid)
                        .collection("receipts").limit(1).get().await().isEmpty
                } catch (e: Exception) { false }

                if (localItemCount == 0 && !hasRemoteData) {
                    auth.signOut()
                    receiptDao.clearAllLocalData()
                }
            }

            val authResult = auth.signInWithEmailAndPassword(email, password).await()
            authResult.user?.let {
                preferenceManager.resetSubscriptionSyncStatus()
                Result.success(it)
            } ?: Result.failure(Exception("Sign-in failed"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun signUpWithEmail(email: String, password: String): Result<FirebaseUser> {
        return try {
            val user = auth.currentUser
            val credential = EmailAuthProvider.getCredential(email, password)

            if (user != null) {
                // Link existing user (Guest or Google) to new email account
                val authResult = user.linkWithCredential(credential).await()
                authResult.user?.let {
                    preferenceManager.resetSubscriptionSyncStatus()
                    Result.success(it)
                } ?: Result.failure(Exception("Linking failed"))
            } else {
                // Create new account (shouldn't happen if initialized properly)
                val authResult = auth.createUserWithEmailAndPassword(email, password).await()
                authResult.user?.let {
                    preferenceManager.resetSubscriptionSyncStatus()
                    Result.success(it)
                } ?: Result.failure(Exception("Sign-up failed"))
            }
        } catch (e: FirebaseAuthUserCollisionException) {
            Result.failure(e)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun sendPasswordResetEmail(email: String): Result<Unit> {
        return try {
            auth.sendPasswordResetEmail(email).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun signOut() {
        try {
            val isReviewerAccount = ReviewerAccount.isCurrentUser()

            // 1. Clear FCM token and subscription from cloud before signing out
            firestoreRepository.clearFcmToken()
            if (!isReviewerAccount) {
                firestoreRepository.clearSubscription()
            } else {
                android.util.Log.i("AuthRepository", "Skipping subscription clear for reviewer account.")
            }

            // 2. Clear local data
            receiptDao.clearAllLocalData()
            preferenceManager.clearSubscriptionData()
            // Also reset the live in-memory subscription state (isSubscribed/subscriptionTier
            // StateFlows), not just the persisted preferences those flows were originally
            // seeded from. Without this, a screen already observing BillingRepository.isSubscribed
            // (e.g. Settings) kept showing the just-signed-out account's Pro status until
            // whatever next happened to trigger a fresh billing query (previously only
            // backgrounding/resuming the app) -- rather than updating the instant sign-out
            // completes.
            billingRepository.clearLocalSubscriptionState()

            // 3. Sign out of Firebase
            auth.signOut()
            
            // 4. Immediately establish a fresh anonymous guest session
            auth.signInAnonymously().await()

            // 5. Populate the new anon session's own Firestore doc right away, rather than
            // waiting for whatever screen happens to be visible next to incidentally call
            // billingRepository.startConnection() (e.g. leaving and returning to Settings).
            // The device's Play purchase, if any, is still active and belongs to this new
            // session just as much as the last one -- queryPurchases() is what actually syncs
            // subscriptionTier/expiration/orderId/purchaseToken into its doc.
            try {
                billingRepository.refreshSubscription()
            } catch (e: Exception) {
                android.util.Log.e("AuthRepository", "Failed to refresh subscription for new guest session", e)
            }

            android.util.Log.i("AuthRepository", "Sign-out complete. Local data cleared and fresh guest session established.")
        } catch (e: Exception) {
            android.util.Log.e("AuthRepository", "Error during sign-out/guest restoration", e)
        }
    }

    private fun clearLocalProfilePhotos() {
        preferenceManager.profilePhotoUri = null
        try {
            context.filesDir.listFiles { _, name -> name.startsWith("profile_photo_") }?.forEach { file ->
                file.delete()
            }
        } catch (e: Exception) {}
    }

    override suspend fun syncProfilePhoto(): String? {
        val user = auth.currentUser ?: return null
        return try {
            val result = storageRepository.getProfilePhotoDownloadUrl()
            if (result.isSuccess) {
                val downloadUrl = result.getOrNull()
                if (!downloadUrl.isNullOrBlank()) {
                    if (user.photoUrl == null || user.photoUrl.toString() != downloadUrl) {
                        user.updateProfile(
                            UserProfileChangeRequest.Builder()
                                .setPhotoUri(Uri.parse(downloadUrl))
                                .build()
                        ).await()
                    }
                    return downloadUrl
                }
            }

            // Image was deleted from Firebase Storage! Clean up locally and in Auth profile
            clearLocalProfilePhotos()
            if (user.photoUrl != null) {
                try {
                    user.updateProfile(
                        UserProfileChangeRequest.Builder()
                            .setPhotoUri(null)
                            .build()
                    ).await()
                } catch (ex: Exception) {}
            }
            null
        } catch (e: Exception) {
            clearLocalProfilePhotos()
            null
        }
    }

    override suspend fun deleteAccount(): Result<Unit> {
        return try {
            val user = auth.currentUser ?: return Result.failure(IllegalStateException("No user logged in"))
            
            // 1. Delete all images from Storage
            storageRepository.deleteAllUserImages()
            
            // 2. Delete all receipts from Firestore
            val receiptsCollection = firestore.collection("users").document(user.uid).collection("receipts")
            val snapshot = receiptsCollection.get().await()
            val batch = firestore.batch()
            for (doc in snapshot.documents) {
                batch.delete(doc.reference)
            }
            // Also delete the user document if it exists
            batch.delete(firestore.collection("users").document(user.uid))
            batch.commit().await()
            
            // 3. Delete from local database
            receiptDao.clearAllLocalData()
            
            // 4. Delete the Firebase Auth user account
            // Note: This may fail if the user hasn't logged in recently.
            user.delete().await()
            
            // 5. Restore a fresh guest session
            auth.signInAnonymously().await()

            // 6. Same gap as signOut(): populate the new session's Firestore doc now rather
            // than waiting for an incidental screen visit to call startConnection() again.
            try {
                billingRepository.refreshSubscription()
            } catch (e: Exception) {
                android.util.Log.e("AuthRepository", "Failed to refresh subscription for new guest session", e)
            }

            Result.success(Unit)
        } catch (e: Exception) {
            android.util.Log.e("AuthRepository", "Failed to delete account", e)
            Result.failure(e)
        }
    }
}
