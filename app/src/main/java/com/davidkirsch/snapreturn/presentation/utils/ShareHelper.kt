package com.davidkirsch.snapreturn.presentation.utils

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import androidx.core.content.FileProvider
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.davidkirsch.snapreturn.domain.model.ReceiptItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

object ShareHelper {
    /**
     * Shares receipt information and image as proof of purchase for a warranty claim.
     *
     * The receipt image usually isn't a local file by the time this is called: once a
     * scanned receipt is saved, its imageUri is replaced with the Firebase Storage
     * download URL it was uploaded to (see ScanViewModel.confirmItemSelection), so this
     * downloads it (via Coil's shared image cache/loader, the same one used to display
     * it elsewhere in the app) into a local cache file that can be attached to the
     * share intent. Falls back to sharing text-only if no image is available or the
     * download fails.
     */
    suspend fun shareProofOfPurchase(context: Context, item: ReceiptItem) {
        val shareText = """
            Proof of Purchase - Warranty Claim
            Item: ${item.itemName}
            Merchant: ${item.merchantName}
            Purchase Date: ${item.purchaseDate}
            Amount: $${String.format(Locale.US, "%.2f", item.totalPrice)}
            Serial Number: ${item.serialNumber ?: "N/A"}
        """.trimIndent()

        val imageContentUri = item.imageUri?.let { resolveShareableImageUri(context, it) }

        val intent = Intent(Intent.ACTION_SEND).apply {
            type = if (imageContentUri != null) "image/*" else "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Proof of Purchase: ${item.itemName}")
            putExtra(Intent.EXTRA_TEXT, shareText)

            if (imageContentUri != null) {
                putExtra(Intent.EXTRA_STREAM, imageContentUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }

        context.startActivity(Intent.createChooser(intent, "Export Proof of Purchase"))
    }

    /**
     * Resolves [uriString] (a local file:// receipt image, or a remote http(s)/content
     * image such as a Firebase Storage download URL) to a content:// URI this device's
     * FileProvider can grant other apps read access to.
     */
    private suspend fun resolveShareableImageUri(context: Context, uriString: String): Uri? {
        return try {
            val uri = Uri.parse(uriString)
            when (uri.scheme) {
                "file" -> {
                    val file = File(uri.path ?: return null)
                    if (!file.exists()) return null
                    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                }
                else -> downloadToShareableUri(context, uri)
            }
        } catch (e: Exception) {
            android.util.Log.e("ShareHelper", "Failed to resolve shareable image URI", e)
            null
        }
    }

    private suspend fun downloadToShareableUri(context: Context, uri: Uri): Uri? = withContext(Dispatchers.IO) {
        try {
            val request = ImageRequest.Builder(context)
                .data(uri)
                .allowHardware(false) // need a software bitmap to compress/write to disk
                .build()
            val result = context.imageLoader.execute(request)
            val bitmap = ((result as? SuccessResult)?.drawable as? BitmapDrawable)?.bitmap
                ?: return@withContext null

            val sharedDir = File(context.cacheDir, "shared").apply { mkdirs() }
            val file = File(sharedDir, "receipt_share_${System.currentTimeMillis()}.jpg")
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
            }
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        } catch (e: Exception) {
            android.util.Log.e("ShareHelper", "Failed to download receipt image for sharing", e)
            null
        }
    }
}
