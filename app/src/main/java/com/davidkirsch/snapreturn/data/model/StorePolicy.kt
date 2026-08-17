package com.davidkirsch.snapreturn.data.model

import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class StorePolicy(
    val id: String,
    val storeName: String,
    val category: String, // "Electronics", "Apparel", "Home Goods", "Department Store", "Beauty"
    val returnWindowDays: Int,
    val windowDisplay: String, // e.g. "14 Days", "30 Days", "90 Days"
    val receiptRequired: Boolean,
    val restockingFeeAlert: String? = null,
    val freeReturnShipping: Boolean = false,
    val keyRules: List<String>,
    val holidayExtensionNote: String? = null
)
