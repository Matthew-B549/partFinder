package com.partfinder.app.data.repository

import com.partfinder.app.data.local.ApiCredentialsStore
import com.partfinder.app.data.local.DataSourceMode
import com.partfinder.app.domain.model.Component
import com.partfinder.app.domain.model.SearchFilter
import com.partfinder.app.domain.repository.PartRepository

/**
 * Dynamically routes repository calls to Direct On-Device APIs, Mock Catalog,
 * or the Backend Proxy based on the user's live selection in Settings.
 */
class SwitchingPartRepository(
    private val credentialsStore: ApiCredentialsStore,
    private val directRepository: DirectPartRepository,
    private val mockRepository: PartRepository,
    private val proxyRepository: PartRepository,
) : PartRepository {

    private fun active(): PartRepository = when (credentialsStore.settings.value.mode) {
        DataSourceMode.DIRECT_API -> directRepository
        DataSourceMode.MOCK -> mockRepository
        DataSourceMode.PROXY -> proxyRepository
    }

    override suspend fun searchParts(filter: SearchFilter): Result<List<Component>> =
        active().searchParts(filter)

    override suspend fun getPartByMpn(mpn: String): Result<Component?> =
        active().getPartByMpn(mpn)

    override suspend fun findReplacements(reference: Component): Result<List<Component>> =
        active().findReplacements(reference)
}
