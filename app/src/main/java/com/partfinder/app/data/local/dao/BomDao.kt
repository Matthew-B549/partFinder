package com.partfinder.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.partfinder.app.data.local.entity.BomItemEntity
import com.partfinder.app.data.local.entity.BomProjectEntity
import com.partfinder.app.data.local.entity.BomProjectWithItems
import kotlinx.coroutines.flow.Flow

@Dao
interface BomDao {

    @Transaction
    @Query("SELECT * FROM bom_projects ORDER BY updatedAtEpochMs DESC")
    fun observeAllProjectsWithItems(): Flow<List<BomProjectWithItems>>

    @Transaction
    @Query("SELECT * FROM bom_projects WHERE id = :projectId")
    fun observeProjectWithItems(projectId: Long): Flow<BomProjectWithItems?>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertProject(project: BomProjectEntity): Long

    @Query("UPDATE bom_projects SET name = :name, notes = :notes, updatedAtEpochMs = :updatedAt WHERE id = :projectId")
    suspend fun updateProject(projectId: Long, name: String, notes: String, updatedAt: Long)

    @Query("DELETE FROM bom_projects WHERE id = :projectId")
    suspend fun deleteProject(projectId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBomItem(item: BomItemEntity): Long

    @Query("UPDATE bom_items SET targetQuantity = :quantity, designator = :designator WHERE id = :itemId")
    suspend fun updateBomItem(itemId: Long, quantity: Int, designator: String)

    @Query("DELETE FROM bom_items WHERE id = :itemId")
    suspend fun deleteBomItem(itemId: Long)

    @Query("UPDATE bom_projects SET updatedAtEpochMs = :updatedAt WHERE id = :projectId")
    suspend fun touchProject(projectId: Long, updatedAt: Long)
}
