package com.example.dermax.data

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Database upgrades. None of them deletes user data.
 *
 *  2 -> 3 : every new column has a DEFAULT, so old rows stay valid.
 *  3 -> 4 : ingredient relationships (see MIGRATION_3_4 below).
 *  4 -> 5 : real face analysis columns on SkinScans (see MIGRATION_4_5 below).
 *  5 -> 6 : budgets were saved in dollars, now in rupees (data only, see MIGRATION_5_6 below).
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

    // ------------------------------------------------------------------
    // 3 -> 4 : Products <-> Ingredients become a real many-to-many relationship
    //
    //  * Ingredients gets a "normalizedName" key with a UNIQUE index (no more duplicates)
    //  * New table ProductIngredients (the junction table)
    //  * Existing products: their old comma separated text is turned into links
    //
    // Products.ingredients (the text) is NOT removed: the My Products list and old code still
    // read it, and ProductRepository keeps it in sync with the links.
    // ------------------------------------------------------------------

    val MIGRATION_3_4 = object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {

            // 1. New column, filled with '' for the moment
            db.execSQL("ALTER TABLE Ingredients ADD COLUMN normalizedName TEXT NOT NULL DEFAULT ''")

            // 2. Fill the key for the old rows and merge duplicates (must happen before the UNIQUE index)
            IngredientBackfill.fillKeysAndMergeDuplicates(db)

            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_Ingredients_normalizedName` ON `Ingredients` (`normalizedName`)")

            // 3. Junction table (the SQL must match the ProductIngredient entity exactly)
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `ProductIngredients` (" +
                        "`productId` INTEGER NOT NULL, " +
                        "`ingredientId` INTEGER NOT NULL, " +
                        "`position` INTEGER NOT NULL DEFAULT 0, " +
                        "`labelName` TEXT NOT NULL DEFAULT '', " +
                        "PRIMARY KEY(`productId`, `ingredientId`), " +
                        "FOREIGN KEY(`productId`) REFERENCES `Products`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , " +
                        "FOREIGN KEY(`ingredientId`) REFERENCES `Ingredients`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT )"
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_ProductIngredients_ingredientId` ON `ProductIngredients` (`ingredientId`)")

            // 4. Turn the old text lists into links
            IngredientBackfill.linkProductsFromText(db)
        }
    }

    // ------------------------------------------------------------------
    // 4 -> 5 : real facial skin analysis
    //
    // Only adds columns to SkinScans. Every column has a DEFAULT, so all existing rows (including the
    // demo rows) stay valid and nothing is deleted. The SQL must match the SkinScan entity exactly.
    // ------------------------------------------------------------------
    val MIGRATION_4_5 = object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE SkinScans ADD COLUMN createdAt INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE SkinScans ADD COLUMN status TEXT NOT NULL DEFAULT 'LEGACY'")
            db.execSQL("ALTER TABLE SkinScans ADD COLUMN analysisVersion TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE SkinScans ADD COLUMN imageSource TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE SkinScans ADD COLUMN metricsJson TEXT NOT NULL DEFAULT ''")
        }
    }

    // ------------------------------------------------------------------
    // 5 -> 6 : budget in Pakistani rupees
    //
    // No columns change. Old budgets were dollars ($25 / $45 / $100 tiers), so they are converted:
    //   25 -> Rs 5,000    45 -> Rs 10,000    100 -> Rs 25,000
    //   anything else -> dollars x 220, rounded to the nearest Rs 500 (inside the slider range)
    // Only rows that still hold a dollar amount (below Rs 1,000) are touched, so running it twice is safe.
    // ------------------------------------------------------------------
    val MIGRATION_5_6 = object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "UPDATE Users SET budgetAmount = CASE " +
                        "WHEN budgetAmount = 25 THEN 5000 " +
                        "WHEN budgetAmount = 45 THEN 10000 " +
                        "WHEN budgetAmount = 100 THEN 25000 " +
                        "ELSE MIN(50000, MAX(1000, ROUND(budgetAmount * 220 / 500.0) * 500)) END " +
                        "WHERE budgetAmount < 1000"
            )
            // The text shown on screen ("$45/mo") is rebuilt from the converted amount.
            // (SQLite cannot add thousands separators, so this part is done in Kotlin.)
            val rows = mutableListOf<Pair<Long, Int>>()
            db.query("SELECT id, budgetAmount FROM Users WHERE budget LIKE '${'$'}%'").use { c ->
                while (c.moveToNext()) rows += c.getLong(0) to c.getFloat(1).toInt()
            }
            rows.forEach { (id, amount) ->
                db.execSQL("UPDATE Users SET budget = ? WHERE id = ?", arrayOf<Any>(Money.rs(amount) + "/mo", id))
            }
        }
    }
}
