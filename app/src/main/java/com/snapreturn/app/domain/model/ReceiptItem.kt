package com.snapreturn.app.domain.model

import java.time.LocalDate

/**
 * Domain model representing a single line item from a receipt.
 * Contains product details, return deadline information, and warranty claim instructions.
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
    val purchaseDate: LocalDate = LocalDate.now(),
    val calendarEventId: Long? = null,
    val isReturned: Boolean = false,
    val returnedAt: Long? = null,

    // --- Actionable Warranty Fields ---
    val hasWarranty: Boolean = false,
    val warrantyMonths: Int = 0,
    val warrantyExpiryDate: LocalDate? = null,
    val warrantyType: String? = null, // "MANUFACTURER", "STORE_PLAN", "LIFETIME"
    val warrantyProviderName: String? = null, // e.g. "Apple", "Dyson", "Allstate / SquareTrade"
    val claimPortalUrl: String? = null, // Direct link to start claim (e.g. "https://checkcoverage.apple.com")
    val supportPhone: String? = null, // e.g. "1-800-275-2273"
    val requiredForClaim: List<String> = emptyList(), // e.g. ["Serial Number", "Proof of Purchase (Receipt)", "Original Box Barcode"]
    val claimSteps: List<String> = emptyList(), // Step 1, Step 2, Step 3
    val whatIsCovered: String? = null, // Specific parts/labor rules
    val whatIsExcluded: String? = null, // Accidental damage vs liquid wear
    val serialNumber: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)
