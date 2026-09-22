package com.davidkirsch.snapreturn.presentation.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.davidkirsch.snapreturn.data.local.PreferenceManager
import com.davidkirsch.snapreturn.data.local.dao.GeminiReceiptParser
import com.davidkirsch.snapreturn.data.repository.WishlistRepository
import com.davidkirsch.snapreturn.domain.model.WishlistItem
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class WishlistViewModel @Inject constructor(
    private val repository: WishlistRepository,
    val billingRepository: com.davidkirsch.snapreturn.data.repository.BillingRepository,
    private val preferenceManager: PreferenceManager
) : ViewModel() {

    init {
        Log.d("WishlistViewModel", "WishlistViewModel initialized")
    }

    val subscriptionTier = billingRepository.subscriptionTier

    val userCurrencyCode: StateFlow<String> = preferenceManager.userLocationConfigFlow
        .map { it.currencyCode }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = preferenceManager.userCurrencyCode
        )

    private val _isAddingItem = MutableStateFlow(false)
    val isAddingItem: StateFlow<Boolean> = _isAddingItem.asStateFlow()

    private val _searchResults = MutableStateFlow<List<GeminiReceiptParser.ProductSearchResult>?>(null)
    val searchResults: StateFlow<List<GeminiReceiptParser.ProductSearchResult>?> = _searchResults.asStateFlow()

    fun clearSearchResults() {
        _searchResults.value = null
    }

    val wishlist: StateFlow<List<WishlistItem>> = repository.getWishlistFlow()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    fun searchWishlistProducts(name: String, brand: String, source: String) {
        if (wishlist.value.size >= 6) {
            Log.w("WishlistViewModel", "Wishlist limit reached (6 items)")
            return
        }
        viewModelScope.launch {
            _isAddingItem.value = true
            try {
                val results = repository.searchProducts(name, brand.takeIf { it.isNotBlank() }, source).getOrDefault(emptyList())
                _searchResults.value = results
            } catch (e: Exception) {
                Log.e("WishlistViewModel", "Error searching products", e)
                _searchResults.value = emptyList()
            } finally {
                _isAddingItem.value = false
            }
        }
    }

    fun addWishlistItemWithProduct(name: String, brand: String, productId: String, source: String, imageUrl: String) {
        viewModelScope.launch {
            _isAddingItem.value = true
            try {
                repository.addWishlistItemWithProduct(name, brand, productId, source, imageUrl)
                _searchResults.value = null
            } catch (e: Exception) {
                Log.e("WishlistViewModel", "Error adding item with product", e)
            } finally {
                _isAddingItem.value = false
            }
        }
    }

    fun addItem(name: String, brand: String, source: String) {
        searchWishlistProducts(name, brand, source)
    }

    fun deleteItem(id: String) {
        viewModelScope.launch {
            try {
                repository.deleteWishlistItem(id)
            } catch (e: Exception) {
                // In a real app, handle error via UI state
            }
        }	
    }

    fun resetItemMatch(item: WishlistItem) {
        viewModelScope.launch {
            try {
                repository.resetWishlistItemMatch(item.id, item.productId)
            } catch (e: Exception) {
                Log.e("WishlistViewModel", "Error resetting wishlist item match", e)
            }
        }
    }
}
