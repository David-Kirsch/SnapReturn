package com.davidkirsch.snapreturn.di

import android.content.Context
import com.davidkirsch.snapreturn.data.local.PreferenceManager
import com.davidkirsch.snapreturn.presentation.utils.CalendarSyncManager
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object UtilModule {

    @Provides
    @Singleton
    fun provideCalendarSyncManager(
        @ApplicationContext context: Context,
        preferenceManager: PreferenceManager
    ): CalendarSyncManager {
        return CalendarSyncManager(context, preferenceManager)
    }
}
