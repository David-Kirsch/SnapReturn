package com.davidkirsch.snapreturn.data.local.entities

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Room entity logging a single detected price drop, so "money saved from
 * price drops" can be a real weekly/monthly/yearly history on the Insights
 * screen instead of only ever reflecting whatever's currently on sale.
 *
 * One row is written the moment SyncManager notices an item's tracked price
 * dropped below what the user paid (see SyncManager.maybeLogPriceDropSavings) --
 * never retroactively and never recomputed later, so this table is an
 * append-only ledger of "we saw this drop on this date," independent of
 * whatever the item's live marketListings/lastAlertedPrice show today (those
 * can change again, or the item can be deleted, without altering history).
 *
 * Deliberately not foreign-keyed to receipt_items: a returned or deleted
 * item's past savings should stay in the user's history, so itemId/itemName/
 * merchantName/category are denormalized copies taken at detection time
 * rather than a join that could go stale or cascade-delete.
 */
@Entity(tableName = "price_drop_savings_events")
data class PriceDropSavingsEventEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    // The receipt_items.id this drop was detected on. Not a Room @ForeignKey
    // on purpose (see class doc) -- kept only so a future screen could still
    // deep-link to the item if it still exists.
    val itemId: Long,
    val itemName: String,
    val merchantName: String,
    val category: String,
    val originalPrice: Double,
    val newPrice: Double,
    val amountSaved: Double,
    val currency: String,
    val detectedAt: Long
)
