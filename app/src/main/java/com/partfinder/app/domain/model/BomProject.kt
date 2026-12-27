package com.partfinder.app.domain.model

data class BomProject(
    val id: Long,
    val name: String,
    val notes: String = "",
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
    val items: List<BomLineItem> = emptyList(),
)

data class BomLineItem(
    val id: Long,
    val projectId: Long,
    val component: Component,
    val targetQuantity: Int,
    val designator: String = "",
)

data class CartComparisonSummary(
    val allDigiKey: DistributorCartTotal,
    val allMouser: DistributorCartTotal,
    val splitCart: SplitCartTotal,
)

data class DistributorCartTotal(
    val distributor: Distributor,
    val subtotal: Double,
    val coveredItems: Int,
    val missingItems: Int,
    val insufficientStockItems: Int,
)

data class SplitCartTotal(
    val total: Double,
    val digiKeySubtotal: Double,
    val mouserSubtotal: Double,
    val lineAssignments: List<SplitCartLineAssignment>,
    val missingItems: Int,
)

data class SplitCartLineAssignment(
    val mpn: String,
    val quantity: Int,
    val chosenDistributor: Distributor?,
    val unitPrice: Double?,
    val extendedPrice: Double?,
    val hasSufficientStock: Boolean,
)

/**
 * Pure domain calculator for All-DigiKey, All-Mouser, and Split-Cart totals
 * using exact quantity price breaks, plus CSV export for distributor BOM uploaders.
 */
object BomPricingCalculator {

    fun calculate(items: List<BomLineItem>): CartComparisonSummary {
        val allDigiKey = calculateSingleDistributor(items, Distributor.DIGIKEY)
        val allMouser = calculateSingleDistributor(items, Distributor.MOUSER)
        val splitCart = calculateSplitCart(items)
        return CartComparisonSummary(
            allDigiKey = allDigiKey,
            allMouser = allMouser,
            splitCart = splitCart,
        )
    }

    private fun calculateSingleDistributor(
        items: List<BomLineItem>,
        distributor: Distributor,
    ): DistributorCartTotal {
        var subtotal = 0.0
        var covered = 0
        var missing = 0
        var insufficientStock = 0

        for (item in items) {
            val offer = item.component.offerFor(distributor)
            val extPrice = offer?.extendedPriceFor(item.targetQuantity)
            if (offer == null || extPrice == null) {
                missing++
            } else {
                covered++
                subtotal += extPrice
                if (offer.stockCount < item.targetQuantity) {
                    insufficientStock++
                }
            }
        }

        return DistributorCartTotal(
            distributor = distributor,
            subtotal = subtotal,
            coveredItems = covered,
            missingItems = missing,
            insufficientStockItems = insufficientStock,
        )
    }

    private fun calculateSplitCart(items: List<BomLineItem>): SplitCartTotal {
        var digiKeySubtotal = 0.0
        var mouserSubtotal = 0.0
        var missing = 0
        val assignments = mutableListOf<SplitCartLineAssignment>()

        for (item in items) {
            val inStockBest = item.component.bestOfferFor(item.targetQuantity, requireStock = true)
            val fallbackBest = inStockBest ?: item.component.bestOfferFor(item.targetQuantity, requireStock = false)

            if (fallbackBest == null) {
                missing++
                assignments += SplitCartLineAssignment(
                    mpn = item.component.mpn,
                    quantity = item.targetQuantity,
                    chosenDistributor = null,
                    unitPrice = null,
                    extendedPrice = null,
                    hasSufficientStock = false,
                )
            } else {
                val unit = fallbackBest.unitPriceFor(item.targetQuantity)
                val ext = fallbackBest.extendedPriceFor(item.targetQuantity) ?: 0.0
                when (fallbackBest.distributor) {
                    Distributor.DIGIKEY -> digiKeySubtotal += ext
                    Distributor.MOUSER -> mouserSubtotal += ext
                }
                assignments += SplitCartLineAssignment(
                    mpn = item.component.mpn,
                    quantity = item.targetQuantity,
                    chosenDistributor = fallbackBest.distributor,
                    unitPrice = unit,
                    extendedPrice = ext,
                    hasSufficientStock = fallbackBest.stockCount >= item.targetQuantity,
                )
            }
        }

        return SplitCartTotal(
            total = digiKeySubtotal + mouserSubtotal,
            digiKeySubtotal = digiKeySubtotal,
            mouserSubtotal = mouserSubtotal,
            lineAssignments = assignments,
            missingItems = missing,
        )
    }

    fun toCsv(project: BomProject): String {
        val header = "Designator,MPN,Manufacturer,Package,Quantity,Best Distributor,Distributor PN,Unit Price (USD),Extended Price (USD)"
        val rows = project.items.map { item ->
            val best = item.component.bestOfferFor(item.targetQuantity, requireStock = true)
                ?: item.component.bestOfferFor(item.targetQuantity, requireStock = false)
            val unit = best?.unitPriceFor(item.targetQuantity)?.let { "%.4f".format(it) } ?: ""
            val ext = best?.extendedPriceFor(item.targetQuantity)?.let { "%.2f".format(it) } ?: ""
            listOf(
                item.designator,
                item.component.mpn,
                item.component.manufacturer,
                item.component.packageFootprint,
                item.targetQuantity.toString(),
                best?.distributor?.displayName ?: "Unavailable",
                best?.distributorPartNumber ?: "",
                unit,
                ext,
            ).joinToString(",") { value ->
                if (value.contains(",") || value.contains("\"")) {
                    "\"${value.replace("\"", "\"\"")}\""
                } else {
                    value
                }
            }
        }
        return (listOf(header) + rows).joinToString("\n")
    }
}
