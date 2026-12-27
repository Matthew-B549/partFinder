package com.partfinder.app.data.mock

import com.partfinder.app.domain.model.Component
import com.partfinder.app.domain.model.LifecycleStatus
import com.partfinder.app.domain.model.SearchFilter
import com.partfinder.app.domain.model.SortOption
import com.partfinder.app.domain.repository.PartRepository
import kotlinx.coroutines.delay

/**
 * In-memory [PartRepository] backed by [SampleComponents] with full parametric
 * search, chip filtering, sorting, and drop-in replacement ranking.
 * Lets you run and preview the entire UI without API keys or a running backend.
 */
class MockPartRepository(
    private val catalog: List<Component> = SampleComponents.catalog,
    private val simulatedLatencyMs: Long = 180L,
) : PartRepository {

    override suspend fun searchParts(filter: SearchFilter): Result<List<Component>> {
        if (simulatedLatencyMs > 0) delay(simulatedLatencyMs)

        val tokens = filter.query
            .trim()
            .lowercase()
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }

        val filtered = catalog.filter { part ->
            val matchesQuery = tokens.isEmpty() || tokens.all { token ->
                part.mpn.lowercase().contains(token) ||
                    part.manufacturer.lowercase().contains(token) ||
                    part.description.lowercase().contains(token) ||
                    part.packageFootprint.lowercase().contains(token) ||
                    part.category.displayName.lowercase().contains(token) ||
                    part.attributes.entries.any { (k, v) ->
                        k.lowercase().contains(token) || v.lowercase().contains(token)
                    }
            }

            val matchesFootprint = filter.footprints.isEmpty() ||
                filter.footprints.any { it.equals(part.packageFootprint, ignoreCase = true) }

            val matchesCategory = filter.categories.isEmpty() ||
                part.category in filter.categories

            val matchesDistributor = filter.distributors.isEmpty() ||
                part.offers.any { it.distributor in filter.distributors }

            val matchesLifecycle = filter.lifecycleStatuses.isEmpty() ||
                part.lifecycleStatus in filter.lifecycleStatuses

            val matchesStock = !filter.inStockOnly ||
                if (filter.distributors.isEmpty()) {
                    part.isInStock
                } else {
                    part.offers.any { it.distributor in filter.distributors && it.stockCount > 0 }
                }

            matchesQuery &&
                matchesFootprint &&
                matchesCategory &&
                matchesDistributor &&
                matchesLifecycle &&
                matchesStock
        }

        val sorted = when (filter.sortBy) {
            SortOption.RELEVANCE -> filtered.sortedWith(
                compareByDescending<Component> { part ->
                    filter.query.isNotBlank() && part.mpn.equals(filter.query.trim(), ignoreCase = true)
                }.thenByDescending { it.isInStock }
                    .thenBy { it.mpn },
            )

            SortOption.PRICE_LOW_TO_HIGH -> filtered.sortedBy {
                it.bestUnitPriceFor(1) ?: Double.MAX_VALUE
            }

            SortOption.STOCK_HIGH_TO_LOW -> filtered.sortedByDescending { it.totalStock }
            SortOption.MPN_ASC -> filtered.sortedBy { it.mpn }
        }

        return Result.success(sorted)
    }

    override suspend fun getPartByMpn(mpn: String): Result<Component?> {
        if (simulatedLatencyMs > 0) delay(simulatedLatencyMs / 2)
        return Result.success(catalog.firstOrNull { it.mpn.equals(mpn, ignoreCase = true) })
    }

    override suspend fun findReplacements(reference: Component): Result<List<Component>> {
        if (simulatedLatencyMs > 0) delay(simulatedLatencyMs)

        val candidates = catalog
            .filter { candidate ->
                !candidate.mpn.equals(reference.mpn, ignoreCase = true) &&
                    candidate.category == reference.category &&
                    candidate.packageFootprint.equals(reference.packageFootprint, ignoreCase = true)
            }
            .sortedWith(
                compareByDescending<Component> { it.lifecycleStatus == LifecycleStatus.ACTIVE }
                    .thenByDescending { it.isInStock }
                    .thenBy { it.bestUnitPriceFor(10) ?: Double.MAX_VALUE },
            )

        return Result.success(candidates)
    }
}
