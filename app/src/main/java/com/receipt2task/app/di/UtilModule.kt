package com.receipt2task.app.di

import android.content.Context
import com.receipt2task.app.presentation.utils.CalendarSyncManager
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
    fun provideCalendarSyncManager(@ApplicationContext context: Context): CalendarSyncManager {
        return CalendarSyncManager(context)
    }
}
