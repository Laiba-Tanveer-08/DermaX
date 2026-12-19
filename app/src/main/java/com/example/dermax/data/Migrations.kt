package com.example.dermax.data

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Upgrade from database version 2 to version 3.
 * Every column has a DEFAULT, so old rows stay valid and no user data is lost.
 */
object Migrations {

    val V2_TO_V3_SQL = listOf(
        // Users
        "ALTER TABLE Users ADD COLUMN routineStartDate TEXT NOT NULL DEFAULT ''",
        "ALTER TABLE Users ADD COLUMN rescanIntervalDays INTEGER NOT NULL DEFAULT 14",

        // SkinScans
        "ALTER TABLE SkinScans ADD COLUMN healthScore INTEGER NOT NULL DEFAULT 0",
        "ALTER TABLE SkinScans ADD COLUMN hydration INTEGER NOT NULL DEFAULT 0",
        "ALTER TABLE SkinScans ADD COLUMN blackheads INTEGER NOT NULL DEFAULT 0",
        "ALTER TABLE SkinScans ADD COLUMN comedones INTEGER NOT NULL DEFAULT 0",
        "ALTER TABLE SkinScans ADD COLUMN whiteheads INTEGER NOT NULL DEFAULT 0",
        "ALTER TABLE SkinScans ADD COLUMN darkSpotCount INTEGER NOT NULL DEFAULT 0",
        "ALTER TABLE SkinScans ADD COLUMN texture INTEGER NOT NULL DEFAULT 0",
        "ALTER TABLE SkinScans ADD COLUMN skinTypeDetected TEXT NOT NULL DEFAULT ''",
        "ALTER TABLE SkinScans ADD COLUMN summary TEXT NOT NULL DEFAULT ''",
        "ALTER TABLE SkinScans ADD COLUMN advice TEXT NOT NULL DEFAULT ''",
        "ALTER TABLE SkinScans ADD COLUMN isSample INTEGER NOT NULL DEFAULT 0",

        // Products
        "ALTER TABLE Products ADD COLUMN tag TEXT NOT NULL DEFAULT ''",
        "ALTER TABLE Products ADD COLUMN usage TEXT NOT NULL DEFAULT ''",
        "ALTER TABLE Products ADD COLUMN imagePath TEXT",
        "ALTER TABLE Products ADD COLUMN source TEXT NOT NULL DEFAULT 'MANUAL'",
        "ALTER TABLE Products ADD COLUMN status TEXT NOT NULL DEFAULT 'OWNED'",
        "ALTER TABLE Products ADD COLUMN compatibilityScore INTEGER NOT NULL DEFAULT 0",
        "ALTER TABLE Products ADD COLUMN compatibilitySummary TEXT NOT NULL DEFAULT ''",
        "ALTER TABLE Products ADD COLUMN cautionNote TEXT NOT NULL DEFAULT ''",
        "ALTER TABLE Products ADD COLUMN verdict TEXT NOT NULL DEFAULT ''",
        "ALTER TABLE Products ADD COLUMN verdictReason TEXT NOT NULL DEFAULT ''",
        "ALTER TABLE Products ADD COLUMN price REAL NOT NULL DEFAULT 0",
        "ALTER TABLE Products ADD COLUMN origin TEXT NOT NULL DEFAULT ''",
        "ALTER TABLE Products ADD COLUMN whyRecommended TEXT NOT NULL DEFAULT ''",

        // Ingredients
        "ALTER TABLE Ingredients ADD COLUMN isIrritant INTEGER NOT NULL DEFAULT 0",

        // Routines
        "ALTER TABLE Routines ADD COLUMN productId INTEGER REFERENCES Products(id) ON UPDATE NO ACTION ON DELETE SET NULL",
        "ALTER TABLE Routines ADD COLUMN category TEXT NOT NULL DEFAULT ''",
        "ALTER TABLE Routines ADD COLUMN frequency TEXT NOT NULL DEFAULT 'Daily'",
        "ALTER TABLE Routines ADD COLUMN instructions TEXT NOT NULL DEFAULT ''",
        "ALTER TABLE Routines ADD COLUMN time TEXT NOT NULL DEFAULT ''",
        "ALTER TABLE Routines ADD COLUMN days TEXT NOT NULL DEFAULT 'DAILY'",
        "CREATE INDEX IF NOT EXISTS `index_Routines_productId` ON `Routines` (`productId`)",

        // New table: RoutineLogs
        "CREATE TABLE IF NOT EXISTS `RoutineLogs` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `userId` INTEGER NOT NULL, `routineId` INTEGER NOT NULL, `date` TEXT NOT NULL, `completed` INTEGER NOT NULL DEFAULT 0, `completedAt` TEXT NOT NULL DEFAULT '', FOREIGN KEY(`userId`) REFERENCES `Users`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , FOREIGN KEY(`routineId`) REFERENCES `Routines`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        "CREATE INDEX IF NOT EXISTS `index_RoutineLogs_userId` ON `RoutineLogs` (`userId`)",
        "CREATE UNIQUE INDEX IF NOT EXISTS `index_RoutineLogs_routineId_date` ON `RoutineLogs` (`routineId`, `date`)",

        // New table: Reminders
        "CREATE TABLE IF NOT EXISTS `Reminders` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `userId` INTEGER NOT NULL, `title` TEXT NOT NULL, `message` TEXT NOT NULL DEFAULT '', `time` TEXT NOT NULL DEFAULT '', `days` TEXT NOT NULL DEFAULT 'DAILY', `enabled` INTEGER NOT NULL DEFAULT 1, FOREIGN KEY(`userId`) REFERENCES `Users`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        "CREATE INDEX IF NOT EXISTS `index_Reminders_userId` ON `Reminders` (`userId`)"
    )

    val MIGRATION_2_3 = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            V2_TO_V3_SQL.forEach { db.execSQL(it) }
            // Fill the new columns of the demo rows
            SampleData.upgradeStatements.forEach { db.execSQL(it) }
        }
    }
}
