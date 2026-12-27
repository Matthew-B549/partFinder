package com.partfinder.app.data.repository

import com.partfinder.app.data.local.dao.BomDao
import com.partfinder.app.data.local.dao.ComponentCacheDao
import com.partfinder.app.data.local.entity.BomItemEntity
import com.partfinder.app.data.local.entity.BomProjectEntity
import com.partfinder.app.data.local.entity.BomProjectWithItems
import com.partfinder.app.data.local.entity.CachedComponentEntity
import com.partfinder.app.domain.model.BomLineItem
import com.partfinder.app.domain.model.BomProject
import com.partfinder.app.domain.model.Component
import com.partfinder.app.domain.repository.BomRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class LocalBomRepository(
    private val bomDao: BomDao,
    private val componentCacheDao: ComponentCacheDao,
) : BomRepository {

    override fun observeProjects(): Flow<List<BomProject>> =
        bomDao.observeAllProjectsWithItems().map { list -> list.map { it.toDomain() } }

    override fun observeProject(projectId: Long): Flow<BomProject?> =
        bomDao.observeProjectWithItems(projectId).map { it?.toDomain() }

    override suspend fun createProject(name: String, notes: String): Long {
        val now = System.currentTimeMillis()
        return bomDao.insertProject(
            BomProjectEntity(
                name = name.trim(),
                notes = notes.trim(),
                createdAtEpochMs = now,
                updatedAtEpochMs = now,
            ),
        )
    }

    override suspend fun deleteProject(projectId: Long) {
        bomDao.deleteProject(projectId)
    }

    override suspend fun addOrUpdatePart(
        projectId: Long,
        component: Component,
        targetQuantity: Int,
        designator: String,
    ) {
        val now = System.currentTimeMillis()
        // Snapshot the normalized component in Room so the BOM remains viewable offline
        componentCacheDao.upsert(CachedComponentEntity.fromDomain(component, now))
        bomDao.upsertBomItem(
            BomItemEntity(
                projectId = projectId,
                mpn = component.mpn,
                targetQuantity = targetQuantity.coerceAtLeast(1),
                designator = designator.trim(),
            ),
        )
        bomDao.touchProject(projectId, now)
    }

    override suspend fun updateItemQuantity(
        itemId: Long,
        projectId: Long,
        quantity: Int,
        designator: String,
    ) {
        bomDao.updateBomItem(itemId, quantity.coerceAtLeast(1), designator.trim())
        bomDao.touchProject(projectId, System.currentTimeMillis())
    }

    override suspend fun removeItem(itemId: Long, projectId: Long) {
        bomDao.deleteBomItem(itemId)
        bomDao.touchProject(projectId, System.currentTimeMillis())
    }

    private fun BomProjectWithItems.toDomain(): BomProject = BomProject(
        id = project.id,
        name = project.name,
        notes = project.notes,
        createdAtEpochMs = project.createdAtEpochMs,
        updatedAtEpochMs = project.updatedAtEpochMs,
        items = items.mapNotNull { relation ->
            val component = relation.component?.toDomain() ?: return@mapNotNull null
            BomLineItem(
                id = relation.item.id,
                projectId = relation.item.projectId,
                component = component,
                targetQuantity = relation.item.targetQuantity,
                designator = relation.item.designator,
            )
        },
    )
}
