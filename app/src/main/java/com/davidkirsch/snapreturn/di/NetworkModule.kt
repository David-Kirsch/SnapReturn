package com.davidkirsch.snapreturn.di

import com.davidkirsch.snapreturn.data.local.PreferenceManager
import com.davidkirsch.snapreturn.data.local.dao.GeminiReceiptParser
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    @Provides
    @Singleton
    fun provideGeminiReceiptParser(preferenceManager: PreferenceManager): GeminiReceiptParser {
        return GeminiReceiptParser(preferenceManager)
    }
}

