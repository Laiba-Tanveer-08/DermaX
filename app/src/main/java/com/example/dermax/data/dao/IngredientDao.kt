package com.example.dermax.data.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.dermax.data.entity.Ingredient

@Dao
interface IngredientDao {
    @Insert
    suspend fun insert(item: Ingredient): Long

    // Returns -1 (and inserts nothing) when an ingredient with the same normalizedName exists.
    // ProductRepository uses this so two scans can never create the same ingredient twice.
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfNew(item: Ingredient): Long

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

    // Look up by the lower-case key made by IngredientNames.key()
    @Query("SELECT * FROM Ingredients WHERE normalizedName = :key LIMIT 1")
    suspend fun findByKey(key: String): Ingredient?

    @Query("SELECT * FROM Ingredients WHERE id = :id")
    suspend fun getById(id: Long): Ingredient?

    @Query("SELECT COUNT(*) FROM Ingredients")
    suspend fun count(): Int
}
