package com.davidkirsch.snapreturn.presentation.ui.viewmodel

import androidx.lifecycle.ViewModel
import com.davidkirsch.snapreturn.data.repository.BillingRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

/**
 * BillingViewModel - Exposes billing state to the UI
 */
@HiltViewModel
class BillingViewModel @Inject constructor(
    val billingRepository: BillingRepository
) : ViewModel()
