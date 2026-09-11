package com.davidkirsch.snapreturn.data.model

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

/**
 * Data model for country location and language configuration
 * based on lang-country-codes.txt mapping.
 */
@JsonClass(generateAdapter = true)
data class CountryLocationConfig(
    @Json(name = "location_code") val locationCode: Int,
    @Json(name = "location_name") val locationName: String,
    @Json(name = "country_iso_code") val countryIsoCode: String,
    @Json(name = "language_code") val languageCode: String,
    @Json(name = "location_type") val locationType: String = "Country",
    @Json(name = "currency_code") val currencyCode: String = "USD"
)
