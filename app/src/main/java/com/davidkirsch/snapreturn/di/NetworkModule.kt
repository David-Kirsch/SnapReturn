package com.davidkirsch.snapreturn.di

import com.google.ai.client.generativeai.GenerativeModel
import com.davidkirsch.snapreturn.BuildConfig
import com.davidkirsch.snapreturn.data.local.dao.GeminiReceiptParser
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Qualifier
import javax.inject.Singleton

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ParsingModel

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class SearchModel

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    @Provides
    @Singleton
    @ParsingModel
    fun provideParsingModel(): GenerativeModel {
        return GenerativeModel(
            modelName = "gemini-2.5-flash",
            apiKey = BuildConfig.GOOGLE_AI_API_KEY
        )
    }

    @Provides
    @Singleton
    @SearchModel
    fun provideSearchModel(): GenerativeModel {
        // Using a capable model for policy lookup. 
        // Note: Explicit Tool.googleSearch() requires the newer Firebase AI SDK.
        // gemini-1.5-pro has high-quality internal grounding for retail policies.
        return GenerativeModel(
            modelName = "gemini-2.5-flash",
            apiKey = BuildConfig.GOOGLE_AI_API_KEY
        )
    }

    @Provides
    @Singleton
    fun provideGeminiReceiptParser(
        @ParsingModel parsingModel: GenerativeModel,
        @SearchModel searchModel: GenerativeModel
    ): GeminiReceiptParser {
        return GeminiReceiptParser(parsingModel, searchModel)
    }
}
