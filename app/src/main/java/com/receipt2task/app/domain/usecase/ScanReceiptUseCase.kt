package com.receipt2task.app.domain.usecase

import android.graphics.Bitmap
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.receipt2task.app.data.local.dao.GeminiReceiptParser
import com.receipt2task.app.data.repository.ReceiptRepository
import com.receipt2task.app.domain.model.Receipt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * ScanReceiptUseCase - Orchestrates the receipt scanning pipeline (WITHOUT saving):
 * 1. Capture image from CameraX
 * 2. Extract text using ML Kit OCR
 * 3. Parse structured data using Gemini AI
 * 4. Return parsed receipt for user selection (does NOT save to database)
 */
class ScanReceiptUseCase(
    private val repository: ReceiptRepository,
    private val geminiParser: GeminiReceiptParser
) {
    private val textRecognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    /**
     * Process receipt image and return parsed data (without saving)
     * @param bitmap Receipt image from camera
     * @return Result<Receipt> with parsed data or error
     */
    suspend fun execute(bitmap: Bitmap): Result<Receipt> = withContext(Dispatchers.Default) {
        try {
            // Step 1: Extract text from image using ML Kit OCR
            val extractedText = extractTextFromImage(bitmap)
            if (extractedText.isEmpty()) {
                return@withContext Result.failure(Exception("No text found in image"))
            }

            // Step 2: Parse structured receipt data using Gemini
            val receipt = geminiParser.parseReceiptText(extractedText)

            // Do NOT save to database here — let user select items first
            Result.success(receipt)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Extract text from image using ML Kit Text Recognition
     * Blocks until recognition completes
     */
    private fun extractTextFromImage(bitmap: Bitmap): String {
        return try {
            val inputImage = InputImage.fromBitmap(bitmap, 0)
            val recognizedText = Tasks.await(textRecognizer.process(inputImage))
            recognizedText.text
        } catch (e: Exception) {
            ""
        }
    }
}
