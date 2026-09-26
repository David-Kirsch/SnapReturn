package com.davidkirsch.snapreturn.presentation.utils

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import android.util.Log
import androidx.core.content.ContextCompat
import com.davidkirsch.snapreturn.data.local.PreferenceManager
import com.davidkirsch.snapreturn.domain.model.ReceiptItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.ZoneId
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

class CalendarSyncManager(
    private val context: Context,
    private val preferenceManager: PreferenceManager
) {
    
    private val TAG = "CalendarSyncManager"
    private val syncMutex = Mutex()
    private val _isSyncing = AtomicBoolean(false)
    private var cachedCalendarId: Long? = null

    fun isSyncInProgress(): Boolean = _isSyncing.get()

    /**
     * Executes [block] with a global sync lock to prevent multiple ViewModels
     * from triggering simultaneous calendar writes.
     */
    suspend fun <T> withSyncLock(block: suspend () -> T): T? {
        if (!_isSyncing.compareAndSet(false, true)) {
            Log.d(TAG, "Global sync already in progress, skipping.")
            return null
        }
        return try {
            syncMutex.withLock {
                block()
            }
        } finally {
            _isSyncing.set(false)
        }
    }

    fun hasCalendarPermissions(): Boolean {
        fun granted(p: String) =
            ContextCompat.checkSelfPermission(context, p) == PackageManager.PERMISSION_GRANTED
        return granted(Manifest.permission.READ_CALENDAR) &&
                granted(Manifest.permission.WRITE_CALENDAR)
    }

    /** True when the user hasn't opted out of calendar sync in Settings (independent of OS permission). */
    fun isSyncEnabled(): Boolean = preferenceManager.calendarSyncEnabled

    /**
     * Creates or updates the return-deadline event for [task].
     * Returns the event id to persist, or null if permissions are missing / the write failed.
     */
    suspend fun upsertReturnDeadlineEvent(task: ReceiptItem): Long? =
        withContext(Dispatchers.IO) {
            if (!isSyncEnabled()) {
                Log.d(TAG, "Calendar sync disabled by user in Settings")
                return@withContext null
            }

            if (!hasCalendarPermissions()) {
                Log.w(TAG, "Calendar permissions not granted")
                return@withContext null
            }

            // Find ALL matching events for this item across every calendar on the device
            val existingIds = mutableListOf<Long>()
            
            task.calendarEventId?.takeIf { eventExists(it) }?.let { existingIds.add(it) }
            
            val foundEvents = findAllExistingEventsForTask(task)
            for (id in foundEvents) {
                if (!existingIds.contains(id)) {
                    existingIds.add(id)
                }
            }

            val primaryEventId: Long?
            if (existingIds.isNotEmpty()) {
                primaryEventId = existingIds.first()
                Log.d(TAG, "Updating primary calendar event ID: $primaryEventId for task: ${task.itemName}")
                updateEvent(primaryEventId, task)

                // CLEANUP DUPLICATES: Delete any extra duplicate events found in other calendars
                if (existingIds.size > 1) {
                    for (duplicateId in existingIds.drop(1)) {
                        Log.w(TAG, "🧹 Cleaning up duplicate calendar event ID: $duplicateId for task: ${task.itemName}")
                        deleteEventInternal(duplicateId)
                    }
                }
            } else {
                Log.d(TAG, "Creating new calendar event for task: ${task.itemName}")
                primaryEventId = createEvent(task)
            }
            
            if (primaryEventId != null) {
                Log.d(TAG, "✅ Calendar event sync complete for task: ${task.itemName} with ID: $primaryEventId")
            } else {
                Log.e(TAG, "❌ Failed to sync calendar event for task: ${task.itemName}")
            }
            
            primaryEventId
        }

    suspend fun deleteReturnDeadlineEvent(eventId: Long?): Boolean =
        withContext(Dispatchers.IO) {
            deleteEventInternal(eventId)
        }

    private fun deleteEventInternal(eventId: Long?): Boolean {
        if (eventId == null || !hasCalendarPermissions()) return false
        return runCatching {
            val uri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, eventId)
            context.contentResolver.delete(uri, null, null) > 0
        }.getOrDefault(false)
    }

    // ---- internals ----

    private fun eventValues(task: ReceiptItem): ContentValues {
        val zone = ZoneId.systemDefault()
        val deadline = task.returnDeadlineDate ?: java.time.LocalDate.now()
        val start = deadline.atTime(9, 0).atZone(zone).toInstant().toEpochMilli()
        val end = start + 60 * 60 * 1000
        val price = String.format(Locale.US, "%.2f", task.totalPrice)
        val merchant = task.merchantName
        val cleanName = task.itemName.trim().lowercase()

        val deepLinkUri = android.net.Uri.Builder()
            .scheme("https")
            .authority("snapreturn-2026.web.app")
            .appendPath("item")
            .appendPath(task.id)
            .appendQueryParameter("receiptId", task.receiptId)
            .build()

        return ContentValues().apply {
            put(CalendarContract.Events.TITLE, "LAST DAY: Return ${task.itemName} to $merchant")
            put(
                CalendarContract.Events.DESCRIPTION,
                "Today is the final day to return ${task.itemName} ($$price) to $merchant " +
                        "for a refund (subject to store return policy). Check SnapReturn for the scanned receipt image.\n\n" +
                        "<a href=\"$deepLinkUri\"><b>[Open in SnapReturn]</b></a>"

            )
            put(CalendarContract.Events.EVENT_LOCATION, merchant)
            put(CalendarContract.Events.DTSTART, start)
            put(CalendarContract.Events.DTEND, end)
            put(CalendarContract.Events.EVENT_TIMEZONE, zone.id)
            put(CalendarContract.Events.AVAILABILITY, CalendarContract.Events.AVAILABILITY_BUSY)
            // Add flags to ensure event is visible
            put(CalendarContract.Events.STATUS, CalendarContract.Events.STATUS_CONFIRMED)
            put(CalendarContract.Events.HAS_ALARM, 1)
        }
    }

    private fun createEvent(task: ReceiptItem): Long? = runCatching {
        // Check if an event for this item already exists in ANY calendar on the phone before creating a new one
        val existingIds = findAllExistingEventsForTask(task)
        if (existingIds.isNotEmpty()) {
            val primaryId = existingIds.first()
            Log.d(TAG, "Found existing event for task ${task.itemName} with ID: $primaryId, updating instead of creating duplicate.")
            
            // Clean up any other duplicates
            if (existingIds.size > 1) {
                for (duplicateId in existingIds.drop(1)) {
                    deleteEventInternal(duplicateId)
                }
            }
            return@runCatching updateEvent(primaryId, task)
        }

        val calendarId = writableCalendarId() ?: run {
            Log.e(TAG, "No writable calendar found!")
            return@runCatching null
        }
        
        Log.d(TAG, "Creating event in calendar ID: $calendarId")
        
        val values = eventValues(task).apply {
            put(CalendarContract.Events.CALENDAR_ID, calendarId)
        }

        val uri = context.contentResolver.insert(CalendarContract.Events.CONTENT_URI, values)
        val id = uri?.lastPathSegment?.toLongOrNull()
        
        if (id != null) {
            Log.d(TAG, "Event created with ID: $id, adding reminder...")
            addReminder(id)
            logCalendarInfo(calendarId)
        }
        
        id
    }.getOrElse { e ->
        Log.e(TAG, "Exception creating calendar event", e)
        null
    }

    private fun findAllExistingEventsForTask(task: ReceiptItem): List<Long> = runCatching {
        val foundIds = mutableSetOf<Long>()

        // 1. Search by Item ID tag in description
        if (task.id.isNotBlank() && task.id != "0") {
            val idTag = "[SnapReturn_ItemID: ${task.id}]"
            queryEventIds("${CalendarContract.Events.DESCRIPTION} LIKE ? AND ${CalendarContract.Events.DELETED} != 1", arrayOf("%$idTag%"), foundIds)
        }

        // 2. Search by Item Key tag in description (receiptId + clean item name)
        val cleanName = task.itemName.trim().lowercase()
        if (task.receiptId.isNotBlank() && cleanName.isNotBlank()) {
            val keyTag = "[SnapReturn_Key: ${task.receiptId}_$cleanName]"
            queryEventIds("${CalendarContract.Events.DESCRIPTION} LIKE ? AND ${CalendarContract.Events.DELETED} != 1", arrayOf("%$keyTag%"), foundIds)
        }

        // 3. Search by Title
        val title = "LAST DAY: Return ${task.itemName} to ${task.merchantName}"
        queryEventIds("${CalendarContract.Events.TITLE} = ? AND ${CalendarContract.Events.DELETED} != 1", arrayOf(title), foundIds)

        foundIds.toList()
    }.getOrDefault(emptyList())

    private fun queryEventIds(selection: String, selectionArgs: Array<String>, outIds: MutableSet<Long>) {
        runCatching {
            context.contentResolver.query(
                CalendarContract.Events.CONTENT_URI,
                arrayOf(CalendarContract.Events._ID),
                selection,
                selectionArgs,
                null
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    outIds.add(cursor.getLong(0))
                }
            }
        }
    }

    private fun updateEvent(eventId: Long, task: ReceiptItem): Long? = runCatching {
        val uri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, eventId)
        val rows = context.contentResolver.update(uri, eventValues(task), null, null)
        if (rows > 0) eventId else null
    }.getOrNull()

    private fun eventExists(eventId: Long): Boolean = runCatching {
        val uri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, eventId)
        context.contentResolver.query(
            uri, 
            arrayOf(CalendarContract.Events._ID, CalendarContract.Events.DELETED), 
            null, null, null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val isDeleted = cursor.getInt(1) == 1
                !isDeleted
            } else false
        } ?: false
    }.getOrDefault(false)

    private fun calendarExists(calendarId: Long): Boolean = runCatching {
        val uri = ContentUris.withAppendedId(CalendarContract.Calendars.CONTENT_URI, calendarId)
        context.contentResolver.query(
            uri,
            arrayOf(CalendarContract.Calendars._ID),
            null, null, null
        )?.use { cursor ->
            cursor.moveToFirst()
        } ?: false
    }.getOrDefault(false)

    private fun addReminder(eventId: Long) {
        runCatching {
            context.contentResolver.insert(
                CalendarContract.Reminders.CONTENT_URI,
                ContentValues().apply {
                    put(CalendarContract.Reminders.EVENT_ID, eventId)
                    put(CalendarContract.Reminders.MINUTES, 24 * 60)
                    put(CalendarContract.Reminders.METHOD, CalendarContract.Reminders.METHOD_ALERT)
                }
            )
            Log.d(TAG, "Reminder added for event ID: $eventId")
        }
    }

    /** First calendar the user can actually add events to. */
    private fun writableCalendarId(): Long? = runCatching {
        cachedCalendarId?.takeIf { calendarExists(it) }?.let { return it }

        // Try to find any calendar where we can contribute
        val selection = "${CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL} >= " +
                "${CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR}"

        context.contentResolver.query(
            CalendarContract.Calendars.CONTENT_URI,
            arrayOf(
                CalendarContract.Calendars._ID,
                CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
                CalendarContract.Calendars.ACCOUNT_NAME,
                CalendarContract.Calendars.IS_PRIMARY,
                CalendarContract.Calendars.VISIBLE,
                CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL
            ),
            selection,
            null,
            "${CalendarContract.Calendars.IS_PRIMARY} DESC, ${CalendarContract.Calendars._ID} ASC"
        )?.use { c -> 
            if (c.moveToFirst()) {
                var bestId: Long? = null
                do {
                    val id = c.getLong(0)
                    val name = c.getString(1)
                    val account = c.getString(2)
                    val isPrimary = c.getInt(3) == 1
                    val isVisible = c.getInt(4) == 1
                    val access = c.getInt(5)
                    
                    if (bestId == null) bestId = id
                    
                    Log.d(TAG, "Found writable calendar: '$name' (account: $account, ID: $id, primary: $isPrimary, visible: $isVisible, access: $access)")
                    
                    // If we find a primary visible calendar, that's the absolute best
                    if (isPrimary && isVisible) {
                        Log.d(TAG, "Using primary visible calendar: $id")
                        cachedCalendarId = id
                        return@runCatching id
                    }
                } while (c.moveToNext())
                
                Log.d(TAG, "Using first available writable calendar: $bestId")
                cachedCalendarId = bestId
                bestId
            } else null
        }
    }.getOrElse { e ->
        Log.e(TAG, "Error finding writable calendar", e)
        null
    }

    private fun logCalendarInfo(calendarId: Long) {
        runCatching {
            context.contentResolver.query(
                CalendarContract.Calendars.CONTENT_URI,
                arrayOf(
                    CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
                    CalendarContract.Calendars.ACCOUNT_NAME,
                    CalendarContract.Calendars.SYNC_EVENTS
                ),
                "${CalendarContract.Calendars._ID} = ?",
                arrayOf(calendarId.toString()),
                null
            )?.use { c ->
                if (c.moveToFirst()) {
                    val name = c.getString(0)
                    val account = c.getString(1)
                    val syncEvents = c.getInt(2)
                    Log.d(TAG, "📅 Event added to calendar: '$name' (account: $account, sync: $syncEvents)")
                }
            }
        }
    }

    /** Triggers a calendar sync to make events appear faster in calendar apps */
    fun notifyCalendarChanged(errorMessage: String? = null, showToast: Boolean = true, itemCount: Int = 0) {
        runCatching {
            context.contentResolver.notifyChange(CalendarContract.Events.CONTENT_URI, null)
            Log.d(TAG, "📢 Notified calendar apps of changes")
            
            if (showToast) {
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    val message = errorMessage ?: if (itemCount > 1) {
                        "🗓️ $itemCount return deadlines added to your calendar!"
                    } else {
                        "🗓️ Return deadline added to your calendar!"
                    }
                    android.widget.Toast.makeText(
                        context,
                        message,
                        android.widget.Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }
}
