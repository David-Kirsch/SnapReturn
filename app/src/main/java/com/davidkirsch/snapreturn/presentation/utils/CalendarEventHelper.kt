package com.davidkirsch.snapreturn.presentation.utils

import android.content.Context
import android.content.Intent
import android.provider.CalendarContract
import com.davidkirsch.snapreturn.domain.model.ReceiptItem
import java.time.ZoneId

/**
 * Helper utility for creating calendar events for task return deadlines.
 */
object CalendarEventHelper {

    /**
     * Creates a calendar event for the return deadline of a task.
     * Opens the system calendar app to allow the user to confirm and add the event.
     * 
     * @param context Android context for starting the activity
     * @param task The receipt item containing deadline and details
     * @param merchantName The merchant/store name where the item was purchased
     */
    fun addReturnDeadlineCalendarEvent(
        context: Context,
        task: ReceiptItem,
        merchantName: String
    ) {
        val deadline = task.returnDeadlineDate ?: return
        // Set event for 9:00 AM on the deadline day
        val startMillis = deadline
            .atTime(9, 0)
            .atZone(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()

        // 1-hour duration
        val endMillis = startMillis + (60 * 60 * 1000)

        val formattedPrice = String.format("%.2f", task.totalPrice)

        val intent = Intent(Intent.ACTION_INSERT).apply {
            data = CalendarContract.Events.CONTENT_URI
            putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, startMillis)
            putExtra(CalendarContract.EXTRA_EVENT_END_TIME, endMillis)

            // Event Title
            putExtra(
                CalendarContract.Events.TITLE,
                "LAST DAY: Return ${task.itemName} to $merchantName"
            )

            // Detailed Event Description
            putExtra(
                CalendarContract.Events.DESCRIPTION,
                "Today is the final day to return ${task.itemName} ($$$formattedPrice) to $merchantName for a full refund. Check SnapReturn for the scanned receipt image."
            )

            putExtra(CalendarContract.Events.EVENT_LOCATION, merchantName)
            putExtra(CalendarContract.Events.AVAILABILITY, CalendarContract.Events.AVAILABILITY_BUSY)
        }

        try {
            context.startActivity(intent)
        } catch (e: Exception) {
            // Calendar app may not be available; silently fail
            e.printStackTrace()
        }
    }
}
