package com.davidkirsch.snapreturn.presentation.ui.viewmodel

import androidx.lifecycle.ViewModel
import com.davidkirsch.snapreturn.data.model.StorePolicy
import com.davidkirsch.snapreturn.data.repository.StorePolicyRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject

@HiltViewModel
class StorePoliciesViewModel @Inject constructor(
    private val repository: StorePolicyRepository
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedCategory = MutableStateFlow("All")
    val selectedCategory: StateFlow<String> = _selectedCategory.asStateFlow()

    private val _filteredPolicies = MutableStateFlow<List<StorePolicy>>(emptyList())
    val filteredPolicies: StateFlow<List<StorePolicy>> = _filteredPolicies.asStateFlow()

    val categories = listOf("All", "Electronics", "Apparel", "Home Goods", "Department Store", "Beauty")

    init {
        updateFilters()
    }

    fun onSearchQueryChanged(query: String) {
        _searchQuery.value = query
        updateFilters()
    }

    fun onCategorySelected(category: String) {
        _selectedCategory.value = category
        updateFilters()
    }

    private fun updateFilters() {
        _filteredPolicies.value = repository.searchPolicies(
            _searchQuery.value,
            if (_selectedCategory.value == "All") null else _selectedCategory.value
        )
    }
}
