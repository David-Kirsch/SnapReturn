package com.davidkirsch.snapreturn.data.local.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Room entity representing a receipt stored in the local database.
 */
@Entity(tableName = "receipts")
data class ReceiptEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val merchantName: String,
    val merchantAddress: String? = null,
    val purchaseDate: Long,
    val totalAmount: Double = 0.0,
    val imageUri: String? = null,
    val barcodeValue: String? = null,
    val barcodeFormat: String? = null,
    val rawOcrText: String? = null,
    val isPurchaseDateFound: Boolean = true,
    val returnPolicy: String? = null,
    val merchantFaviconUrl: String? = null,
    val paymentMethod: String? = null,
    @ColumnInfo(defaultValue = "'USD'")
    val currency: String = "USD",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)
