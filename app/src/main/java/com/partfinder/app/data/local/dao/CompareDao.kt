package com.partfinder.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.partfinder.app.data.local.entity.CompareItemEntity
import com.partfinder.app.data.local.entity.CompareItemWithComponent
import kotlinx.coroutines.flow.Flow

@Dao
interface CompareDao {

    @Transaction
    @Query("SELECT * FROM compare_items ORDER BY addedAtEpochMs ASC")
    fun observeCompareItems(): Flow<List<CompareItemWithComponent>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: CompareItemEntity)

    @Query("DELETE FROM compare_items WHERE LOWER(mpn) = LOWER(:mpn)")
    suspend fun deleteByMpn(mpn: String)

    @Query("DELETE FROM compare_items")
    suspend fun clearAll()
}
