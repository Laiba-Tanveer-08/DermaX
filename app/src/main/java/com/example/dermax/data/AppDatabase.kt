package com.example.dermax.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

import com.example.dermax.data.dao.UserDao
import com.example.dermax.data.dao.SkinScanDao
import com.example.dermax.data.dao.ProductDao
import com.example.dermax.data.dao.IngredientDao
import com.example.dermax.data.dao.RoutineDao
import com.example.dermax.data.dao.ChatHistoryDao
import com.example.dermax.data.dao.RoutineLogDao
import com.example.dermax.data.dao.ReminderDao
import com.example.dermax.data.dao.ProductIngredientDao

import com.example.dermax.data.entity.User
import com.example.dermax.data.entity.SkinScan
import com.example.dermax.data.entity.Product
import com.example.dermax.data.entity.Ingredient
import com.example.dermax.data.entity.Routine
import com.example.dermax.data.entity.ChatHistory
import com.example.dermax.data.entity.RoutineLog
import com.example.dermax.data.entity.Reminder
import com.example.dermax.data.entity.ProductIngredient

@Database(
    entities = [
        User::class,
        SkinScan::class,
        Product::class,
        Ingredient::class,
        Routine::class,
        ChatHistory::class,
        RoutineLog::class,
        Reminder::class,
        ProductIngredient::class
    ],
    version = 6,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun userDao(): UserDao
    abstract fun skinScanDao(): SkinScanDao
    abstract fun productDao(): ProductDao
    abstract fun ingredientDao(): IngredientDao
    abstract fun routineDao(): RoutineDao
    abstract fun chatHistoryDao(): ChatHistoryDao
    abstract fun routineLogDao(): RoutineLogDao
    abstract fun reminderDao(): ReminderDao
    abstract fun productIngredientDao(): ProductIngredientDao

    companion object {

        @Volatile
        private var instance: AppDatabase? = null

        // Upgrade existing database from version 1 to version 2
        private val MIGRATION_1_2 = object : Migration(1, 2) {

            override fun migrate(db: SupportSQLiteDatabase) {

                db.execSQL(
                    "ALTER TABLE Users ADD COLUMN email TEXT NOT NULL DEFAULT ''"
                )

                db.execSQL(
                    "ALTER TABLE Users ADD COLUMN age INTEGER NOT NULL DEFAULT 0"
                )

                db.execSQL(
                    "ALTER TABLE Users ADD COLUMN location TEXT NOT NULL DEFAULT ''"
                )

                db.execSQL(
                    "ALTER TABLE Users ADD COLUMN budgetAmount REAL NOT NULL DEFAULT 45"
                )

                db.execSQL(
                    "ALTER TABLE Users ADD COLUMN productPreference TEXT NOT NULL DEFAULT 'BOTH'"
                )
            }
        }

        fun getInstance(context: Context): AppDatabase {

            return instance ?: synchronized(this) {

                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "dermax.db"
                )
                    .addMigrations(
                        MIGRATION_1_2,
                        Migrations.MIGRATION_2_3,
                        Migrations.MIGRATION_3_4,
                        Migrations.MIGRATION_4_5,
                        Migrations.MIGRATION_5_6
                    )
                    .addCallback(object : Callback() {

                        override fun onCreate(db: SupportSQLiteDatabase) {
                            SampleData.statements.forEach {
                                db.execSQL(it)
                            }
                            // Connect the demo products to their ingredients
                            IngredientBackfill.linkProductsFromText(db)
                        }

                    })
                    .build()
                    .also {
                        instance = it
                    }
            }
        }
    }
}