package com.davidkirsch.snapreturn.presentation.utils

import android.graphics.Bitmap
import android.graphics.Color
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import com.google.zxing.BarcodeFormat
import com.google.zxing.MultiFormatWriter
import com.google.zxing.EncodeHintType
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BarcodeManager @Inject constructor() {

    /**
     * Extracts barcode data from a bitmap using ML Kit.
     */
    suspend fun extractBarcode(bitmap: Bitmap): Pair<String, String>? {
        val image = InputImage.fromBitmap(bitmap, 0)
        val scanner = BarcodeScanning.getClient()
        
        return try {
            val barcodes = scanner.process(image).await()
            if (barcodes.isNotEmpty()) {
                val barcode = barcodes.first()
                val rawValue = barcode.rawValue
                val format = when (barcode.format) {
                    com.google.mlkit.vision.barcode.common.Barcode.FORMAT_CODE_128 -> "CODE_128"
                    com.google.mlkit.vision.barcode.common.Barcode.FORMAT_UPC_A -> "UPC_A"
                    com.google.mlkit.vision.barcode.common.Barcode.FORMAT_UPC_E -> "UPC_E"
                    com.google.mlkit.vision.barcode.common.Barcode.FORMAT_EAN_13 -> "EAN_13"
                    com.google.mlkit.vision.barcode.common.Barcode.FORMAT_EAN_8 -> "EAN_8"
                    com.google.mlkit.vision.barcode.common.Barcode.FORMAT_CODE_39 -> "CODE_39"
                    com.google.mlkit.vision.barcode.common.Barcode.FORMAT_CODE_93 -> "CODE_93"
                    com.google.mlkit.vision.barcode.common.Barcode.FORMAT_ITF -> "ITF"
                    com.google.mlkit.vision.barcode.common.Barcode.FORMAT_QR_CODE -> "QR_CODE"
                    com.google.mlkit.vision.barcode.common.Barcode.FORMAT_DATA_MATRIX -> "DATA_MATRIX"
                    com.google.mlkit.vision.barcode.common.Barcode.FORMAT_AZTEC -> "AZTEC"
                    com.google.mlkit.vision.barcode.common.Barcode.FORMAT_PDF417 -> "PDF417"
                    else -> "UNKNOWN"
                }
                if (rawValue != null) Pair(rawValue, format) else null
            } else {
                null
            }
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    /**
     * Generates a clean barcode bitmap from raw text.
     */
    fun generateCleanBarcode(
        rawText: String,
        formatName: String? = "CODE_128",
        widthPx: Int = 800,
        heightPx: Int = 300
    ): Bitmap? {
        try {
            val format = when (formatName) {
                "CODE_128" -> BarcodeFormat.CODE_128
                "UPC_A" -> BarcodeFormat.UPC_A
                "UPC_E" -> BarcodeFormat.UPC_E
                "EAN_13" -> BarcodeFormat.EAN_13
                "EAN_8" -> BarcodeFormat.EAN_8
                "CODE_39" -> BarcodeFormat.CODE_39
                "CODE_93" -> BarcodeFormat.CODE_93
                "ITF" -> BarcodeFormat.ITF
                "QR_CODE" -> BarcodeFormat.QR_CODE
                "DATA_MATRIX" -> BarcodeFormat.DATA_MATRIX
                "AZTEC" -> BarcodeFormat.AZTEC
                "PDF417" -> BarcodeFormat.PDF_417
                else -> BarcodeFormat.CODE_128
            }

            val hints = mapOf(
                EncodeHintType.MARGIN to 2
            )

            val bitMatrix = MultiFormatWriter().encode(rawText, format, widthPx, heightPx, hints)
            val pixels = IntArray(widthPx * heightPx)

            for (y in 0 until heightPx) {
                val offset = y * widthPx
                for (x in 0 until widthPx) {
                    pixels[offset + x] = if (bitMatrix.get(x, y)) Color.BLACK else Color.WHITE
                }
            }

            val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
            bitmap.setPixels(pixels, 0, widthPx, 0, 0, widthPx, heightPx)
            return bitmap
        } catch (e: Exception) {
            e.printStackTrace()
            return null
        }
    }
}
