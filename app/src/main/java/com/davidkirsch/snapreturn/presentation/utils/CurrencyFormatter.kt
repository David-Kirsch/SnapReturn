package com.davidkirsch.snapreturn.presentation.utils

import com.davidkirsch.snapreturn.data.model.LocationCodeManager
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

object CurrencyFormatter {

    /**
     * Maps currency code to appropriate Locale to ensure correct symbol formatting.
     */
    private fun getLocaleForCurrency(currencyCode: String): Locale {
        return when (currencyCode.uppercase()) {
            "PHP" -> Locale.forLanguageTag("en-PH")
            "USD" -> Locale.US
            "EUR" -> Locale.GERMANY
            "GBP" -> Locale.UK
            "CAD" -> Locale.CANADA
            "AUD" -> Locale.forLanguageTag("en-AU")
            "JPY" -> Locale.JAPAN
            "INR" -> Locale.forLanguageTag("en-IN")
            "BRL" -> Locale.forLanguageTag("pt-BR")
            "MXN" -> Locale.forLanguageTag("es-MX")
            else -> Locale.getDefault()
        }
    }

    private fun getDefaultCurrencyCode(): String {
        return LocationCodeManager.getLocationForIso(LocationCodeManager.getDefaultCountryIso()).currencyCode
    }

    /**
     * Formats an amount with the specified currency code (e.g. "USD", "EUR", "GBP", "CAD", "PHP").
     * Falls back to device location currency code or symbol mapping if currency code is not provided.
     */
    fun format(amount: Double, currencyCode: String? = null): String {
        val code = currencyCode?.takeIf { it.isNotBlank() }?.uppercase() ?: getDefaultCurrencyCode()
        return try {
            val locale = getLocaleForCurrency(code)
            val format = NumberFormat.getCurrencyInstance(locale)
            format.currency = Currency.getInstance(code)
            format.maximumFractionDigits = 2
            format.minimumFractionDigits = 2
            val formatted = format.format(amount)
            if (code == "PHP" && formatted.contains("PHP")) {
                formatted.replace("PHP", "₱").trim()
            } else {
                formatted
            }
        } catch (e: Exception) {
            val symbol = getCurrencySymbol(code)
            "$symbol${String.format(Locale.US, "%,.2f", amount)}"
        }
    }

    /**
     * Returns the currency symbol for a given currency code (e.g. "$", "€", "£", "CA$", "¥", "₱").
     */
    fun getCurrencySymbol(currencyCode: String? = null): String {
        val code = currencyCode?.takeIf { it.isNotBlank() }?.uppercase() ?: getDefaultCurrencyCode()
        return when (code) {
            "PHP" -> "₱"
            "EUR" -> "€"
            "GBP" -> "£"
            "CAD" -> "CA$"
            "AUD" -> "A$"
            "JPY" -> "¥"
            "INR" -> "₹"
            "MXN" -> "MX$"
            "BRL" -> "R$"
            "CHF" -> "CHF "
            "USD" -> "$"
            else -> {
                try {
                    Currency.getInstance(code).getSymbol(getLocaleForCurrency(code))
                } catch (e: Exception) {
                    "$"
                }
            }
        }
    }
}
