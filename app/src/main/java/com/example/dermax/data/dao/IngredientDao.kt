package com.example.dermax.data.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.example.dermax.data.entity.Ingredient

@Dao
interface IngredientDao {
    @Insert
    suspend fun insert(item: Ingredient): Long

    @Update
    suspend fun update(item: Ingredient)

    @Delete
    suspend fun delete(item: Ingredient)

    @Query("SELECT * FROM Ingredients ORDER BY name")
    suspend fun getAll(): List<Ingredient>

    @Query("SELECT * FROM Ingredients WHERE name LIKE '%' || :text || '%' ORDER BY name")
    suspend fun search(text: String): List<Ingredient>

    // Product Scan: look up one ingredient by its exact name
    @Query("SELECT * FROM Ingredients WHERE name = :name COLLATE NOCASE LIMIT 1")
    suspend fun findByName(name: String): Ingredient?
}
