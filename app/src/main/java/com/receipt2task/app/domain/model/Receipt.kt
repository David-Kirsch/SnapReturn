package com.receipt2task.app.domain.model

import java.time.LocalDate

/**
 * Domain model representing a complete receipt.
 * Contains merchant info, purchase details, and associated items.
 */
data class Receipt(
    val id: String,
    val merchantName: String,
    val merchantAddress: String?,
    val purchaseDate: LocalDate,
    val totalAmount: Double,
    val items: List<ReceiptItem> = emptyList(),
    val imageUri: String?,
    val rawOcrText: String?,
    val returnPolicy: String?,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)
