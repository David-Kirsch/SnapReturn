package com.davidkirsch.snapreturn.data.repository

import android.content.Context
import android.util.Log
import com.davidkirsch.snapreturn.data.local.PreferenceManager
import com.davidkirsch.snapreturn.data.model.StorePolicy
import com.google.firebase.storage.FirebaseStorage
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Repository for accessing store return policies.
 * Loads policies from Firebase Storage with local fallback and caching.
 */
@Singleton
class StorePolicyRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val preferenceManager: PreferenceManager
) {

    private val TAG = "StorePolicyRepository"
    private val moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val _policies = MutableStateFlow<List<StorePolicy>>(emptyList())
    val policies: StateFlow<List<StorePolicy>> = _policies.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val localCacheFile = File(context.filesDir, "dynamic_store_policies.json")

    init {
        // Initial load from local sources
        _policies.value = loadPoliciesFromLocal()
    }

    /**
     * Loads policies from internal storage if available, otherwise from assets.
     */
    private fun loadPoliciesFromLocal(): List<StorePolicy> {
        return try {
            val jsonString = if (localCacheFile.exists()) {
                Log.d(TAG, "Loading policies from internal storage")
                localCacheFile.readText()
            } else {
                Log.d(TAG, "Loading policies from bundled assets")
                context.assets.open("store_policies.json")
                    .bufferedReader()
                    .use { it.readText() }
            }
            
            parseJson(jsonString)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to load local policies", e)
            emptyList()
        }
    }

    private fun parseJson(json: String): List<StorePolicy> {
        return try {
            val type = Types.newParameterizedType(List::class.java, StorePolicy::class.java)
            val adapter = moshi.adapter<List<StorePolicy>>(type)
            adapter.fromJson(json) ?: emptyList()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to parse policy JSON", e)
            emptyList()
        }
    }

    /**
     * Fetches the latest policies from Firebase Storage.
     * Compares the remote file's "updated" timestamp with our local record to avoid
     * unnecessary downloads.
     */
    suspend fun syncPolicies(force: Boolean = false) = withContext(Dispatchers.IO) {
        _isSyncing.value = true
        try {
            val storage = FirebaseStorage.getInstance()
            val policiesRef = storage.reference.child("store_policies.json")
            
            // 1. Fetch metadata first to check the remote update time
            val metadata = policiesRef.metadata.await()
            val remoteUpdateTime = metadata.updatedTimeMillis
            val localLastUpdated = preferenceManager.storePoliciesLastSync

            // 2. Only download if the remote file is newer than our last success, or if forced
            if (force || remoteUpdateTime > localLastUpdated || !localCacheFile.exists()) {
                Log.i(TAG, "Downloading newer policy version (Remote: $remoteUpdateTime, Local: $localLastUpdated)")
                
                // 3. Download the actual file content - increased to 5MB
                val bytes = policiesRef.getBytes(5 * 1024 * 1024).await() 
                val jsonString = String(bytes)
                
                // 4. Validate and save
                val freshPolicies = parseJson(jsonString)
                if (freshPolicies.isNotEmpty()) {
                    localCacheFile.writeText(jsonString)
                    _policies.value = freshPolicies
                    preferenceManager.storePoliciesLastSync = remoteUpdateTime
                    Log.i(TAG, "Policy sync complete. Updated to version: $remoteUpdateTime with ${freshPolicies.size} stores.")
                }
            } else {
                Log.d(TAG, "Sync skipped: Local version is up-to-date")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Remote policy sync failed", e)
        } finally {
            _isSyncing.value = false
        }
    }

    /**
     * Search for policies by name and/or category.
     */
    fun searchPolicies(query: String, category: String?): List<StorePolicy> {
        return _policies.value.filter { policy ->
            val matchesQuery = query.isBlank() || 
                policy.storeName.contains(query, ignoreCase = true)
            val matchesCategory = category == null || category == "All" || 
                policy.category.equals(category, ignoreCase = true)
            
            matchesQuery && matchesCategory
        }
    }

    /**
     * Get a single policy by ID.
     */
    fun getPolicyById(id: String): StorePolicy? {
        return _policies.value.find { it.id == id }
    }

    /**
     * Best-effort match of a merchant name (as extracted from a receipt, e.g. "Target"
     * or "BEST BUY #1234") against this curated, offline-available policy dataset.
     *
     * This is used as a fallback when the live Gemini return-policy lookup fails or
     * can't verify a source page for the merchant, so the app can still show a return
     * date for well-known retailers instead of leaving it blank.
     */
    fun findPolicyForMerchant(merchantName: String): StorePolicy? {
        val normalizedMerchant = normalizeStoreName(merchantName)
        if (normalizedMerchant.isBlank()) return null

        val current = _policies.value

        // Exact normalized match first, e.g. "Target" -> "target".
        current.firstOrNull { normalizeStoreName(it.storeName) == normalizedMerchant }?.let { return it }

        // Then containment in either direction, e.g. "Target Corp #1234" contains "target",
        // or "Bed Bath & Beyond" is contained in "Bed Bath & Beyond (Overstock)".
        return current.firstOrNull { policy ->
            val normalizedStore = normalizeStoreName(policy.storeName)
            normalizedStore.isNotBlank() &&
                (normalizedMerchant.contains(normalizedStore) || normalizedStore.contains(normalizedMerchant))
        }
    }

    private fun normalizeStoreName(name: String): String =
        name.lowercase().replace(Regex("[^a-z0-9]"), "")
}
