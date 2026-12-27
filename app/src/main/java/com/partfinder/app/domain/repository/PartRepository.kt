package com.partfinder.app.domain.repository

import com.partfinder.app.domain.model.Component
import com.partfinder.app.domain.model.SearchFilter

/**
 * Distributor-agnostic contract for searching and inspecting electronic components.
 * Backed by either [com.partfinder.app.data.mock.MockPartRepository] for offline UI
 * development or [com.partfinder.app.data.repository.ProxyPartRepository] connected
 * to the /backend proxy.
 */
interface PartRepository {
    suspend fun searchParts(filter: SearchFilter): Result<List<Component>>

    suspend fun getPartByMpn(mpn: String): Result<Component?>

    /**
     * Finds drop-in or upgraded replacements sharing the same category and footprint
     * as [reference], ranked by stock availability, lifecycle status, and pricing.
     */
    suspend fun findReplacements(reference: Component): Result<List<Component>>
}
