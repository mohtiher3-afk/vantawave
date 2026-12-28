package com.example

import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.sqlite.db.SupportSQLiteOpenHelper
import com.example.data.VantaWaveDatabase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/**
 * Stage 1.1 migration: existing lyric rows gain provenance 'UNKNOWN'
 * (never 'TRANSCRIBED') and projects gain an empty canonical config.
 */
@RunWith(RobolectricTestRunner::class)
class Migration34Test {

    @Test
    fun migrate3To4_defaultsProvenanceUnknownAndAddsConfigJson() {
        val context = RuntimeEnvironment.getApplication()
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(null) // in-memory
                .callback(object : SupportSQLiteOpenHelper.Callback(3) {
                    override fun onCreate(db: SupportSQLiteDatabase) = createV3(db)
                    override fun onUpgrade(db: SupportSQLiteDatabase, old: Int, new: Int) = Unit
                })
                .build()
        )
        val db = helper.writableDatabase
        // Seed a v3 lyric row (possibly old simulated lyrics).
        db.execSQL(
            "INSERT INTO lyrics_segments VALUES ('seg_old','track_1',0,0,3000,'old line',0,0.95,123)"
        )
        db.execSQL(
            "INSERT INTO word_timestamps VALUES ('seg_old_w_0','seg_old',0,'old',0,1000,0.9)"
        )
        db.execSQL(
            "INSERT INTO visualizer_projects VALUES ('p1','Proj','track_1','Song','Artist'," +
                "'uri',180000,'CIRCULAR_SPECTRUM','#8B5CF6','#06B6D4','#0A0A0F'," +
                "0.8,1.0,48,120,NULL,1,'[]',0,1000,1000)"
        )

        VantaWaveDatabase.MIGRATION_3_4.migrate(db)

        db.query("SELECT source, timingEstimated, confidence FROM lyrics_segments WHERE id='seg_old'")
            .use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("UNKNOWN", cursor.getString(0))
                assertEquals(0, cursor.getInt(1))
                assertEquals(0.95f, cursor.getFloat(2), 0.001f)
            }
        db.query("SELECT configJson FROM visualizer_projects WHERE id='p1'").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("", cursor.getString(0))
        }
        // New rows may store NULL confidence ("not measured").
        db.execSQL(
            "INSERT INTO lyrics_segments (id,trackId,lineIndex,startTimeMs,endTimeMs,text," +
                "isRtl,confidence,source,timingEstimated,createdAt) VALUES " +
                "('seg_new','track_1',1,3000,6000,'template line',0,NULL,'TEMPLATE',1,456)"
        )
        db.query("SELECT confidence FROM lyrics_segments WHERE id='seg_new'").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertTrue(cursor.isNull(0))
        }
        helper.close()
    }

    private fun createV3(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `lyrics_segments` (
                `id` TEXT NOT NULL, `trackId` TEXT NOT NULL, `lineIndex` INTEGER NOT NULL,
                `startTimeMs` INTEGER NOT NULL, `endTimeMs` INTEGER NOT NULL,
                `text` TEXT NOT NULL, `isRtl` INTEGER NOT NULL, `confidence` REAL NOT NULL,
                `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`))
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `word_timestamps` (
                `id` TEXT NOT NULL, `segmentId` TEXT NOT NULL, `wordIndex` INTEGER NOT NULL,
                `word` TEXT NOT NULL, `startTimeMs` INTEGER NOT NULL,
                `endTimeMs` INTEGER NOT NULL, `confidence` REAL NOT NULL, PRIMARY KEY(`id`))
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `visualizer_projects` (
                `id` TEXT NOT NULL, `name` TEXT NOT NULL, `trackId` TEXT NOT NULL,
                `trackTitle` TEXT NOT NULL, `trackArtist` TEXT NOT NULL,
                `trackUriString` TEXT NOT NULL, `trackDurationMs` INTEGER NOT NULL,
                `mode` TEXT NOT NULL, `primaryColorHex` TEXT NOT NULL,
                `secondaryColorHex` TEXT NOT NULL, `backgroundColorHex` TEXT NOT NULL,
                `glowIntensity` REAL NOT NULL, `sensitivity` REAL NOT NULL,
                `barCount` INTEGER NOT NULL, `particleCount` INTEGER NOT NULL,
                `customImageUri` TEXT, `showTextOverlay` INTEGER NOT NULL,
                `layersJson` TEXT NOT NULL, `cloneCount` INTEGER NOT NULL,
                `createdAt` INTEGER NOT NULL, `lastModifiedAt` INTEGER NOT NULL,
                PRIMARY KEY(`id`))
            """.trimIndent()
        )
    }
}
