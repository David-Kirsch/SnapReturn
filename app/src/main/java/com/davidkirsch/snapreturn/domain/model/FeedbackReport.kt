package com.davidkirsch.snapreturn.domain.model

import com.google.firebase.Timestamp

/**
 * Data model for an in-app feedback or issue report.
 */
data class FeedbackReport(
    val category: String,
    val description: String,
    val appVersionName: String,
    val appVersionCode: Long,
    val osVersion: String,
    val sdkInt: Int,
    val manufacturer: String,
    val model: String,
    val isOnline: Boolean,
    val subscriptionStatus: String,
    val userId: String?,
    val imageUrl: String? = null,
    val imageUrls: List<String> = emptyList(),
    val timestamp: Timestamp = Timestamp.now()
)
