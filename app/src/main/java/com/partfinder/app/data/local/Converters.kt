package com.partfinder.app.data.local

import androidx.room.TypeConverter
import com.partfinder.app.domain.model.ComponentCategory
import com.partfinder.app.domain.model.DistributorOffer
import com.partfinder.app.domain.model.LifecycleStatus
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class Converters {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @TypeConverter
    fun fromAttributesMap(value: Map<String, String>): String = json.encodeToString(value)

    @TypeConverter
    fun toAttributesMap(value: String): Map<String, String> =
        if (value.isBlank()) emptyMap() else json.decodeFromString(value)

    @TypeConverter
    fun fromOffersList(value: List<DistributorOffer>): String = json.encodeToString(value)

    @TypeConverter
    fun toOffersList(value: String): List<DistributorOffer> =
        if (value.isBlank()) emptyList() else json.decodeFromString(value)

    @TypeConverter
    fun fromCategory(value: ComponentCategory): String = value.name

    @TypeConverter
    fun toCategory(value: String): ComponentCategory =
        runCatching { ComponentCategory.valueOf(value) }.getOrDefault(ComponentCategory.OTHER)

    @TypeConverter
    fun fromLifecycle(value: LifecycleStatus): String = value.name

    @TypeConverter
    fun toLifecycle(value: String): LifecycleStatus =
        runCatching { LifecycleStatus.valueOf(value) }.getOrDefault(LifecycleStatus.UNKNOWN)
}
