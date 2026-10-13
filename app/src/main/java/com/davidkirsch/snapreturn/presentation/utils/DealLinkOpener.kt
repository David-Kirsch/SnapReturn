package com.davidkirsch.snapreturn.presentation.utils

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import android.widget.Toast
import androidx.browser.customtabs.CustomTabColorSchemeParams
import androidx.browser.customtabs.CustomTabsIntent

/**
 * Opens a "View Deal" link from a price-drop or wishlist listing.
 *
 * Listing URLs come straight from DataForSEO and aren't always clean: some are
 * empty, some have no scheme ("www.bestbuy.com/..."), some are protocol-relative
 * ("//www...") or Google-relative ("/url?q=..."). Any of those made the old
 * call sites fail silently. This normalizes the URL, tries a Custom Tab, then a
 * plain browser intent, and if there's still nothing to open, falls back to a
 * Google Shopping search for the product so the button always does something.
 */
object DealLinkOpener {
    private const val TAG = "DealLinkOpener"

    fun open(context: Context, rawUrl: String?, fallbackQuery: String, toolbarColor: Int? = null) {
        val url = normalize(rawUrl)
        Log.i(TAG, "View Deal: raw='$rawUrl' normalized='$url' fallback='$fallbackQuery'")
        val target = url ?: shoppingSearchUrl(fallbackQuery)
        if (target == null) {
            Toast.makeText(context, "No link available for this deal", Toast.LENGTH_SHORT).show()
            return
        }
        if (url == null) {
            Toast.makeText(context, "Opening a search for this item", Toast.LENGTH_SHORT).show()
        }
        if (launch(context, target, toolbarColor)) return
        // The stored link couldn't be opened at all; try the search instead.
        val search = shoppingSearchUrl(fallbackQuery)
        if (search != null && search != target && launch(context, search, toolbarColor)) return
        Toast.makeText(context, "Could not open link", Toast.LENGTH_SHORT).show()
    }

    private fun launch(context: Context, url: String, toolbarColor: Int?): Boolean {
        val uri = Uri.parse(url)
        try {
            val builder = CustomTabsIntent.Builder().setShowTitle(true)
            if (toolbarColor != null) {
                builder.setDefaultColorSchemeParams(
                    CustomTabColorSchemeParams.Builder().setToolbarColor(toolbarColor).build()
                )
            }
            val intent = builder.build()
            if (context !is android.app.Activity) intent.intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            intent.launchUrl(context, uri)
            return true
        } catch (e: Exception) {
            Log.w(TAG, "Custom Tab failed for $url, trying a plain browser intent", e)
        }
        return try {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, uri).addCategory(Intent.CATEGORY_BROWSABLE)
                    .apply { if (context !is android.app.Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            )
            true
        } catch (e: ActivityNotFoundException) {
            Log.e(TAG, "No app can open $url", e)
            false
        } catch (e: Exception) {
            Log.e(TAG, "Failed to open $url", e)
            false
        }
    }

    /** Returns an absolute http(s) URL, or null if there's nothing usable. */
    fun normalize(raw: String?): String? {
        val s = raw?.trim().orEmpty()
        if (s.isEmpty() || s.equals("null", ignoreCase = true)) return null
        val lower = s.lowercase()
        return when {
            lower.startsWith("https://") || lower.startsWith("http://") -> s
            s.startsWith("//") -> "https:$s"
            s.startsWith("/") -> "https://www.google.com$s"
            !s.contains(' ') && s.contains('.') -> "https://$s"
            else -> null
        }
    }

    private fun shoppingSearchUrl(query: String): String? {
        val q = query.trim()
        if (q.isEmpty()) return null
        return "https://www.google.com/search?tbm=shop&q=" + Uri.encode(q)
    }
}
