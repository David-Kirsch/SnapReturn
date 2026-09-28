package com.davidkirsch.snapreturn.presentation.utils

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.davidkirsch.snapreturn.domain.model.ReceiptItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Builds an itemized PDF of every item the user has ever tracked (purchase
 * date, item, merchant, category, price, return status) and hands it off to
 * the share sheet, for the Insights screen's "Export Full History" button.
 *
 * Built on Android's built-in android.graphics.pdf.PdfDocument rather than a
 * third-party PDF library -- this app has no PDF dependency yet, and a plain
 * itemized table doesn't need one.
 */
object InsightsPdfExporter {

    // Mirrors the same helper in InsightsScreen.kt: for a returned item, `category`
    // is overwritten to the literal "Returned Items" marker at return time, so this
    // substitutes back the real pre-return category for display in the exported PDF.
    private fun ReceiptItem.displayCategory(): String {
        return if (category == "Returned Items") {
            originalCategory?.takeIf { it.isNotBlank() && it != "Returned Items" } ?: "Other"
        } else {
            category.ifBlank { "Other" }
        }
    }


    private const val PAGE_WIDTH = 595 // A4 @ 72dpi, points
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 36f
    private const val ROW_HEIGHT = 22f
    private const val HEADER_HEIGHT = 90f

    private val dateFormatter = DateTimeFormatter.ofPattern("MMM d, yyyy")

    private data class Columns(val date: Float, val item: Float, val merchant: Float, val category: Float, val price: Float, val status: Float)

    private fun columns(): Columns {
        val usableWidth = PAGE_WIDTH - 2 * MARGIN
        val date = MARGIN
        val item = date + usableWidth * 0.14f
        val merchant = item + usableWidth * 0.30f
        val category = merchant + usableWidth * 0.20f
        val price = category + usableWidth * 0.16f
        val status = price + usableWidth * 0.10f
        return Columns(date, item, merchant, category, price, status)
    }

    /**
     * Generates the PDF (off the main thread) and opens the system share
     * sheet for it. Safe to call from a Compose click handler's coroutine
     * scope -- the share-sheet Intent is launched back on the calling
     * dispatcher, same pattern as ShareHelper.shareProofOfPurchase.
     */
    suspend fun exportAndShare(context: Context, items: List<ReceiptItem>) {
        val file = withContext(Dispatchers.IO) { generatePdf(context, items) }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "SnapReturn Purchase History")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Export Purchase History"))
    }

    private fun generatePdf(context: Context, items: List<ReceiptItem>): File {
        val sorted = items.sortedByDescending { it.purchaseDate }
        val document = PdfDocument()
        val cols = columns()

        val titlePaint = Paint().apply { color = Color.BLACK; textSize = 18f; typeface = Typeface.DEFAULT_BOLD; isAntiAlias = true }
        val subtitlePaint = Paint().apply { color = Color.DKGRAY; textSize = 10f; isAntiAlias = true }
        val headerPaint = Paint().apply { color = Color.WHITE; textSize = 9f; typeface = Typeface.DEFAULT_BOLD; isAntiAlias = true }
        val headerBgPaint = Paint().apply { color = Color.rgb(0x15, 0x4E, 0x56) } // DarkTeal
        val rowPaint = Paint().apply { color = Color.BLACK; textSize = 9f; isAntiAlias = true }
        val rowAltBgPaint = Paint().apply { color = Color.rgb(0xF6, 0xF8, 0xF7) } // LightCanvas
        val linePaint = Paint().apply { color = Color.rgb(0xE0, 0xE0, 0xE0); strokeWidth = 0.5f }
        val footerPaint = Paint().apply { color = Color.DKGRAY; textSize = 8f; isAntiAlias = true }

        var pageNumber = 0
        var page = document.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, ++pageNumber).create())
        var canvas = page.canvas
        var y = drawPageHeader(canvas, cols, titlePaint, subtitlePaint, headerPaint, headerBgPaint, items.size, pageNumber == 1)

        val bottomLimit = PAGE_HEIGHT - MARGIN - 20f
        sorted.forEachIndexed { index, item ->
            if (y + ROW_HEIGHT > bottomLimit) {
                drawFooter(canvas, footerPaint, pageNumber)
                document.finishPage(page)
                page = document.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, ++pageNumber).create())
                canvas = page.canvas
                y = drawPageHeader(canvas, cols, titlePaint, subtitlePaint, headerPaint, headerBgPaint, items.size, false)
            }

            if (index % 2 == 1) {
                canvas.drawRect(MARGIN, y - ROW_HEIGHT + 6f, PAGE_WIDTH - MARGIN, y + 6f, rowAltBgPaint)
            }

            val status = when {
                item.isReturned -> "Returned"
                item.returnDeadlineDate != null && item.returnDeadlineDate!!.isBefore(java.time.LocalDate.now()) -> "Expired"
                else -> "Active"
            }

            canvas.drawText(item.purchaseDate.format(dateFormatter), cols.date, y, rowPaint)
            canvas.drawText(truncate(item.itemName, 30), cols.item, y, rowPaint)
            canvas.drawText(truncate(item.merchantName, 20), cols.merchant, y, rowPaint)
            canvas.drawText(truncate(item.displayCategory(), 14), cols.category, y, rowPaint)
            canvas.drawText(formatPrice(item.totalPrice, item.currency), cols.price, y, rowPaint)
            canvas.drawText(status, cols.status, y, rowPaint)
            canvas.drawLine(MARGIN, y + 6f, PAGE_WIDTH - MARGIN, y + 6f, linePaint)

            y += ROW_HEIGHT
        }

        drawFooter(canvas, footerPaint, pageNumber)
        document.finishPage(page)

        val outputDir = File(context.cacheDir, "shared_pdfs").apply { mkdirs() }
        val outputFile = File(outputDir, "snapreturn_history_${System.currentTimeMillis()}.pdf")
        FileOutputStream(outputFile).use { document.writeTo(it) }
        document.close()
        return outputFile
    }

    private fun drawPageHeader(
        canvas: Canvas,
        cols: Columns,
        titlePaint: Paint,
        subtitlePaint: Paint,
        headerPaint: Paint,
        headerBgPaint: Paint,
        totalItems: Int,
        isFirstPage: Boolean
    ): Float {
        var y = MARGIN + 16f
        if (isFirstPage) {
            canvas.drawText("SnapReturn Purchase History", MARGIN, y, titlePaint)
            y += 16f
            val generatedOn = java.time.LocalDate.now().format(dateFormatter)
            canvas.drawText("$totalItems item${if (totalItems == 1) "" else "s"} tracked · generated $generatedOn", MARGIN, y, subtitlePaint)
            y += 18f
        } else {
            y = MARGIN
        }

        canvas.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + 18f, headerBgPaint)
        val labelY = y + 13f
        canvas.drawText("DATE", cols.date + 4f, labelY, headerPaint)
        canvas.drawText("ITEM", cols.item + 4f, labelY, headerPaint)
        canvas.drawText("MERCHANT", cols.merchant + 4f, labelY, headerPaint)
        canvas.drawText("CATEGORY", cols.category + 4f, labelY, headerPaint)
        canvas.drawText("PRICE", cols.price + 4f, labelY, headerPaint)
        canvas.drawText("STATUS", cols.status + 4f, labelY, headerPaint)

        return y + 18f + ROW_HEIGHT
    }

    private fun drawFooter(canvas: Canvas, footerPaint: Paint, pageNumber: Int) {
        canvas.drawText("Page $pageNumber", (PAGE_WIDTH - MARGIN - 40f), (PAGE_HEIGHT - MARGIN + 10f), footerPaint)
    }

    private fun truncate(text: String, maxChars: Int): String =
        if (text.length <= maxChars) text else text.take(maxChars - 1) + "…"

    private fun formatPrice(amount: Double, currencyCode: String): String =
        CurrencyFormatter.format(amount, currencyCode)
}
