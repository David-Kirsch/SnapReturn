package com.davidkirsch.snapreturn.data.model

import java.util.Locale

object LocationCodeManager {

    val defaultLocation = CountryLocationConfig(
        locationCode = 2840,
        locationName = "United States",
        countryIsoCode = "US",
        languageCode = "en",
        currencyCode = "USD"
    )

    val supportedLocations: List<CountryLocationConfig> = listOf(
        CountryLocationConfig(2032, "Argentina", "AR", "es-419", currencyCode = "ARS"),
        CountryLocationConfig(2036, "Australia", "AU", "en", currencyCode = "AUD"),
        CountryLocationConfig(2040, "Austria", "AT", "de", currencyCode = "EUR"),
        CountryLocationConfig(2056, "Belgium", "BE", "nl", currencyCode = "EUR"),
        CountryLocationConfig(2076, "Brazil", "BR", "pt-BR", currencyCode = "BRL"),
        CountryLocationConfig(2124, "Canada", "CA", "en", currencyCode = "CAD"),
        CountryLocationConfig(2152, "Chile", "CL", "es-419", currencyCode = "CLP"),
        CountryLocationConfig(2170, "Colombia", "CO", "es-419", currencyCode = "COP"),
        CountryLocationConfig(2203, "Czechia", "CZ", "cs", currencyCode = "CZK"),
        CountryLocationConfig(2208, "Denmark", "DK", "da", currencyCode = "DKK"),
        CountryLocationConfig(2246, "Finland", "FI", "fi", currencyCode = "EUR"),
        CountryLocationConfig(2250, "France", "FR", "fr", currencyCode = "EUR"),
        CountryLocationConfig(2276, "Germany", "DE", "de", currencyCode = "EUR"),
        CountryLocationConfig(2300, "Greece", "GR", "el", currencyCode = "EUR"),
        CountryLocationConfig(2348, "Hungary", "HU", "hu", currencyCode = "HUF"),
        CountryLocationConfig(2356, "India", "IN", "en", currencyCode = "INR"),
        CountryLocationConfig(2360, "Indonesia", "ID", "id", currencyCode = "IDR"),
        CountryLocationConfig(2372, "Ireland", "IE", "en", currencyCode = "EUR"),
        CountryLocationConfig(2376, "Israel", "IL", "he", currencyCode = "ILS"),
        CountryLocationConfig(2380, "Italy", "IT", "it", currencyCode = "EUR"),
        CountryLocationConfig(2392, "Japan", "JP", "ja", currencyCode = "JPY"),
        CountryLocationConfig(2410, "South Korea", "KR", "ko", currencyCode = "KRW"),
        CountryLocationConfig(2458, "Malaysia", "MY", "ms", currencyCode = "MYR"),
        CountryLocationConfig(2484, "Mexico", "MX", "es-419", currencyCode = "MXN"),
        CountryLocationConfig(2528, "Netherlands", "NL", "nl", currencyCode = "EUR"),
        CountryLocationConfig(2554, "New Zealand", "NZ", "en", currencyCode = "NZD"),
        CountryLocationConfig(2578, "Norway", "NO", "no", currencyCode = "NOK"),
        CountryLocationConfig(2608, "Philippines", "PH", "fil", currencyCode = "PHP"),
        CountryLocationConfig(2616, "Poland", "PL", "pl", currencyCode = "PLN"),
        CountryLocationConfig(2620, "Portugal", "PT", "pt-PT", currencyCode = "EUR"),
        CountryLocationConfig(2642, "Romania", "RO", "ro", currencyCode = "RON"),
        CountryLocationConfig(2682, "Saudi Arabia", "SA", "ar", currencyCode = "SAR"),
        CountryLocationConfig(2702, "Singapore", "SG", "en", currencyCode = "SGD"),
        CountryLocationConfig(2703, "Slovakia", "SK", "sk", currencyCode = "EUR"),
        CountryLocationConfig(2704, "Vietnam", "VN", "vi", currencyCode = "VND"),
        CountryLocationConfig(2710, "South Africa", "ZA", "en", currencyCode = "ZAR"),
        CountryLocationConfig(2724, "Spain", "ES", "es", currencyCode = "EUR"),
        CountryLocationConfig(2752, "Sweden", "SE", "sv", currencyCode = "SEK"),
        CountryLocationConfig(2756, "Switzerland", "CH", "de", currencyCode = "CHF"),
        CountryLocationConfig(2764, "Thailand", "TH", "th", currencyCode = "THB"),
        CountryLocationConfig(2784, "United Arab Emirates", "AE", "ar", currencyCode = "AED"),
        CountryLocationConfig(2792, "Turkiye", "TR", "tr", currencyCode = "TRY"),
        CountryLocationConfig(2804, "Ukraine", "UA", "uk", currencyCode = "UAH"),
        CountryLocationConfig(2826, "United Kingdom", "GB", "en", currencyCode = "GBP"),
        CountryLocationConfig(2840, "United States", "US", "en", currencyCode = "USD")
    )

    private val isoMap = supportedLocations.associateBy { it.countryIsoCode.uppercase() }
    private val locationCodeMap = supportedLocations.associateBy { it.locationCode }

    /**
     * Get system's default ISO country code (e.g. "US", "CA", "GB")
     */
    fun getDefaultCountryIso(): String {
        return try {
            Locale.getDefault().country.uppercase().ifEmpty { "US" }
        } catch (_: Exception) {
            "US"
        }
    }

    /**
     * Resolves LocationConfig for a given ISO country code, or falls back to US default.
     */
    fun getLocationForIso(isoCode: String?): CountryLocationConfig {
        if (isoCode.isNullOrBlank()) return defaultLocation
        return isoMap[isoCode.uppercase()] ?: defaultLocation
    }

    /**
     * Resolves LocationConfig for a numeric locationCode, or falls back to US default.
     */
    fun getLocationByCode(code: Int): CountryLocationConfig {
        return locationCodeMap[code] ?: defaultLocation
    }
}
