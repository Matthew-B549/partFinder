package com.partfinder.app.domain.repository

import com.partfinder.app.domain.model.BomProject
import com.partfinder.app.domain.model.Component
import kotlinx.coroutines.flow.Flow

interface BomRepository {
    fun observeProjects(): Flow<List<BomProject>>

    fun observeProject(projectId: Long): Flow<BomProject?>

    suspend fun createProject(name: String, notes: String = ""): Long

    suspend fun deleteProject(projectId: Long)

    suspend fun addOrUpdatePart(
        projectId: Long,
        component: Component,
        targetQuantity: Int,
        designator: String = "",
    )

    suspend fun updateItemQuantity(itemId: Long, projectId: Long, quantity: Int, designator: String)

    suspend fun removeItem(itemId: Long, projectId: Long)
}
