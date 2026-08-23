package com.davidkirsch.snapreturn.presentation.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.*
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ReceiptImageManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    /**
     * Saves a bitmap to internal storage and returns the file URI as a string.
     */
    suspend fun saveReceiptImage(bitmap: Bitmap): String? = withContext(Dispatchers.IO) {
        try {
            val fileName = "receipt_${UUID.randomUUID()}.jpg"
            val file = File(context.filesDir, fileName)
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
            }
            Uri.fromFile(file).toString()
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    /**
     * Combines multiple bitmaps into a single vertical bitmap.
     * Useful for stitching multi-part scans of long receipts.
     */
    fun combineBitmaps(bitmaps: List<Bitmap>): Bitmap? {
        if (bitmaps.isEmpty()) return null
        if (bitmaps.size == 1) return bitmaps[0]

        try {
            val width = bitmaps.maxOf { it.width }
            val height = bitmaps.sumOf { it.height }

            // Create a large enough bitmap to hold all segments
            val combinedBitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(combinedBitmap)
            
            var currentY = 0f
            for (bitmap in bitmaps) {
                canvas.drawBitmap(bitmap, 0f, currentY, null)
                currentY += bitmap.height
            }
            return combinedBitmap
        } catch (e: OutOfMemoryError) {
            // If stitching fails due to size, fallback to the first bitmap to avoid crash
            return bitmaps.firstOrNull()
        } catch (e: Exception) {
            return bitmaps.firstOrNull()
        }
    }

    /**
     * Loads a bitmap from a URI string.
     */
    suspend fun loadReceiptImage(uriString: String): Bitmap? = withContext(Dispatchers.IO) {
        try {
            val uri = Uri.parse(uriString)
            val inputStream = context.contentResolver.openInputStream(uri)
            BitmapFactory.decodeStream(inputStream)
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    /**
     * Deletes a receipt image file from internal storage.
     */
    suspend fun deleteReceiptImage(uriString: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val uri = Uri.parse(uriString)
            if (uri.scheme == "file") {
                val file = File(uri.path ?: return@withContext false)
                if (file.exists()) {
                    file.delete()
                } else {
                    false
                }
            } else {
                false
            }
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }
}
