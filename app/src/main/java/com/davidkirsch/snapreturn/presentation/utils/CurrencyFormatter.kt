package com.davidkirsch.snapreturn.presentation.utils

import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

object CurrencyFormatter {

    /**
     * Formats an amount with the specified currency code (e.g. "USD", "EUR", "GBP", "CAD").
     * Falls back to user's system locale or symbol mapping if Currency instance fails.
     */
    fun format(amount: Double, currencyCode: String? = "USD"): String {
        val code = currencyCode?.takeIf { it.isNotBlank() }?.uppercase() ?: "USD"
        return try {
            val format = NumberFormat.getCurrencyInstance(Locale.getDefault())
            format.currency = Currency.getInstance(code)
            format.maximumFractionDigits = 2
            format.minimumFractionDigits = 2
            format.format(amount)
        } catch (e: Exception) {
            val symbol = getCurrencySymbol(code)
            "$symbol${String.format(Locale.getDefault(), "%.2f", amount)}"
        }
    }

    /**
     * Returns the currency symbol for a given currency code (e.g. "$", "€", "£", "CA$", "¥").
     */
    fun getCurrencySymbol(currencyCode: String? = "USD"): String {
        val code = currencyCode?.takeIf { it.isNotBlank() }?.uppercase() ?: "USD"
        return try {
            Currency.getInstance(code).symbol
        } catch (e: Exception) {
            when (code) {
                "EUR" -> "€"
                "GBP" -> "£"
                "CAD" -> "CA$"
                "AUD" -> "A$"
                "JPY" -> "¥"
                "INR" -> "₹"
                "MXN" -> "MX$"
                "BRL" -> "R$"
                "PHP" -> "₱"
                "CHF" -> "CHF "
                else -> "$"
            }
        }
    }
}
