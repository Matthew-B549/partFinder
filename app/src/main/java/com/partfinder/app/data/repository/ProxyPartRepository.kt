package com.partfinder.app.data.repository

import com.partfinder.app.data.local.dao.ComponentCacheDao
import com.partfinder.app.data.local.entity.CachedComponentEntity
import com.partfinder.app.data.remote.PartProxyApi
import com.partfinder.app.data.remote.dto.ReplacementRequestDto
import com.partfinder.app.data.remote.dto.SearchRequestDto
import com.partfinder.app.domain.model.Component
import com.partfinder.app.domain.model.SearchFilter
import com.partfinder.app.domain.repository.PartRepository
import java.util.concurrent.TimeUnit

/**
 * Production [PartRepository] that calls the backend proxy and caches normalized
 * results in Room to reduce DigiKey/Mouser rate-limit usage and support offline access.
 */
class ProxyPartRepository(
    private val api: PartProxyApi,
    private val cacheDao: ComponentCacheDao,
    private val cacheTtlMs: Long = TimeUnit.MINUTES.toMillis(30),
) : PartRepository {

    override suspend fun searchParts(filter: SearchFilter): Result<List<Component>> = runCatching {
        val response = api.searchParts(
            SearchRequestDto(
                query = filter.query,
                footprints = filter.footprints.toList(),
                categories = filter.categories.map { it.name },
                distributors = filter.distributors.map { it.name },
                lifecycleStatuses = filter.lifecycleStatuses.map { it.name },
                inStockOnly = filter.inStockOnly,
            ),
        )
        val now = System.currentTimeMillis()
        cacheDao.upsertAll(response.components.map { CachedComponentEntity.fromDomain(it, now) })
        cacheDao.evictExpiredUnused(now - TimeUnit.DAYS.toMillis(7))
        response.components
    }.recoverCatching { remoteError ->
        // Offline / rate-limit fallback to Room cache when available
        val cached = if (filter.query.isBlank()) {
            cacheDao.getAll()
        } else {
            cacheDao.search(filter.query)
        }.map { it.toDomain() }

        if (cached.isNotEmpty()) cached else throw remoteError
    }

    override suspend fun getPartByMpn(mpn: String): Result<Component?> = runCatching {
        val now = System.currentTimeMillis()
        val cached = cacheDao.getByMpn(mpn)
        if (cached != null && (now - cached.cachedAtEpochMs) < cacheTtlMs) {
            return@runCatching cached.toDomain()
        }

        val fresh = api.getPartByMpn(mpn)
        cacheDao.upsert(CachedComponentEntity.fromDomain(fresh, now))
        fresh
    }.recoverCatching { remoteError ->
        cacheDao.getByMpn(mpn)?.toDomain() ?: throw remoteError
    }

    override suspend fun findReplacements(reference: Component): Result<List<Component>> = runCatching {
        val response = api.findReplacements(
            ReplacementRequestDto(
                referenceMpn = reference.mpn,
                category = reference.category.name,
                packageFootprint = reference.packageFootprint,
                attributes = reference.attributes,
            ),
        )
        val now = System.currentTimeMillis()
        cacheDao.upsertAll(response.components.map { CachedComponentEntity.fromDomain(it, now) })
        response.components
    }
}
