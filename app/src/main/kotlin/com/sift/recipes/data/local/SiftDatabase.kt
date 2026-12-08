package com.sift.recipes.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        RecipeEntity::class,
        CollectionEntity::class,
        RecipeCollectionCrossRef::class,
    ],
    version = 2,
    exportSchema = false,
)
abstract class SiftDatabase : RoomDatabase() {
    abstract fun siftDao(): SiftDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE recipes ADD COLUMN updatedAt INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE recipes SET updatedAt = savedAt WHERE updatedAt = 0")
                db.execSQL("ALTER TABLE collections ADD COLUMN updatedAt INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE collections SET updatedAt = createdAt WHERE updatedAt = 0")
            }
        }

        @Volatile
        private var instance: SiftDatabase? = null

        fun getInstance(context: Context): SiftDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    SiftDatabase::class.java,
                    "sift_recipes.db",
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { instance = it }
            }
    }
}
