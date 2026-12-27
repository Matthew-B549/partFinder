package com.partfinder.app.data.local.entity

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

@Entity(tableName = "bom_projects")
data class BomProjectEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val name: String,
    val notes: String = "",
    val createdAtEpochMs: Long = System.currentTimeMillis(),
    val updatedAtEpochMs: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "bom_items",
    foreignKeys = [
        ForeignKey(
            entity = BomProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["projectId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["projectId"]),
        Index(value = ["projectId", "mpn"], unique = true),
    ],
)
data class BomItemEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val projectId: Long,
    val mpn: String,
    val targetQuantity: Int,
    val designator: String = "",
)

data class BomItemWithComponent(
    @Embedded val item: BomItemEntity,
    @Relation(
        parentColumn = "mpn",
        entityColumn = "mpn",
    )
    val component: CachedComponentEntity?,
)

data class BomProjectWithItems(
    @Embedded val project: BomProjectEntity,
    @Relation(
        entity = BomItemEntity::class,
        parentColumn = "id",
        entityColumn = "projectId",
    )
    val items: List<BomItemWithComponent>,
)
