package com.snapreturn.app.data.local

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.onStart
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PreferenceManager @Inject constructor(
    @ApplicationContext context: Context
) {
    private val sharedPreferences: SharedPreferences =
        context.getSharedPreferences("snapreturn_prefs", Context.MODE_PRIVATE)

    companion object {
        const val KEY_REMINDERS_ENABLED = "reminders_enabled"
        const val KEY_REMINDERS_DAYS_BEFORE = "reminders_days_before"
        const val KEY_REMINDER_HOUR = "reminder_hour"
        const val KEY_REMINDER_MINUTE = "reminder_minute"
        const val KEY_ONBOARDING_COMPLETED = "onboarding_completed"
    }

    val remindersEnabledFlow: Flow<Boolean> = callbackFlow {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { prefs, key ->
            if (key == KEY_REMINDERS_ENABLED) {
                trySend(prefs.getBoolean(KEY_REMINDERS_ENABLED, true))
            }
        }
        sharedPreferences.registerOnSharedPreferenceChangeListener(listener)
        awaitClose { sharedPreferences.unregisterOnSharedPreferenceChangeListener(listener) }
    }.onStart { emit(remindersEnabled) }

    val remindersDaysBeforeFlow: Flow<Int> = callbackFlow {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { prefs, key ->
            if (key == KEY_REMINDERS_DAYS_BEFORE) {
                trySend(prefs.getInt(KEY_REMINDERS_DAYS_BEFORE, 1))
            }
        }
        sharedPreferences.registerOnSharedPreferenceChangeListener(listener)
        awaitClose { sharedPreferences.unregisterOnSharedPreferenceChangeListener(listener) }
    }.onStart { emit(remindersDaysBefore) }

    val reminderHourFlow: Flow<Int> = callbackFlow {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { prefs, key ->
            if (key == KEY_REMINDER_HOUR) {
                trySend(prefs.getInt(KEY_REMINDER_HOUR, 9))
            }
        }
        sharedPreferences.registerOnSharedPreferenceChangeListener(listener)
        awaitClose { sharedPreferences.unregisterOnSharedPreferenceChangeListener(listener) }
    }.onStart { emit(reminderHour) }

    val reminderMinuteFlow: Flow<Int> = callbackFlow {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { prefs, key ->
            if (key == KEY_REMINDER_MINUTE) {
                trySend(prefs.getInt(KEY_REMINDER_MINUTE, 0))
            }
        }
        sharedPreferences.registerOnSharedPreferenceChangeListener(listener)
        awaitClose { sharedPreferences.unregisterOnSharedPreferenceChangeListener(listener) }
    }.onStart { emit(reminderMinute) }

    var remindersEnabled: Boolean
        get() = sharedPreferences.getBoolean(KEY_REMINDERS_ENABLED, true)
        set(value) = sharedPreferences.edit().putBoolean(KEY_REMINDERS_ENABLED, value).apply()

    var remindersDaysBefore: Int
        get() = sharedPreferences.getInt(KEY_REMINDERS_DAYS_BEFORE, 1)
        set(value) = sharedPreferences.edit().putInt(KEY_REMINDERS_DAYS_BEFORE, value).apply()

    var reminderHour: Int
        get() = sharedPreferences.getInt(KEY_REMINDER_HOUR, 9)
        set(value) = sharedPreferences.edit().putInt(KEY_REMINDER_HOUR, value).apply()

    var reminderMinute: Int
        get() = sharedPreferences.getInt(KEY_REMINDER_MINUTE, 0)
        set(value) = sharedPreferences.edit().putInt(KEY_REMINDER_MINUTE, value).apply()

    var onboardingCompleted: Boolean
        get() = sharedPreferences.getBoolean(KEY_ONBOARDING_COMPLETED, false)
        set(value) = sharedPreferences.edit().putBoolean(KEY_ONBOARDING_COMPLETED, value).apply()
}
