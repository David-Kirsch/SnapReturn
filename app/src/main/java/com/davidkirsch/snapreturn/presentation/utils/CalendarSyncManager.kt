package com.davidkirsch.snapreturn.presentation.utils

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import android.util.Log
import androidx.core.content.ContextCompat
import com.davidkirsch.snapreturn.domain.model.ReceiptItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.ZoneId
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

class CalendarSyncManager(private val context: Context) {
    
    private val TAG = "CalendarSyncManager"
    private val syncMutex = Mutex()
    private val _isSyncing = AtomicBoolean(false)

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

    /**
     * Creates or updates the return-deadline event for [task].
     * Returns the event id to persist, or null if permissions are missing / the write failed.
     */
    suspend fun upsertReturnDeadlineEvent(task: ReceiptItem): Long? =
        withContext(Dispatchers.IO) {
            if (!hasCalendarPermissions()) {
                Log.w(TAG, "Calendar permissions not granted")
                return@withContext null
            }

            val existingId = task.calendarEventId?.takeIf { eventExists(it) }
            val result = if (existingId != null) {
                Log.d(TAG, "Updating existing calendar event ID: $existingId for task: ${task.itemName}")
                updateEvent(existingId, task)
            } else {
                Log.d(TAG, "Creating new calendar event for task: ${task.itemName}")
                createEvent(task)
            }
            
            if (result != null) {
                Log.d(TAG, "✅ Calendar event ${if (existingId != null) "updated" else "created"} successfully with ID: $result")
            } else {
                Log.e(TAG, "❌ Failed to ${if (existingId != null) "update" else "create"} calendar event for task: ${task.itemName}")
            }
            
            result
        }

    suspend fun deleteReturnDeadlineEvent(eventId: Long?): Boolean =
        withContext(Dispatchers.IO) {
            if (eventId == null || !hasCalendarPermissions()) return@withContext false
            runCatching {
                val uri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, eventId)
                context.contentResolver.delete(uri, null, null) > 0
            }.getOrDefault(false)
        }

    // ---- internals ----

    private fun eventValues(task: ReceiptItem): ContentValues {
        val zone = ZoneId.systemDefault()
        val start = task.returnDeadlineDate.atTime(9, 0).atZone(zone).toInstant().toEpochMilli()
        val end = start + 60 * 60 * 1000
        val price = String.format(Locale.US, "%.2f", task.totalPrice)
        val merchant = task.merchantName

        return ContentValues().apply {
            put(CalendarContract.Events.TITLE, "LAST DAY: Return ${task.itemName} to $merchant")
            put(
                CalendarContract.Events.DESCRIPTION,
                "Today is the final day to return ${task.itemName} ($$price) to $merchant " +
                        "for a full refund. Check SnapReturn for the scanned receipt image."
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
        val calendarId = writableCalendarId() ?: run {
            Log.e(TAG, "No writable calendar found!")
            return@runCatching null
        }
        
        Log.d(TAG, "Creating event in calendar ID: $calendarId")
        
        val values = eventValues(task).apply {
            put(CalendarContract.Events.CALENDAR_ID, calendarId)
        }

        // Check for an existing event with the same title and start time to prevent duplicates
        val duplicateId = findDuplicateEvent(values)
        if (duplicateId != null) {
            Log.d(TAG, "Found existing duplicate event with ID: $duplicateId, skipping insertion.")
            return@runCatching duplicateId
        }
        
        val uri = context.contentResolver.insert(CalendarContract.Events.CONTENT_URI, values)
        val id = uri?.lastPathSegment?.toLongOrNull()
        
        if (id != null) {
            Log.d(TAG, "Event created with ID: $id, adding reminder...")
            addReminder(id)
            
            // Log the calendar name for debugging
            logCalendarInfo(calendarId)
        }
        
        id
    }.getOrElse { e ->
        Log.e(TAG, "Exception creating calendar event", e)
        null
    }

    private fun findDuplicateEvent(values: ContentValues): Long? = runCatching {
        val title = values.getAsString(CalendarContract.Events.TITLE)
        val start = values.getAsLong(CalendarContract.Events.DTSTART)
        
        // Search globally across all calendars for an event with same title and start time
        val selection = "${CalendarContract.Events.TITLE} = ? AND " +
                "${CalendarContract.Events.DTSTART} = ? AND " +
                "${CalendarContract.Events.DELETED} != 1"
        
        val selectionArgs = arrayOf(title, start.toString())

        context.contentResolver.query(
            CalendarContract.Events.CONTENT_URI,
            arrayOf(CalendarContract.Events._ID),
            selection,
            selectionArgs,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val foundId = cursor.getLong(0)
                Log.d(TAG, "🔍 foundDuplicateEvent: Match found! ID: $foundId")
                foundId 
            } else null
        }
    }.getOrNull()

    private fun updateEvent(eventId: Long, task: ReceiptItem): Long? = runCatching {
        val uri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, eventId)
        val rows = context.contentResolver.update(uri, eventValues(task), null, null)
        // If the row vanished between the exists-check and the write, fall back to creating.
        if (rows > 0) eventId else createEvent(task)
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
                        return@runCatching id
                    }
                } while (c.moveToNext())
                
                Log.d(TAG, "Using first available writable calendar: $bestId")
                bestId
            } else {
                Log.w(TAG, "No writable calendars found with access level >= CONTRIBUTOR.")
                
                // Fallback: Query all calendars to see what's available for debugging
                logAllCalendars()
                null
            }
        }
    }.getOrElse { e ->
        Log.e(TAG, "Error finding writable calendar", e)
        null
    }

    private fun logAllCalendars() {
        runCatching {
            context.contentResolver.query(
                CalendarContract.Calendars.CONTENT_URI,
                arrayOf(
                    CalendarContract.Calendars._ID,
                    CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
                    CalendarContract.Calendars.ACCOUNT_NAME,
                    CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL,
                    CalendarContract.Calendars.VISIBLE
                ),
                null, null, null
            )?.use { c ->
                Log.d(TAG, "--- Listing all available calendars ---")
                while (c.moveToNext()) {
                    val id = c.getLong(0)
                    val name = c.getString(1)
                    val account = c.getString(2)
                    val access = c.getInt(3)
                    val visible = c.getInt(4)
                    Log.d(TAG, "Calendar ID: $id, Name: $name, Account: $account, Access: $access, Visible: $visible")
                }
                Log.d(TAG, "--- End of calendar list ---")
            }
        }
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
    fun notifyCalendarChanged(errorMessage: String? = null, showToast: Boolean = true) {
        runCatching {
            // Notify that calendar data has changed - helps some apps refresh faster
            context.contentResolver.notifyChange(CalendarContract.Events.CONTENT_URI, null)
            Log.d(TAG, "📢 Notified calendar apps of changes")
            
            if (showToast) {
                // Show a toast to inform user
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    val message = errorMessage ?: "Calendar events created! Open your calendar app to view."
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
