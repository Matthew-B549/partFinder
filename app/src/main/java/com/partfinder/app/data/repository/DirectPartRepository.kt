package com.partfinder.app.data.repository

import com.partfinder.app.data.local.ApiCredentialsStore
import com.partfinder.app.data.local.dao.ComponentCacheDao
import com.partfinder.app.data.local.entity.CachedComponentEntity
import com.partfinder.app.data.remote.DirectDigiKeyClient
import com.partfinder.app.data.remote.DirectMouserClient
import com.partfinder.app.data.remote.DirectNormalizer
import com.partfinder.app.domain.model.Component
import com.partfinder.app.domain.model.LifecycleStatus
import com.partfinder.app.domain.model.SearchFilter
import com.partfinder.app.domain.model.SortOption
import com.partfinder.app.domain.repository.PartRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import java.util.concurrent.TimeUnit

/**
 * Calls DigiKey v4 and Mouser APIs directly from the Android device using
 * credentials saved in [ApiCredentialsStore], with Room caching & offline fallback.
 */
class DirectPartRepository(
    private val credentialsStore: ApiCredentialsStore,
    private val digiKeyClient: DirectDigiKeyClient,
    private val mouserClient: DirectMouserClient,
    private val cacheDao: ComponentCacheDao,
    private val cacheTtlMs: Long = TimeUnit.MINUTES.toMillis(30),
) : PartRepository {

    override suspend fun searchParts(filter: SearchFilter): Result<List<Component>> = runCatching {
        val settings = credentialsStore.settings.value
        if (!settings.hasAnyDirectKey) {
            throw IllegalStateException(
                "No API keys configured yet. Open the Settings tab to enter your DigiKey or Mouser API key, or switch to Mock Catalog."
            )
        }

        val query = filter.query.trim()
        if (query.isBlank()) {
            // Return recently cached parts when the search bar is empty
            return@runCatching applyFiltersAndSort(cacheDao.getAll().map { it.toDomain() }, filter)
        }

        val (dkResult, mouserResult) = coroutineScope {
            val dkDeferred = async {
                runCatching { digiKeyClient.search(query, filter.inStockOnly, settings) }
            }
            val mouserDeferred = async {
                runCatching { mouserClient.search(query, filter.inStockOnly, settings) }
            }
            dkDeferred.await() to mouserDeferred.await()
        }

        val dkParts = dkResult.getOrDefault(emptyList())
        val mouserParts = mouserResult.getOrDefault(emptyList())

        // If every configured distributor failed, surface the error (after checking cache)
        val dkFailed = settings.hasDigiKey && dkResult.isFailure
        val mouserFailed = settings.hasMouser && mouserResult.isFailure
        val allConfiguredFailed =
            (!settings.hasDigiKey || dkFailed) && (!settings.hasMouser || mouserFailed)

        if (allConfiguredFailed) {
            val err = dkResult.exceptionOrNull() ?: mouserResult.exceptionOrNull()
            throw err ?: IllegalStateException("Distributor search failed")
        }

        val merged = DirectNormalizer.mergeComponents(dkParts, mouserParts)
        if (merged.isNotEmpty()) {
            val now = System.currentTimeMillis()
            cacheDao.upsertAll(merged.map { CachedComponentEntity.fromDomain(it, now) })
            cacheDao.evictExpiredUnused(now - TimeUnit.DAYS.toMillis(7))
        }

        applyFiltersAndSort(merged, filter)
    }.recoverCatching { err ->
        val cached = if (filter.query.isBlank()) {
            cacheDao.getAll()
        } else {
            cacheDao.search(filter.query.trim())
        }.map { it.toDomain() }
        val filtered = applyFiltersAndSort(cached, filter)
        if (filtered.isNotEmpty()) filtered else throw err
    }

    override suspend fun getPartByMpn(mpn: String): Result<Component?> = runCatching {
        val now = System.currentTimeMillis()
        val cached = cacheDao.getByMpn(mpn)
        if (cached != null && (now - cached.cachedAtEpochMs) < cacheTtlMs) {
            return@runCatching cached.toDomain()
        }

        val settings = credentialsStore.settings.value
        if (!settings.hasAnyDirectKey) {
            return@runCatching cached?.toDomain()
        }

        val (dkResult, mouserResult) = coroutineScope {
            val dkDeferred = async { runCatching { digiKeyClient.getPart(mpn, settings) } }
            val mouserDeferred = async { runCatching { mouserClient.getPart(mpn, settings) } }
            dkDeferred.await() to mouserDeferred.await()
        }

        val merged = DirectNormalizer.mergeComponents(
            listOfNotNull(dkResult.getOrNull()),
            listOfNotNull(mouserResult.getOrNull()),
        )
        val fresh = merged.firstOrNull()
        if (fresh != null) {
            cacheDao.upsert(CachedComponentEntity.fromDomain(fresh, now))
            fresh
        } else {
            cached?.toDomain()
        }
    }

    override suspend fun findReplacements(reference: Component): Result<List<Component>> = runCatching {
        val query = "${reference.category.displayName} ${reference.packageFootprint}".trim()
        val searchResult = searchParts(
            SearchFilter(
                query = query,
                footprints = setOf(reference.packageFootprint),
                inStockOnly = true,
            ),
        ).getOrThrow()

        searchResult
            .filterNot { it.mpn.equals(reference.mpn, ignoreCase = true) }
            .sortedWith(
                compareByDescending<Component> { it.lifecycleStatus == LifecycleStatus.ACTIVE }
                    .thenByDescending { it.isInStock }
                    .thenBy { it.bestUnitPriceFor(10) ?: Double.MAX_VALUE },
            )
    }

    /**
     * Live connection test for the Settings screen.
     */
    suspend fun testConnection(): String = coroutineScope {
        val settings = credentialsStore.settings.value
        if (!settings.hasAnyDirectKey) {
            return@coroutineScope "Enter at least one DigiKey or Mouser credential first."
        }

        val results = mutableListOf<String>()
        if (settings.hasDigiKey) {
            val dk = runCatching {
                digiKeyClient.getAccessToken(settings, forceRefresh = true)
                "DigiKey: Connected"
            }.getOrElse { "DigiKey: ${it.message}" }
            results += dk
        }
        if (settings.hasMouser) {
            val mouser = runCatching {
                val found = mouserClient.search("10k 0603", inStockOnly = false, settings = settings, limit = 1)
                "Mouser: Connected (${found.size} sample hit)"
            }.getOrElse { "Mouser: ${it.message}" }
            results += mouser
        }
        results.joinToString("\n")
    }

    private fun applyFiltersAndSort(parts: List<Component>, filter: SearchFilter): List<Component> {
        val filtered = parts.filter { part ->
            val matchesFootprint = filter.footprints.isEmpty() ||
                filter.footprints.any { it.equals(part.packageFootprint, ignoreCase = true) }
            val matchesCategory = filter.categories.isEmpty() || part.category in filter.categories
            val matchesDist = filter.distributors.isEmpty() ||
                part.offers.any { it.distributor in filter.distributors }
            val matchesLifecycle = filter.lifecycleStatuses.isEmpty() ||
                part.lifecycleStatus in filter.lifecycleStatuses
            val matchesStock = !filter.inStockOnly ||
                if (filter.distributors.isEmpty()) {
                    part.isInStock
                } else {
                    part.offers.any { it.distributor in filter.distributors && it.stockCount > 0 }
                }

            matchesFootprint && matchesCategory && matchesDist && matchesLifecycle && matchesStock
        }

        return when (filter.sortBy) {
            SortOption.RELEVANCE -> filtered.sortedWith(
                compareByDescending<Component> {
                    filter.query.isNotBlank() && it.mpn.equals(filter.query.trim(), ignoreCase = true)
                }.thenByDescending { it.isInStock },
            )
            SortOption.PRICE_LOW_TO_HIGH -> filtered.sortedBy { it.bestUnitPriceFor(1) ?: Double.MAX_VALUE }
            SortOption.STOCK_HIGH_TO_LOW -> filtered.sortedByDescending { it.totalStock }
            SortOption.MPN_ASC -> filtered.sortedBy { it.mpn }
        }
    }
}
