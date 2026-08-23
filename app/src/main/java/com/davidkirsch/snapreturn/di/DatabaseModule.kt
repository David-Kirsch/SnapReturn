package com.davidkirsch.snapreturn.di

import android.content.Context
import androidx.room.Room
import com.davidkirsch.snapreturn.data.local.dao.ReceiptDao
import com.davidkirsch.snapreturn.data.local.db.ReceiptDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): ReceiptDatabase {
        return Room.databaseBuilder(
            context,
            ReceiptDatabase::class.java,
            "snapreturn_db"
        )
        // .fallbackToDestructiveMigration() // Removed to avoid losing user data. Use migrations instead.
        .build()
    }

    @Provides
    fun provideReceiptDao(database: ReceiptDatabase): ReceiptDao {
        return database.receiptDao()
    }
}
