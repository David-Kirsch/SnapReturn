package com.receipt2task.app.di

import android.content.Context
import androidx.room.Room
import com.receipt2task.app.data.local.db.ReceiptDatabase
import com.receipt2task.app.data.local.dao.GeminiReceiptParser
import com.receipt2task.app.data.repository.ReceiptRepository
import com.receipt2task.app.data.repository.ReceiptRepositoryImpl
import com.receipt2task.app.domain.usecase.GetUpcomingDeadlinesUseCase
import com.receipt2task.app.domain.usecase.MarkItemAsReturnedUseCase
import com.receipt2task.app.domain.usecase.ScanReceiptUseCase
import com.receipt2task.app.domain.usecase.SaveReceiptWithSelectedItemsUseCase
import com.receipt2task.app.domain.usecase.UpdateReceiptItemUseCase
import com.receipt2task.app.domain.usecase.DeleteReceiptItemUseCase
import com.receipt2task.app.presentation.utils.CalendarSyncManager
import com.google.ai.client.generativeai.GenerativeModel

/**
 * ServiceLocator - Manual dependency injection without Hilt
 * Provides singleton instances of all dependencies
 */
object ServiceLocator {
    private var database: ReceiptDatabase? = null
    private var repository: ReceiptRepository? = null
    private var geminiParser: GeminiReceiptParser? = null
    private var scanReceiptUseCase: ScanReceiptUseCase? = null
    private var saveReceiptUseCase: SaveReceiptWithSelectedItemsUseCase? = null
    private var getUpcomingDeadlinesUseCase: GetUpcomingDeadlinesUseCase? = null
    private var markItemAsReturnedUseCase: MarkItemAsReturnedUseCase? = null
    private var updateReceiptItemUseCase: UpdateReceiptItemUseCase? = null
    private var deleteReceiptItemUseCase: DeleteReceiptItemUseCase? = null
    private var calendarSyncManager: CalendarSyncManager? = null

    fun initializeDatabase(context: Context) {
        if (database == null) {
            database = Room.databaseBuilder(
                context,
                ReceiptDatabase::class.java,
                "receipt_database"
            ).fallbackToDestructiveMigration().build()
        }
        if (calendarSyncManager == null) {
            calendarSyncManager = CalendarSyncManager(context.applicationContext)
        }
    }

    fun getReceiptDatabase(): ReceiptDatabase {
        return database ?: throw IllegalStateException("Database not initialized. Call initializeDatabase() first.")
    }

    fun getCalendarSyncManager(): CalendarSyncManager {
        return calendarSyncManager ?: throw IllegalStateException("CalendarSyncManager not initialized. Call initializeDatabase() first.")
    }

    fun getGeminiParser(): GeminiReceiptParser {
        if (geminiParser == null) {
            val apiKey = com.receipt2task.app.BuildConfig.GOOGLE_AI_API_KEY
            if (apiKey.isEmpty()) {
                throw IllegalStateException("Gemini API Key is missing. Please add GOOGLE_AI_API_KEY to your local.properties file.")
            }
            val generativeModel = GenerativeModel(
                modelName = "gemini-2.5-flash",
                apiKey = apiKey
            )
            geminiParser = GeminiReceiptParser(generativeModel)
        }
        return geminiParser!!
    }

    fun getReceiptRepository(): ReceiptRepository {
        if (repository == null) {
            val db = getReceiptDatabase()
            val parser = getGeminiParser()
            repository = ReceiptRepositoryImpl(db.receiptDao(), parser)
        }
        return repository!!
    }

    fun getScanReceiptUseCase(): ScanReceiptUseCase {
        if (scanReceiptUseCase == null) {
            val repo = getReceiptRepository()
            val parser = getGeminiParser()
            scanReceiptUseCase = ScanReceiptUseCase(parser)
        }
        return scanReceiptUseCase!!
    }

    fun getSaveReceiptWithSelectedItemsUseCase(): SaveReceiptWithSelectedItemsUseCase {
        if (saveReceiptUseCase == null) {
            val repo = getReceiptRepository()
            val calendarSync = getCalendarSyncManager()
            saveReceiptUseCase = SaveReceiptWithSelectedItemsUseCase(repo, calendarSync)
        }
        return saveReceiptUseCase!!
    }

    fun getGetUpcomingDeadlinesUseCase(): GetUpcomingDeadlinesUseCase {
        if (getUpcomingDeadlinesUseCase == null) {
            val repo = getReceiptRepository()
            getUpcomingDeadlinesUseCase = GetUpcomingDeadlinesUseCase(repo)
        }
        return getUpcomingDeadlinesUseCase!!
    }

    fun getMarkItemAsReturnedUseCase(): MarkItemAsReturnedUseCase {
        if (markItemAsReturnedUseCase == null) {
            val repo = getReceiptRepository()
            markItemAsReturnedUseCase = MarkItemAsReturnedUseCase(repo)
        }
        return markItemAsReturnedUseCase!!
    }

    fun getUpdateReceiptItemUseCase(): UpdateReceiptItemUseCase {
        if (updateReceiptItemUseCase == null) {
            val repo = getReceiptRepository()
            updateReceiptItemUseCase = UpdateReceiptItemUseCase(repo)
        }
        return updateReceiptItemUseCase!!
    }

    fun getDeleteReceiptItemUseCase(): DeleteReceiptItemUseCase {
        if (deleteReceiptItemUseCase == null) {
            val repo = getReceiptRepository()
            val calendarSync = getCalendarSyncManager()
            deleteReceiptItemUseCase = DeleteReceiptItemUseCase(repo, calendarSync)
        }
        return deleteReceiptItemUseCase!!
    }
}
