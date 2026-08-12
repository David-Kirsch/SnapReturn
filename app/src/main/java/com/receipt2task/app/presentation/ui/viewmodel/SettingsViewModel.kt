package com.receipt2task.app.presentation.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.receipt2task.app.data.local.PreferenceManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val preferenceManager: PreferenceManager
) : ViewModel() {

    val remindersEnabled: StateFlow<Boolean> = preferenceManager.remindersEnabledFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), preferenceManager.remindersEnabled)

    val remindersDaysBefore: StateFlow<Int> = preferenceManager.remindersDaysBeforeFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), preferenceManager.remindersDaysBefore)

    fun toggleReminders(enabled: Boolean) {
        preferenceManager.remindersEnabled = enabled
    }

    fun setRemindersDaysBefore(days: Int) {
        preferenceManager.remindersDaysBefore = days
    }
}
