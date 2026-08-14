package com.snapreturn.app.domain.model

import java.time.LocalDate

/**
 * Domain model representing a single line item from a receipt.
 * Contains product details and return deadline information.
 */
data class ReceiptItem(
    val id: String,
    val receiptId: String,
    val itemName: String,
    val description: String?,
    val quantity: Int,
    val unitPrice: Double,
    val totalPrice: Double,
    val returnDeadlineDate: LocalDate,
    val returnPolicyDays: Int,
    val category: String = "Other",
    val originalCategory: String? = null,
    val notes: String?,
    val imageUri: String? = null,
    val barcodeValue: String? = null,
    val barcodeFormat: String? = null,
    val confidence: String? = null,
    val isDeadlineManuallyEdited: Boolean = false,
    val merchantName: String = "",
    val calendarEventId: Long? = null,
    val isReturned: Boolean = false,
    val returnedAt: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)
