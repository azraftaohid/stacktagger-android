package me.azraftaohid.stacktagger.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * Schema v1. Every later version bump ships a `Migration` and a `MigrationTestHelper` test;
 * there is no destructive fallback.
 */
@Database(
    entities = [
        ImageStackEntity::class,
        StackImageEntity::class,
        TagItemEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class StackDatabase : RoomDatabase() {
    abstract fun stackDao(): StackDao

    companion object {
        private const val DATABASE_NAME = "stack_tagger_db"

        @Volatile
        private var instance: StackDatabase? = null

        fun getInstance(context: Context): StackDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext,
                StackDatabase::class.java,
                DATABASE_NAME
            ).build().also { instance = it }
        }
    }
}
