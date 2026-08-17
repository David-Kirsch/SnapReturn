package com.davidkirsch.snapreturn.presentation.utils

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.davidkirsch.snapreturn.domain.model.ReceiptItem
import java.io.File
import java.util.Locale

object ShareHelper {
    /**
     * Shares receipt information and image as proof of purchase for a warranty claim.
     */
    fun shareProofOfPurchase(context: Context, item: ReceiptItem) {
        val shareText = """
            Proof of Purchase - Warranty Claim
            Item: ${item.itemName}
            Merchant: ${item.merchantName}
            Purchase Date: ${item.purchaseDate}
            Amount: $${String.format(Locale.US, "%.2f", item.totalPrice)}
            Serial Number: ${item.serialNumber ?: "N/A"}
        """.trimIndent()

        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/*"
            putExtra(Intent.EXTRA_SUBJECT, "Proof of Purchase: ${item.itemName}")
            putExtra(Intent.EXTRA_TEXT, shareText)
            
            item.imageUri?.let { uriString ->
                try {
                    val uri = Uri.parse(uriString)
                    if (uri.scheme == "file") {
                        val file = File(uri.path!!)
                        val contentUri = FileProvider.getUriForFile(
                            context,
                            "${context.packageName}.fileprovider",
                            file
                        )
                        putExtra(Intent.EXTRA_STREAM, contentUri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }
        
        context.startActivity(Intent.createChooser(intent, "Export Proof of Purchase"))
    }
}
