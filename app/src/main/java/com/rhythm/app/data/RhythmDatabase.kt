package com.rhythm.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [RhythmEntity::class, LogEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class RhythmDatabase : RoomDatabase() {
    abstract fun dao(): RhythmDao

    companion object {
        const val DB_NAME = "rhythm.db"

        fun create(context: Context): RhythmDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                RhythmDatabase::class.java,
                DB_NAME,
            ).build()
    }
}
