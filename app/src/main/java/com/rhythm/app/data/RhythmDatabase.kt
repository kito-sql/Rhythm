package com.rhythm.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [RhythmEntity::class, LogEntity::class],
    version = 2,
    exportSchema = true,
)
abstract class RhythmDatabase : RoomDatabase() {
    abstract fun dao(): RhythmDao

    companion object {
        const val DB_NAME = "rhythm.db"

        /** v2 remembers when a pause began so paused days never count as late. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE rhythms ADD COLUMN pausedFrom INTEGER")
            }
        }

        fun create(context: Context): RhythmDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                RhythmDatabase::class.java,
                DB_NAME,
            ).addMigrations(MIGRATION_1_2).build()
    }
}
