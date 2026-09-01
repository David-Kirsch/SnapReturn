package com.davidkirsch.snapreturn.data.local.db

import androidx.room.TypeConverter
import com.davidkirsch.snapreturn.domain.model.CoverageLayer
import com.squareup.moshi.FromJson
import com.squareup.moshi.Moshi
import com.squareup.moshi.ToJson
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.time.LocalDate

import com.davidkirsch.snapreturn.domain.model.PriceDropListingJsonAdapter

class RoomConverters {
    private val moshi = Moshi.Builder()
        .add(LocalDateAdapter())
        .add(PriceDropListingJsonAdapter())
        .add(KotlinJsonAdapterFactory())
        .build()
        
    private val listStringAdapter = moshi.adapter<List<String>>(
        Types.newParameterizedType(List::class.java, String::class.java)
    )
    
    private val listCoverageLayerAdapter = moshi.adapter<List<CoverageLayer>>(
        Types.newParameterizedType(List::class.java, CoverageLayer::class.java)
    )
    
    private val listPriceDropListingAdapter = moshi.adapter<List<com.davidkirsch.snapreturn.domain.model.PriceDropListing>>(
        Types.newParameterizedType(List::class.java, com.davidkirsch.snapreturn.domain.model.PriceDropListing::class.java)
    )

    @TypeConverter
    fun fromStringList(value: List<String>?): String? {
        return listStringAdapter.toJson(value)
    }

    @TypeConverter
    fun toStringList(value: String?): List<String>? {
        return value?.let { listStringAdapter.fromJson(it) }
    }

    @TypeConverter
    fun fromCoverageLayerList(value: List<CoverageLayer>?): String? {
        return listCoverageLayerAdapter.toJson(value)
    }

    @TypeConverter
    fun toCoverageLayerList(value: String?): List<CoverageLayer>? {
        return value?.let { listCoverageLayerAdapter.fromJson(it) }
    }

    @TypeConverter
    fun fromPriceDropListingList(value: List<com.davidkirsch.snapreturn.domain.model.PriceDropListing>?): String? {
        return listPriceDropListingAdapter.toJson(value)
    }

    @TypeConverter
    fun toPriceDropListingList(value: String?): List<com.davidkirsch.snapreturn.domain.model.PriceDropListing>? {
        return value?.let { listPriceDropListingAdapter.fromJson(it) }
    }

    @TypeConverter
    fun fromLocalDate(value: String?): LocalDate? {
        return value?.let { LocalDate.parse(it) }
    }

    @TypeConverter
    fun toLocalDate(value: LocalDate?): String? {
        return value?.toString()
    }
}

class LocalDateAdapter {
    @ToJson
    fun toJson(value: LocalDate): String {
        return value.toString()
    }

    @FromJson
    fun fromJson(value: String): LocalDate {
        return LocalDate.parse(value)
    }
}
