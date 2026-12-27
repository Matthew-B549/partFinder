package com.partfinder.app.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.partfinder.app.data.local.entity.CachedComponentEntity

@Dao
interface ComponentCacheDao {

    @Upsert
    suspend fun upsertAll(components: List<CachedComponentEntity>)

    @Upsert
    suspend fun upsert(component: CachedComponentEntity)

    @Query("SELECT * FROM cached_components WHERE mpn = :mpn LIMIT 1")
    suspend fun getByMpn(mpn: String): CachedComponentEntity?

    @Query(
        """
        SELECT * FROM cached_components
        WHERE mpn LIKE '%' || :query || '%'
           OR manufacturer LIKE '%' || :query || '%'
           OR description LIKE '%' || :query || '%'
           OR packageFootprint LIKE '%' || :query || '%'
        ORDER BY mpn ASC
        """
    )
    suspend fun search(query: String): List<CachedComponentEntity>

    @Query("SELECT * FROM cached_components ORDER BY cachedAtEpochMs DESC")
    suspend fun getAll(): List<CachedComponentEntity>

    @Query(
        """
        DELETE FROM cached_components
        WHERE cachedAtEpochMs < :cutoffEpochMs
          AND mpn NOT IN (SELECT mpn FROM bom_items)
          AND mpn NOT IN (SELECT mpn FROM compare_items)
        """
    )
    suspend fun evictExpiredUnused(cutoffEpochMs: Long)
}
