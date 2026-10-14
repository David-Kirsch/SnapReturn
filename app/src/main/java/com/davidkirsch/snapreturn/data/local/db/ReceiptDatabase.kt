package com.davidkirsch.snapreturn.data.local.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.AutoMigration
import com.davidkirsch.snapreturn.data.local.dao.ReceiptDao
import com.davidkirsch.snapreturn.data.local.entities.ReceiptEntity
import com.davidkirsch.snapreturn.data.local.entities.ReceiptItemEntity
import com.davidkirsch.snapreturn.data.local.entities.PriceDropSavingsEventEntity

/**
 * Room Database for SnapReturn app.
 * Manages persistence of receipt scans and associated line-item return deadlines.
 *
 * Entities:
 * - ReceiptEntity: Represents a scanned receipt (merchant, purchase date, return policy, etc.)
 * - ReceiptItemEntity: Represents an individual line item with a return deadline
 *
 * Migration Strategy:
 * For production, implement Migration classes and add them via addMigrations().
 * Current version: 23 (added product-matching columns to ReceiptItemEntity)
 */
@Database(
    entities = [ReceiptEntity::class, ReceiptItemEntity::class, PriceDropSavingsEventEntity::class],
    version = 23,
    exportSchema = true,
    // Add autoMigrations here whenever you increment the version.
    autoMigrations = [
        AutoMigration(from = 9, to = 10),
        AutoMigration(from = 10, to = 11),
        AutoMigration(from = 11, to = 12),
        AutoMigration(from = 12, to = 13),
        AutoMigration(from = 13, to = 14),
        AutoMigration(from = 14, to = 15),
        AutoMigration(from = 15, to = 16),
        AutoMigration(from = 16, to = 17),
        AutoMigration(from = 17, to = 18),
        AutoMigration(from = 18, to = 19),
        // v20: added ReceiptItemEntity.preferredPrimaryCoverageType (nullable
        // with a default, so a straightforward auto-migration).
        AutoMigration(from = 19, to = 20),
        // v21: added the price_drop_savings_events table (Insights screen
        // history). A brand new table is a pure addition Room's schema diff
        // handles automatically, same as the earlier auto-migrations here.
        AutoMigration(from = 20, to = 21),
        // v22: added ReceiptItemEntity.warrantyReminderSent (nullable-with-default
        // column addition, same auto-migration shape as v19->v20).
        AutoMigration(from = 21, to = 22),
        // v23: added ReceiptItemEntity.receiptLineText, storeItemNumber,
        // matchStatus, pendingMatchJson (all nullable column additions).
        AutoMigration(from = 22, to = 23)
    ]
)
@androidx.room.TypeConverters(RoomConverters::class)
abstract class ReceiptDatabase : RoomDatabase() {

    /**
     * Get the ReceiptDao for receipt and item operations.
     */
    abstract fun receiptDao(): ReceiptDao

    companion object {
        private const val DATABASE_NAME = "snapreturn_db"

        @Volatile
        private var instance: ReceiptDatabase? = null

        /**
         * Lazy singleton initialization using double-checked locking.
         * Called from Hilt module for dependency injection.
         */
        fun getInstance(context: Context): ReceiptDatabase =
            instance ?: synchronized(this) {
                instance ?: buildDatabase(context).also { instance = it }
            }

        private fun buildDatabase(context: Context): ReceiptDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                ReceiptDatabase::class.java,
                DATABASE_NAME
            )
                // .fallbackToDestructiveMigration() // Removed to prevent data loss during schema changes
                .build()
        }

        /**
         * For testing: clear the singleton instance.
         */
        fun destroyInstance() {
            instance = null
        }
    }
}
