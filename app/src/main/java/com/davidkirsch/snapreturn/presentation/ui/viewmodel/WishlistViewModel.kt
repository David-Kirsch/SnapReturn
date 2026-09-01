package com.davidkirsch.snapreturn.presentation.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.davidkirsch.snapreturn.data.repository.WishlistRepository
import com.davidkirsch.snapreturn.domain.model.WishlistItem
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class WishlistViewModel @Inject constructor(
    private val repository: WishlistRepository,
    val billingRepository: com.davidkirsch.snapreturn.data.repository.BillingRepository
) : ViewModel() {

    init {
        Log.d("WishlistViewModel", "WishlistViewModel initialized")
    }

    val subscriptionTier = billingRepository.subscriptionTier

    private val _isAddingItem = MutableStateFlow(false)
    val isAddingItem: StateFlow<Boolean> = _isAddingItem.asStateFlow()

    val wishlist: StateFlow<List<WishlistItem>> = repository.getWishlistFlow()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    fun addItem(name: String, brand: String) {
        if (wishlist.value.size >= 6) {
            Log.w("WishlistViewModel", "Wishlist limit reached (6 items)")
            return
        }
        viewModelScope.launch {
            _isAddingItem.value = true
            try {
                repository.addWishlistItem(name, brand)
            } catch (e: Exception) {
                Log.e("WishlistViewModel", "Error adding item", e)
            } finally {
                _isAddingItem.value = false
            }
        }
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
