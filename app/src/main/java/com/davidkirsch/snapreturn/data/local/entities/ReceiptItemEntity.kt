package com.davidkirsch.snapreturn.data.local.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey
import com.davidkirsch.snapreturn.domain.model.CoverageLayer

/**
 * Room entity representing a line item from a receipt.
 */
@Entity(
    tableName = "receipt_items",
    foreignKeys = [
        ForeignKey(
            entity = ReceiptEntity::class,
            parentColumns = ["id"],
            childColumns = ["receiptId"],
            onDelete = ForeignKey.CASCADE,
            onUpdate = ForeignKey.CASCADE
        )
    ]
)
data class ReceiptItemEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val receiptId: Long,
    val itemName: String,
    val description: String? = null,
    val quantity: Int,
    val unitPrice: Double,
    val totalPrice: Double = 0.0,
    val returnDeadlineDate: Long? = null,
    val returnPolicyDays: Int? = null,
    val returnPolicySource: String? = null,
    val returnPolicySourceUrl: String? = null,
    val statutoryRightsSummary: String? = null,
    @ColumnInfo(defaultValue = "0")
    val returnPolicyVerified: Boolean = false,
    val category: String = "Other",
    val originalCategory: String? = null,
    val notes: String? = null,
    val imageUri: String? = null,
    val barcodeValue: String? = null,
    val barcodeFormat: String? = null,
    val confidence: String? = null,
    val isDeadlineManuallyEdited: Boolean = false,
    val merchantName: String = "",
    val brand: String? = null,
    val purchaseDate: Long = System.currentTimeMillis(),
    val isReturned: Boolean = false,
    val returnedAt: Long? = null,
    val factualReturnDate: Boolean = false,
    @ColumnInfo(defaultValue = "0")
    val isCorrected: Boolean = false,

    // --- Actionable Warranty Fields ---
    val hasWarranty: Boolean = false,
    val warrantyMonths: Int = 0,
    val warrantyExpiryDate: Long? = null,
    val warrantyType: String? = null,
    val warrantyProviderName: String? = null,
    val claimPortalUrl: String? = null,
    val supportPhone: String? = null,
    val requiredForClaim: List<String> = emptyList(),
    val claimSteps: List<String> = emptyList(),
    val whatIsCovered: String? = null,
    val whatIsExcluded: String? = null,
    val serialNumber: String? = null,

    // --- Overlapping Coverage Hierarchy ---
    val coverageLayers: List<CoverageLayer> = emptyList(),
    // User's manual pick of which currently-active coverage layer to file
    // through instead of the auto-selected one (a CoverageType name, or
    // null for automatic). See ReceiptItem.determineActiveCoverage().
    val preferredPrimaryCoverageType: String? = null,

    val calendarEventId: Long? = null,
    val paymentMethod: String? = null,
    val merchantFaviconUrl: String? = null,
    @ColumnInfo(defaultValue = "1")
    val priceTrackingActive: Boolean = true,
    val priceTrackingUntil: Long? = null,
    @ColumnInfo(defaultValue = "''")
    val stockImageUrl: String = "",
    val lastAlertedPrice: Double? = null,
    val lastAlertedMerchant: String? = null,
    val lastAlertedUrl: String? = null,
    val lastAlertedListingsJson: String? = null,
    val marketListings: List<com.davidkirsch.snapreturn.domain.model.PriceDropListing>? = emptyList(),
    val productId: String? = null,
    @ColumnInfo(defaultValue = "'[]'")
    val blacklistedProductIds: List<String> = emptyList(),
    @ColumnInfo(defaultValue = "'USD'")
    val currency: String = "USD",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)
