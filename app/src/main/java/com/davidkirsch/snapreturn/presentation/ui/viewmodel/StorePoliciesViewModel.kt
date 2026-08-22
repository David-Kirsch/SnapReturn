package com.davidkirsch.snapreturn.presentation.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.davidkirsch.snapreturn.data.model.StorePolicy
import com.davidkirsch.snapreturn.data.repository.StorePolicyRepository
import com.davidkirsch.snapreturn.presentation.utils.AnalyticsManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class StorePoliciesViewModel @Inject constructor(
    private val repository: StorePolicyRepository,
    val analyticsManager: AnalyticsManager
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedCategory = MutableStateFlow("All")
    val selectedCategory: StateFlow<String> = _selectedCategory.asStateFlow()

    val isSyncing = repository.isSyncing

    val categories: StateFlow<List<String>> = repository.policies.map { list ->
        listOf("All") + list.map { it.category }.distinct().sorted()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), listOf("All"))

    val filteredPolicies: StateFlow<List<StorePolicy>> = combine(
        repository.policies,
        _searchQuery,
        _selectedCategory
    ) { policies, query, category ->
        policies.filter { policy ->
            val matchesQuery = query.isBlank() || 
                policy.storeName.contains(query, ignoreCase = true)
            val matchesCategory = category == "All" || 
                policy.category.equals(category, ignoreCase = true)
            
            matchesQuery && matchesCategory
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        // Trigger background sync on initialization
        viewModelScope.launch {
            repository.syncPolicies()
        }
    }

    fun onSearchQueryChanged(query: String) {
        _searchQuery.value = query
        if (query.length >= 3) {
            analyticsManager.logStorePolicySearched(query)
        }
    }

    fun onCategorySelected(category: String) {
        _selectedCategory.value = category
    }

    fun refreshPolicies() {
        viewModelScope.launch {
            repository.syncPolicies(force = true)
        }
    }
}
