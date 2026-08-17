package com.davidkirsch.snapreturn.data.repository

import android.content.Context
import com.davidkirsch.snapreturn.data.model.StorePolicy
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Repository for accessing store return policies.
 * Loads and caches policies from the bundled JSON asset.
 */
@Singleton
class StorePolicyRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {

    private val moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val cachedPolicies: List<StorePolicy> by lazy {
        loadPoliciesFromJson()
    }

    private fun loadPoliciesFromJson(): List<StorePolicy> {
        return try {
            val jsonString = context.assets.open("store_policies.json")
                .bufferedReader()
                .use { it.readText() }
            
            val type = Types.newParameterizedType(List::class.java, StorePolicy::class.java)
            val adapter = moshi.adapter<List<StorePolicy>>(type)
            adapter.fromJson(jsonString) ?: emptyList()
        } catch (e: Exception) {
            // Log error in production or handle accordingly
            emptyList()
        }
    }

    fun getAllPolicies(): List<StorePolicy> = cachedPolicies

    /**
     * Search for policies by name and/or category.
     * @param query Search string for store name
     * @param category Filter by category (e.g., "Electronics", "Apparel")
     */
    fun searchPolicies(query: String, category: String?): List<StorePolicy> {
        return cachedPolicies.filter { policy ->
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
        return cachedPolicies.find { it.id == id }
    }
}
