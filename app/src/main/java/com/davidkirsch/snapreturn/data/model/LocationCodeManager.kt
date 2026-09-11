package com.davidkirsch.snapreturn.data.model

import java.util.Locale

object LocationCodeManager {

    val defaultLocation = CountryLocationConfig(
        locationCode = 2840,
        locationName = "United States",
        countryIsoCode = "US",
        languageCode = "en"
    )

    val supportedLocations: List<CountryLocationConfig> = listOf(
        CountryLocationConfig(2032, "Argentina", "AR", "es-419"),
        CountryLocationConfig(2036, "Australia", "AU", "en"),
        CountryLocationConfig(2040, "Austria", "AT", "de"),
        CountryLocationConfig(2056, "Belgium", "BE", "nl"),
        CountryLocationConfig(2076, "Brazil", "BR", "pt-BR"),
        CountryLocationConfig(2124, "Canada", "CA", "en"),
        CountryLocationConfig(2152, "Chile", "CL", "es-419"),
        CountryLocationConfig(2170, "Colombia", "CO", "es-419"),
        CountryLocationConfig(2203, "Czechia", "CZ", "cs"),
        CountryLocationConfig(2208, "Denmark", "DK", "da"),
        CountryLocationConfig(2246, "Finland", "FI", "fi"),
        CountryLocationConfig(2250, "France", "FR", "fr"),
        CountryLocationConfig(2276, "Germany", "DE", "de"),
        CountryLocationConfig(2300, "Greece", "GR", "el"),
        CountryLocationConfig(2348, "Hungary", "HU", "hu"),
        CountryLocationConfig(2356, "India", "IN", "en"),
        CountryLocationConfig(2360, "Indonesia", "ID", "id"),
        CountryLocationConfig(2372, "Ireland", "IE", "en"),
        CountryLocationConfig(2376, "Israel", "IL", "he"),
        CountryLocationConfig(2380, "Italy", "IT", "it"),
        CountryLocationConfig(2392, "Japan", "JP", "ja"),
        CountryLocationConfig(2410, "South Korea", "KR", "ko"),
        CountryLocationConfig(2458, "Malaysia", "MY", "ms"),
        CountryLocationConfig(2484, "Mexico", "MX", "es-419"),
        CountryLocationConfig(2528, "Netherlands", "NL", "nl"),
        CountryLocationConfig(2554, "New Zealand", "NZ", "en"),
        CountryLocationConfig(2578, "Norway", "NO", "no"),
        CountryLocationConfig(2608, "Philippines", "PH", "fil"),
        CountryLocationConfig(2616, "Poland", "PL", "pl"),
        CountryLocationConfig(2620, "Portugal", "PT", "pt-PT"),
        CountryLocationConfig(2642, "Romania", "RO", "ro"),
        CountryLocationConfig(2682, "Saudi Arabia", "SA", "ar"),
        CountryLocationConfig(2702, "Singapore", "SG", "en"),
        CountryLocationConfig(2703, "Slovakia", "SK", "sk"),
        CountryLocationConfig(2704, "Vietnam", "VN", "vi"),
        CountryLocationConfig(2710, "South Africa", "ZA", "en"),
        CountryLocationConfig(2724, "Spain", "ES", "es"),
        CountryLocationConfig(2752, "Sweden", "SE", "sv"),
        CountryLocationConfig(2756, "Switzerland", "CH", "de"),
        CountryLocationConfig(2764, "Thailand", "TH", "th"),
        CountryLocationConfig(2784, "United Arab Emirates", "AE", "ar"),
        CountryLocationConfig(2792, "Turkiye", "TR", "tr"),
        CountryLocationConfig(2804, "Ukraine", "UA", "uk"),
        CountryLocationConfig(2826, "United Kingdom", "GB", "en"),
        CountryLocationConfig(2840, "United States", "US", "en")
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
