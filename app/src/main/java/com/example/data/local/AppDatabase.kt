package com.baoverung.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.baoverung.app.data.local.dao.*
import com.baoverung.app.data.local.entity.*

@Database(
    entities = [
        WaypointEntity::class,
        TrackLogEntity::class,
        PatrolLogEntity::class,
        EmailQueueEntity::class,
        GisLayerEntity::class,
        DailyJournalEntity::class,
        PolygonEntity::class,
        GisFeatureEntity::class,
        FloraFaunaLogEntity::class,
        NaturalImpactLogEntity::class
    ],
    version = 25,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun waypointDao(): WaypointDao
    abstract fun trackLogDao(): TrackLogDao
    abstract fun patrolLogDao(): PatrolLogDao
    abstract fun emailQueueDao(): EmailQueueDao
    abstract fun gisLayerDao(): GisLayerDao
    abstract fun dailyJournalDao(): DailyJournalDao
    abstract fun polygonDao(): PolygonDao
    abstract fun gisFeatureDao(): GisFeatureDao
    abstract fun floraFaunaLogDao(): FloraFaunaLogDao
    abstract fun naturalImpactLogDao(): NaturalImpactLogDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        private const val DB_NAME = "baoverung_survey_gis.db"

        private fun getPublicBackupFile(): java.io.File {
            val docsDir = android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOCUMENTS)
            return java.io.File(java.io.File(docsDir, "BaoVeRung/.backup"), DB_NAME)
        }

        private fun restoreFromPublicBackupIfNeeded(dbFile: java.io.File) {
            try {
                if (dbFile.exists() && dbFile.length() > 0L) return
                val backupFile = getPublicBackupFile()
                if (backupFile.exists() && backupFile.canRead() && backupFile.length() > 0L) {
                    dbFile.parentFile?.mkdirs()
                    backupFile.copyTo(dbFile, overwrite = true)
                }
            } catch (_: Throwable) {
            }
        }

        fun backupToPublicStorage(context: Context) {
            try {
                val instance = INSTANCE ?: return
                val dbFile = context.getDatabasePath(DB_NAME)
                if (!dbFile.exists() || dbFile.length() == 0L) return
                // Flush WAL vào file .db chính trước khi sao lưu
                try {
                    instance.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() }
                } catch (_: Throwable) {}
                val backupFile = getPublicBackupFile()
                backupFile.parentFile?.mkdirs()
                val tmpFile = java.io.File(backupFile.parentFile, "$DB_NAME.tmp")
                dbFile.copyTo(tmpFile, overwrite = true)
                if (tmpFile.exists() && tmpFile.length() > 0L) {
                    tmpFile.copyTo(backupFile, overwrite = true)
                    tmpFile.delete()
                }
            } catch (_: Throwable) {
            }
        }

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val dbFile = context.getDatabasePath(DB_NAME)
                restoreFromPublicBackupIfNeeded(dbFile)

                val MIGRATION_20_21 = object : androidx.room.migration.Migration(20, 21) {
                    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                        try {
                            db.execSQL("ALTER TABLE daily_journals ADD COLUMN mapExtractPdfPath TEXT NOT NULL DEFAULT ''")
                        } catch (_: Throwable) {}
                    }
                }

                val MIGRATION_21_22 = object : androidx.room.migration.Migration(21, 22) {
                    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                        try { db.execSQL("ALTER TABLE waypoints ADD COLUMN iconType TEXT NOT NULL DEFAULT ''") } catch (_: Throwable) {}
                        try { db.execSQL("ALTER TABLE patrol_logs ADD COLUMN iconType TEXT NOT NULL DEFAULT ''") } catch (_: Throwable) {}
                        try { db.execSQL("ALTER TABLE flora_fauna_logs ADD COLUMN iconType TEXT NOT NULL DEFAULT ''") } catch (_: Throwable) {}
                        try { db.execSQL("ALTER TABLE natural_impact_logs ADD COLUMN iconType TEXT NOT NULL DEFAULT ''") } catch (_: Throwable) {}
                    }
                }

                val MIGRATION_22_23 = object : androidx.room.migration.Migration(22, 23) {
                    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                        val stmts = listOf(
                            "ALTER TABLE daily_journals ADD COLUMN compartment TEXT NOT NULL DEFAULT ''",
                            "ALTER TABLE daily_journals ADD COLUMN subCompartment TEXT NOT NULL DEFAULT ''",
                            "ALTER TABLE daily_journals ADD COLUMN plot TEXT NOT NULL DEFAULT ''",
                            "ALTER TABLE daily_journals ADD COLUMN forestCategory TEXT NOT NULL DEFAULT ''",
                            "ALTER TABLE daily_journals ADD COLUMN workVolume TEXT NOT NULL DEFAULT ''",
                            "ALTER TABLE flora_fauna_logs ADD COLUMN forestCategory TEXT NOT NULL DEFAULT ''",
                            "ALTER TABLE flora_fauna_logs ADD COLUMN forestOwner TEXT NOT NULL DEFAULT ''",
                            "ALTER TABLE flora_fauna_logs ADD COLUMN notes TEXT NOT NULL DEFAULT ''",
                            "ALTER TABLE natural_impact_logs ADD COLUMN forestCategory TEXT NOT NULL DEFAULT ''",
                            "ALTER TABLE natural_impact_logs ADD COLUMN forestOwner TEXT NOT NULL DEFAULT ''",
                            "ALTER TABLE natural_impact_logs ADD COLUMN damageVolume TEXT NOT NULL DEFAULT ''",
                            "ALTER TABLE natural_impact_logs ADD COLUMN remediationProposal TEXT NOT NULL DEFAULT ''",
                            "ALTER TABLE natural_impact_logs ADD COLUMN notes TEXT NOT NULL DEFAULT ''"
                        )
                        stmts.forEach { sql ->
                            try { db.execSQL(sql) } catch (_: Throwable) {}
                        }
                    }
                }

                val MIGRATION_23_24 = object : androidx.room.migration.Migration(23, 24) {
                    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                        val stmts = listOf(
                            "ALTER TABLE patrol_logs ADD COLUMN signatureTeamPath TEXT NOT NULL DEFAULT ''",
                            "ALTER TABLE patrol_logs ADD COLUMN signatureViolatorPath TEXT NOT NULL DEFAULT ''",
                            "ALTER TABLE patrol_logs ADD COLUMN signatureCreatorPath TEXT NOT NULL DEFAULT ''",
                            "ALTER TABLE flora_fauna_logs ADD COLUMN signatureReviewerPath TEXT NOT NULL DEFAULT ''",
                            "ALTER TABLE flora_fauna_logs ADD COLUMN signatureCreatorPath TEXT NOT NULL DEFAULT ''",
                            "ALTER TABLE natural_impact_logs ADD COLUMN signatureReviewerPath TEXT NOT NULL DEFAULT ''",
                            "ALTER TABLE natural_impact_logs ADD COLUMN signatureCreatorPath TEXT NOT NULL DEFAULT ''"
                        )
                        stmts.forEach { sql ->
                            try { db.execSQL(sql) } catch (_: Throwable) {}
                        }
                    }
                }

                val MIGRATION_24_25 = object : androidx.room.migration.Migration(24, 25) {
                    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                        val stmts = listOf(
                            "ALTER TABLE patrol_logs ADD COLUMN mapExtractPdfPath TEXT NOT NULL DEFAULT ''",
                            "ALTER TABLE flora_fauna_logs ADD COLUMN mapExtractPdfPath TEXT NOT NULL DEFAULT ''",
                            "ALTER TABLE natural_impact_logs ADD COLUMN mapExtractPdfPath TEXT NOT NULL DEFAULT ''"
                        )
                        stmts.forEach { sql ->
                            try { db.execSQL(sql) } catch (_: Throwable) {}
                        }
                    }
                }

                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    DB_NAME
                ).addMigrations(MIGRATION_20_21, MIGRATION_21_22, MIGRATION_22_23, MIGRATION_23_24, MIGRATION_24_25)
                    .fallbackToDestructiveMigrationOnDowngrade()
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
