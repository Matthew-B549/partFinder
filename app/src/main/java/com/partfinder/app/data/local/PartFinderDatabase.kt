package com.partfinder.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.partfinder.app.data.local.dao.BomDao
import com.partfinder.app.data.local.dao.CompareDao
import com.partfinder.app.data.local.dao.ComponentCacheDao
import com.partfinder.app.data.local.entity.BomItemEntity
import com.partfinder.app.data.local.entity.BomProjectEntity
import com.partfinder.app.data.local.entity.CachedComponentEntity
import com.partfinder.app.data.local.entity.CompareItemEntity

@Database(
    entities = [
        CachedComponentEntity::class,
        BomProjectEntity::class,
        BomItemEntity::class,
        CompareItemEntity::class,
    ],
    version = 3,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class PartFinderDatabase : RoomDatabase() {

    abstract fun componentCacheDao(): ComponentCacheDao
    abstract fun bomDao(): BomDao
    abstract fun compareDao(): CompareDao

    companion object {
        private const val DATABASE_NAME = "partfinder.db"

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE cached_components ADD COLUMN imageUrl TEXT")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `compare_items` (
                        `mpn` TEXT NOT NULL,
                        `addedAtEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`mpn`)
                    )
                    """.trimIndent(),
                )
            }
        }

        fun build(context: Context): PartFinderDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                PartFinderDatabase::class.java,
                DATABASE_NAME,
            )
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .build()
    }
}
