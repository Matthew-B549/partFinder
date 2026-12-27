package com.partfinder.app.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.partfinder.app.domain.model.Component
import com.partfinder.app.domain.model.ComponentCategory
import com.partfinder.app.domain.model.DistributorOffer
import com.partfinder.app.domain.model.LifecycleStatus

/**
 * Local cache of normalized components fetched from the backend proxy.
 * Used both to stay within DigiKey/Mouser API rate limits and to provide
 * offline snapshots for saved BOM items.
 */
@Entity(tableName = "cached_components")
data class CachedComponentEntity(
    @PrimaryKey
    val mpn: String,
    val manufacturer: String,
    val description: String,
    val category: ComponentCategory,
    val packageFootprint: String,
    val lifecycleStatus: LifecycleStatus,
    val imageUrl: String? = null,
    val attributes: Map<String, String>,
    val offers: List<DistributorOffer>,
    val cachedAtEpochMs: Long,
) {
    fun toDomain(): Component = Component(
        mpn = mpn,
        manufacturer = manufacturer,
        description = description,
        category = category,
        packageFootprint = packageFootprint,
        lifecycleStatus = lifecycleStatus,
        imageUrl = imageUrl,
        attributes = attributes,
        offers = offers,
    )

    companion object {
        fun fromDomain(
            component: Component,
            cachedAtEpochMs: Long = System.currentTimeMillis(),
        ): CachedComponentEntity = CachedComponentEntity(
            mpn = component.mpn,
            manufacturer = component.manufacturer,
            description = component.description,
            category = component.category,
            packageFootprint = component.packageFootprint,
            lifecycleStatus = component.lifecycleStatus,
            imageUrl = component.imageUrl,
            attributes = component.attributes,
            offers = component.offers,
            cachedAtEpochMs = cachedAtEpochMs,
        )
    }
}
