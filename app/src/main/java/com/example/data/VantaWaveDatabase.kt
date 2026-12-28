package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        PlaylistEntity::class,
        PlaylistTrackCrossRef::class,
        FavoriteEntity::class,
        VisualizerProject::class,
        ExportSettings::class,
        ExportRecordEntity::class,
        LyricsSegmentEntity::class,
        WordTimestampEntity::class
    ],
    version = 4,
    exportSchema = false
)
abstract class VantaWaveDatabase : RoomDatabase() {
    abstract fun playlistDao(): PlaylistDao
    abstract fun favoriteDao(): FavoriteDao
    abstract fun visualizerProjectDao(): VisualizerProjectDao
    abstract fun exportSettingsDao(): ExportSettingsDao
    abstract fun exportRecordDao(): ExportRecordDao
    abstract fun lyricsDao(): LyricsDao

    companion object {
        /**
         * v3 -> v4 (stage 1): lyric provenance + canonical project config.
         *
         * Existing lyric rows get source='UNKNOWN' — they may include old
         * simulated lyrics, and must never be relabelled as transcribed.
         * Confidence columns become nullable so "not measured" is
         * representable; existing values are preserved as-is.
         */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE visualizer_projects ADD COLUMN configJson TEXT NOT NULL DEFAULT ''"
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `lyrics_segments_new` (
                        `id` TEXT NOT NULL,
                        `trackId` TEXT NOT NULL,
                        `lineIndex` INTEGER NOT NULL,
                        `startTimeMs` INTEGER NOT NULL,
                        `endTimeMs` INTEGER NOT NULL,
                        `text` TEXT NOT NULL,
                        `isRtl` INTEGER NOT NULL,
                        `confidence` REAL,
                        `source` TEXT NOT NULL DEFAULT 'UNKNOWN',
                        `timingEstimated` INTEGER NOT NULL DEFAULT 0,
                        `createdAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `lyrics_segments_new`
                        (id, trackId, lineIndex, startTimeMs, endTimeMs, text, isRtl,
                         confidence, source, timingEstimated, createdAt)
                    SELECT id, trackId, lineIndex, startTimeMs, endTimeMs, text, isRtl,
                           confidence, 'UNKNOWN', 0, createdAt
                    FROM `lyrics_segments`
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `lyrics_segments`")
                db.execSQL("ALTER TABLE `lyrics_segments_new` RENAME TO `lyrics_segments`")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `word_timestamps_new` (
                        `id` TEXT NOT NULL,
                        `segmentId` TEXT NOT NULL,
                        `wordIndex` INTEGER NOT NULL,
                        `word` TEXT NOT NULL,
                        `startTimeMs` INTEGER NOT NULL,
                        `endTimeMs` INTEGER NOT NULL,
                        `confidence` REAL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `word_timestamps_new`
                        (id, segmentId, wordIndex, word, startTimeMs, endTimeMs, confidence)
                    SELECT id, segmentId, wordIndex, word, startTimeMs, endTimeMs, confidence
                    FROM `word_timestamps`
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `word_timestamps`")
                db.execSQL("ALTER TABLE `word_timestamps_new` RENAME TO `word_timestamps`")
            }
        }

        @Volatile
        private var INSTANCE: VantaWaveDatabase? = null

        fun getInstance(context: Context): VantaWaveDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    VantaWaveDatabase::class.java,
                    "vantawave.db"
                )
                    .addMigrations(MIGRATION_3_4)
                    // Retained for unknown future schemas only; removing the
                    // destructive fallback entirely is stage 3 work.
                    .fallbackToDestructiveMigration()
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
