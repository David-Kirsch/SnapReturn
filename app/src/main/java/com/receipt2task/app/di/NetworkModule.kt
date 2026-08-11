package com.receipt2task.app.di

import com.google.ai.client.generativeai.GenerativeModel
import com.receipt2task.app.BuildConfig
import com.receipt2task.app.data.local.dao.GeminiReceiptParser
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
    fun provideGenerativeModel(): GenerativeModel {
        return GenerativeModel(
            modelName = "gemini-2.5-flash",
            apiKey = BuildConfig.GOOGLE_AI_API_KEY
        )
    }

    @Provides
    @Singleton
    fun provideGeminiReceiptParser(generativeModel: GenerativeModel): GeminiReceiptParser {
        return GeminiReceiptParser(generativeModel)
    }
}
