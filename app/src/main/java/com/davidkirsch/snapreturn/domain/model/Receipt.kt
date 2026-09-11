package com.davidkirsch.snapreturn.domain.model

import com.google.firebase.firestore.Exclude
import java.time.LocalDate

/**
 * Domain model representing a complete receipt.
 * Contains merchant info, purchase details, and associated items.
 * 
 * Note: Firestore-compatible with default values and String-based date mapping.
 */
data class Receipt(
    val id: String = "",
    val merchantName: String = "",
    val merchantAddress: String? = null,
    val purchaseDateString: String = LocalDate.now().toString(),
    val totalAmount: Double = 0.0,
    val items: List<ReceiptItem> = emptyList(),
    val imageUri: String? = null,
    val barcodeValue: String? = null,
    val barcodeFormat: String? = null,
    val rawOcrText: String? = null,
    val isPurchaseDateFound: Boolean = true,
    val returnPolicy: String? = null,
    val merchantFaviconUrl: String? = null,
    val paymentMethod: String? = null,
    val currency: String = "USD",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    @get:Exclude
    val purchaseDate: LocalDate
        get() = try {
            LocalDate.parse(purchaseDateString)
        } catch (e: Exception) {
            LocalDate.now()
        }
}
