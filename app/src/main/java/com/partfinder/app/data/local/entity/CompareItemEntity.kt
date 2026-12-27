package com.partfinder.app.data.local.entity

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Relation

@Entity(tableName = "compare_items")
data class CompareItemEntity(
    @PrimaryKey
    val mpn: String,
    val addedAtEpochMs: Long = System.currentTimeMillis(),
)

data class CompareItemWithComponent(
    @Embedded val item: CompareItemEntity,
    @Relation(
        parentColumn = "mpn",
        entityColumn = "mpn",
    )
    val component: CachedComponentEntity?,
)
