package com.davidkirsch.snapreturn.presentation.ui.components

import android.content.Context
import android.util.Log
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.davidkirsch.snapreturn.domain.model.ReceiptItem
import com.davidkirsch.snapreturn.presentation.utils.CurrencyFormatter
import com.davidkirsch.snapreturn.ui.theme.AppTextStyles
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import org.json.JSONObject

/** Item states (set server-side after a scan) that need the product-match card. */
private val MATCH_CARD_STATUSES = setOf("matching", "needs_confirmation", "not_found")

/** Whether [item] should show the product-match card: no product yet and matching in play. */
fun ReceiptItem.needsProductMatchCard(): Boolean =
    productId.isNullOrBlank() && matchStatus in MATCH_CARD_STATUSES

/**
 * The server's suggestion for an item (ReceiptItem.pendingMatchJson). [productId] is null
 * when nothing was found; [query] is the identified product name, used to prefill a search.
 */
data class PendingProductMatch(
    val productId: String?,
    val title: String?,
    val imageUrl: String?,
    val price: Double?,
    val query: String?
) {
    companion object {
        fun parse(json: String?): PendingProductMatch? {
            if (json.isNullOrBlank()) return null
            return try {
                val o = JSONObject(json)
                fun str(key: String) = o.optString(key, "").takeIf { it.isNotBlank() && it != "null" }
                PendingProductMatch(
                    productId = str("productId"),
                    title = str("title"),
                    imageUrl = str("imageUrl"),
                    price = o.optDouble("price").takeIf { !it.isNaN() && it > 0 },
                    query = str("query")
                )
            } catch (e: Exception) {
                Log.w("ProductMatchCard", "Bad pendingMatchJson", e)
                null
            }
        }
    }
}

/**
 * Shown on an item right after a scan while price tracking works out which product it is:
 *  - "matching": finding it at the store (no action needed).
 *  - "needs_confirmation": "Is this your item?" with the suggested product -- Yes starts
 *    tracking it; Not it opens the search; or scan the product's barcode.
 *  - "not_found": couldn't find it at the store -- search, or scan the barcode.
 */
@Composable
fun ProductMatchCard(
    item: ReceiptItem,
    isBusy: Boolean,
    onConfirm: (PendingProductMatch) -> Unit,
    onSearch: (prefill: String) -> Unit,
    onScanBarcode: () -> Unit,
    modifier: Modifier = Modifier,
    // True when the user hasn't set a ZIP code: the "not found" state then suggests adding one.
    showZipTip: Boolean = false,
    // Opens the "Use a product link" dialog (paste the item's link from the store's site/app).
    onUseLink: () -> Unit = {}
) {
    val match = remember(item.pendingMatchJson) { PendingProductMatch.parse(item.pendingMatchJson) }
    val store = item.merchantName.ifBlank { "the store" }
    val prefill = match?.query ?: item.itemName

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.06f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when {
                item.matchStatus == "matching" -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text("Finding this item at $store…", style = AppTextStyles.TitleLabel,
                                color = MaterialTheme.colorScheme.onSurface)
                            Text("Price tracking starts once we've matched it. This takes about a couple minutes.",
                                style = AppTextStyles.Caption, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }

                item.matchStatus == "needs_confirmation" && match?.productId != null -> {
                    Text("Is this your item?", style = AppTextStyles.ScreenHeader,
                        color = MaterialTheme.colorScheme.onSurface)
                    Text("We'll track this product's price at $store. Make sure it's what you bought.",
                        style = AppTextStyles.Caption, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (match.imageUrl != null) {
                            AsyncImage(
                                model = match.imageUrl,
                                contentDescription = null,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(RoundedCornerShape(10.dp))
                            )
                            Spacer(Modifier.width(12.dp))
                        }
                        Column(Modifier.weight(1f)) {
                            Text(match.title ?: prefill, style = AppTextStyles.TitleLabel,
                                color = MaterialTheme.colorScheme.onSurface, maxLines = 3,
                                overflow = TextOverflow.Ellipsis)
                            if (match.price != null) {
                                Text("${CurrencyFormatter.format(match.price, item.currency)} at $store",
                                    style = AppTextStyles.Caption,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { onSearch(prefill) },
                            enabled = !isBusy,
                            modifier = Modifier.weight(1f).height(44.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) { Text("Not it", fontWeight = FontWeight.Bold) }
                        Button(
                            onClick = { onConfirm(match) },
                            enabled = !isBusy,
                            modifier = Modifier.weight(1f).height(44.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) { Text("Yes, track it", fontWeight = FontWeight.Bold) }
                    }
                    if (showZipTip) ZipCodeTip(notRightOne = true)
                    ScanBarcodeLink(enabled = !isBusy, onClick = onScanBarcode)
                    UseLinkButton(enabled = !isBusy, onClick = onUseLink)
                }

                else -> { // not_found (or a suggestion we couldn't read)
                    Text("We couldn't find this item at $store", style = AppTextStyles.ScreenHeader,
                        color = MaterialTheme.colorScheme.onSurface)
                    Text("Receipts often abbreviate names. Search for it, or scan the barcode on the " +
                        "product or its box, and we'll start tracking its price.",
                        style = AppTextStyles.Caption, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (showZipTip) ZipCodeTip()
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { onSearch(prefill) },
                            enabled = !isBusy,
                            modifier = Modifier.weight(1f).height(44.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Search, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Search", fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = onScanBarcode,
                            enabled = !isBusy,
                            modifier = Modifier.weight(1f).height(44.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.QrCodeScanner, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Scan barcode", fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                    UseLinkButton(enabled = !isBusy, onClick = onUseLink)
                }
            }
        }
    }
}

/**
 * Suggests adding a ZIP code (Settings → Shopping Region & Currency) so price tracking
 * searches stores near the user. Callers show it only while no ZIP is saved.
 */
@Composable
fun ZipCodeTip(notRightOne: Boolean = false, modifier: Modifier = Modifier) {
    Text(
        text = (if (notRightOne) "Not the right one? " else "Tip: ") +
            "Add your ZIP code in Settings → Shopping Region & Currency so we can check " +
            "stores near you. Some stores only show prices for a specific area.",
        style = AppTextStyles.Caption,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier
    )
}

@Composable
private fun UseLinkButton(enabled: Boolean, onClick: () -> Unit) {
    androidx.compose.material3.TextButton(onClick = onClick, enabled = enabled,
        modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Default.Link, null, Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text("Use a link to the product instead", style = AppTextStyles.Caption,
            fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ScanBarcodeLink(enabled: Boolean, onClick: () -> Unit) {
    androidx.compose.material3.TextButton(onClick = onClick, enabled = enabled,
        modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Default.QrCodeScanner, null, Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text("Scan the product's barcode instead", style = AppTextStyles.Caption,
            fontWeight = FontWeight.Bold)
    }
}

/**
 * Opens Google's code scanner (no camera permission needed -- Play services shows its own
 * camera UI) for a product barcode: UPC-A/E or EAN-13/8, the codes printed on retail
 * packaging. [onResult] gets the digits; cancelling calls nothing.
 */
fun launchProductBarcodeScan(
    context: Context,
    onResult: (String) -> Unit,
    onError: (Exception) -> Unit
) {
    val options = GmsBarcodeScannerOptions.Builder()
        .setBarcodeFormats(
            Barcode.FORMAT_UPC_A,
            Barcode.FORMAT_UPC_E,
            Barcode.FORMAT_EAN_13,
            Barcode.FORMAT_EAN_8
        )
        .build()
    GmsBarcodeScanning.getClient(context, options)
        .startScan()
        .addOnSuccessListener { barcode ->
            val digits = barcode.rawValue?.filter { it.isDigit() }.orEmpty()
            if (digits.length in 8..14) onResult(digits)
            else onError(IllegalArgumentException("Not a product barcode: ${barcode.rawValue}"))
        }
        .addOnFailureListener { e -> onError(e) }
}
