package com.example.dermax.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.dermax.data.dao.UserDao
import com.example.dermax.data.dao.SkinScanDao
import com.example.dermax.data.dao.ProductDao
import com.example.dermax.data.dao.IngredientDao
import com.example.dermax.data.dao.RoutineDao
import com.example.dermax.data.dao.ChatHistoryDao
import com.example.dermax.data.entity.User
import com.example.dermax.data.entity.SkinScan
import com.example.dermax.data.entity.Product
import com.example.dermax.data.entity.Ingredient
import com.example.dermax.data.entity.Routine
import com.example.dermax.data.entity.ChatHistory

@Database(
    entities = [User::class, SkinScan::class, Product::class, Ingredient::class, Routine::class, ChatHistory::class],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun userDao(): UserDao
    abstract fun skinScanDao(): SkinScanDao
    abstract fun productDao(): ProductDao
    abstract fun ingredientDao(): IngredientDao
    abstract fun routineDao(): RoutineDao
    abstract fun chatHistoryDao(): ChatHistoryDao

    companion object {
        @Volatile
        private var instance: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext, AppDatabase::class.java, "dermax.db"
                )
                    .addCallback(object : Callback() {
                        // Adds demo rows once, when the database is first created.
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            SampleData.statements.forEach { db.execSQL(it) }
                        }
                    })
                    .build()
                    .also { instance = it }
            }
    }
}
