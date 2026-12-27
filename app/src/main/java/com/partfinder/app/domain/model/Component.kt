package com.partfinder.app.domain.model

import kotlinx.serialization.Serializable

/**
 * Unified, distributor-agnostic electronic component model that normalizes
 * responses from both DigiKey Product Information v4 and Mouser Search APIs.
 */
@Serializable
data class Component(
    val mpn: String,
    val manufacturer: String,
    val description: String,
    val category: ComponentCategory = ComponentCategory.OTHER,
    val packageFootprint: String,
    val lifecycleStatus: LifecycleStatus = LifecycleStatus.ACTIVE,
    val imageUrl: String? = null,
    val attributes: Map<String, String> = emptyMap(),
    val offers: List<DistributorOffer> = emptyList(),
) {
    val totalStock: Int
        get() = offers.sumOf { it.stockCount }

    val isInStock: Boolean
        get() = offers.any { it.stockCount > 0 }

    val primaryDatasheetUrl: String?
        get() = offers.firstNotNullOfOrNull { it.datasheetUrl?.takeIf(String::isNotBlank) }

    fun offerFor(distributor: Distributor): DistributorOffer? =
        offers.firstOrNull { it.distributor == distributor }

    fun bestOfferFor(quantity: Int, requireStock: Boolean = true): DistributorOffer? {
        val candidates = if (requireStock) {
            offers.filter { it.stockCount >= quantity && it.unitPriceFor(quantity) != null }
        } else {
            offers.filter { it.unitPriceFor(quantity) != null }
        }
        return candidates.minByOrNull { it.unitPriceFor(quantity) ?: Double.MAX_VALUE }
    }

    fun bestUnitPriceFor(quantity: Int = 1): Double? =
        offers.mapNotNull { it.unitPriceFor(quantity) }.minOrNull()
}

@Serializable
data class DistributorOffer(
    val distributor: Distributor,
    val distributorPartNumber: String,
    val stockCount: Int,
    val priceBreaks: List<PriceBreak>,
    val productUrl: String,
    val datasheetUrl: String? = null,
    val minimumOrderQuantity: Int = 1,
) {
    /**
     * Returns the applicable unit price for [quantity] based on the highest
     * qualifying price break tier. Falls back to the lowest tier if [quantity]
     * is smaller than the minimum tier.
     */
    fun unitPriceFor(quantity: Int): Double? {
        if (priceBreaks.isEmpty()) return null
        val effectiveQty = quantity.coerceAtLeast(minimumOrderQuantity)
        val sorted = priceBreaks.sortedBy { it.minQuantity }
        return sorted.lastOrNull { it.minQuantity <= effectiveQty }?.unitPrice
            ?: sorted.firstOrNull()?.unitPrice
    }

    fun extendedPriceFor(quantity: Int): Double? {
        val unit = unitPriceFor(quantity) ?: return null
        return unit * quantity
    }
}

@Serializable
data class PriceBreak(
    val minQuantity: Int,
    val unitPrice: Double,
    val currency: String = "USD",
)

@Serializable
enum class Distributor(val displayName: String) {
    DIGIKEY("DigiKey"),
    MOUSER("Mouser"),
}

@Serializable
enum class LifecycleStatus(val displayName: String) {
    ACTIVE("Active"),
    NRND("NRND"),
    OBSOLETE("Obsolete"),
    PRELIMINARY("Preliminary"),
    UNKNOWN("Unknown"),
}

@Serializable
enum class ComponentCategory(val displayName: String) {
    RESISTOR("Resistors"),
    CAPACITOR("Capacitors"),
    OP_AMP("Op-Amps"),
    MOSFET("MOSFETs"),
    VOLTAGE_REGULATOR("Voltage Regulators"),
    MICROCONTROLLER("Microcontrollers"),
    OTHER("Other"),
}
