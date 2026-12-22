package com.rhythm.app.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MigrationTest {

    /** Builds a real v1 file from the exported schema; Room then validates the migrated tables. */
    @Test
    fun version1DataSurvivesUpgrade() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val file = context.getDatabasePath(RhythmDatabase.DB_NAME).apply { parentFile?.mkdirs() }
        val schema = JSONObject(File("schemas/com.rhythm.app.data.RhythmDatabase/1.json").readText()).getJSONObject("database")
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            val entities = schema.getJSONArray("entities")
            for (i in 0 until entities.length()) {
                val entity = entities.getJSONObject(i)
                val table = entity.getString("tableName")
                db.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", table))
                val indices = entity.optJSONArray("indices") ?: continue
                for (j in 0 until indices.length()) {
                    db.execSQL(indices.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", table))
                }
            }
            db.execSQL("INSERT INTO rhythms (id,name,icon,kind,everyDays,pausedUntil,hasTag,archived,createdDay) VALUES ('r','Plants','','EVERY_N_DAYS',5,20003,0,0,20000)")
            db.execSQL("INSERT INTO logs (id,rhythmId,day,at,mode,source) VALUES ('l','r',20001,1,'FULL','APP')")
            db.version = 1
        }

        val room = RhythmDatabase.create(context)
        val rhythm = room.dao().getRhythm("r")!!
        assertEquals(20003, rhythm.pausedUntil)
        assertNull(rhythm.pausedFrom)
        assertEquals(1, room.dao().getAllLogs().size)
        room.close()
    }
}
