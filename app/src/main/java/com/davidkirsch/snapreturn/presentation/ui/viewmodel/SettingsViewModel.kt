package com.davidkirsch.snapreturn.presentation.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.davidkirsch.snapreturn.data.local.PreferenceManager
import com.davidkirsch.snapreturn.presentation.utils.DeadlineReminderWorker
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val preferenceManager: PreferenceManager,
    @ApplicationContext private val context: Context
) : ViewModel() {

    val remindersEnabled: StateFlow<Boolean> = preferenceManager.remindersEnabledFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), preferenceManager.remindersEnabled)

    val remindersDaysBefore: StateFlow<Int> = preferenceManager.remindersDaysBeforeFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), preferenceManager.remindersDaysBefore)

    val reminderHour: StateFlow<Int> = preferenceManager.reminderHourFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), preferenceManager.reminderHour)

    val reminderMinute: StateFlow<Int> = preferenceManager.reminderMinuteFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), preferenceManager.reminderMinute)

    val priorityHighThreshold: StateFlow<Int> = preferenceManager.priorityHighThresholdFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), preferenceManager.priorityHighThreshold)

    val priorityMediumThreshold: StateFlow<Int> = preferenceManager.priorityMediumThresholdFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), preferenceManager.priorityMediumThreshold)

    fun toggleReminders(enabled: Boolean) {
        preferenceManager.remindersEnabled = enabled
        if (enabled) {
            scheduleReminder()
        } else {
            // Optional: cancel work if disabled
        }
    }

    fun setRemindersDaysBefore(days: Int) {
        preferenceManager.remindersDaysBefore = days
    }

    fun setPriorityHighThreshold(amount: Int) {
        preferenceManager.priorityHighThreshold = amount
    }

    fun setPriorityMediumThreshold(amount: Int) {
        preferenceManager.priorityMediumThreshold = amount
    }

    fun setReminderTime(hour: Int, minute: Int) {
        preferenceManager.reminderHour = hour
        preferenceManager.reminderMinute = minute
        if (preferenceManager.remindersEnabled) {
            scheduleReminder()
        }
    }

    fun resetOnboarding() {
        preferenceManager.onboardingCompleted = false
    }

    fun hasCalendarPermissions() = preferenceManager.remindersEnabled && preferenceManager.remindersDaysBefore > 0 // Placeholder logic, actual check in UI

    private fun scheduleReminder() {
        DeadlineReminderWorker.scheduleDaily(
            context,
            preferenceManager.reminderHour,
            preferenceManager.reminderMinute
        )
    }
}
