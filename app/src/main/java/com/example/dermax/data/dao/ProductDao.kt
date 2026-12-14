package com.example.dermax.data.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.example.dermax.data.entity.Product

@Dao
interface ProductDao {
    @Insert
    suspend fun insert(item: Product): Long

    @Update
    suspend fun update(item: Product)

    @Delete
    suspend fun delete(item: Product)

    @Query("SELECT * FROM Products WHERE userId = :userId ORDER BY name")
    suspend fun getForUser(userId: Long): List<Product>
}
