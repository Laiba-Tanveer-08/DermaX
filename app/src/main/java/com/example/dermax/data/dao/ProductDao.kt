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

    // My Products screen: only products the user owns
    @Query("SELECT * FROM Products WHERE userId = :userId AND status = 'OWNED' ORDER BY name")
    suspend fun getForUser(userId: Long): List<Product>

    // Routine, recommendations and the assistant: everything the user has or has chosen to buy.
    // (OWNED = typed in, SCANNED = label scanned, PLANNED = picked on the Recommend screen)
    @Query(
        "SELECT * FROM Products WHERE userId = :userId " +
                "AND status IN ('OWNED', 'SCANNED', 'PLANNED') ORDER BY name"
    )
    suspend fun getForRoutine(userId: Long): List<Product>

    // Every status together
    @Query("SELECT * FROM Products WHERE userId = :userId ORDER BY name")
    suspend fun getAllForUser(userId: Long): List<Product>

    // status = OWNED / SCANNED / RECOMMENDED
    @Query("SELECT * FROM Products WHERE userId = :userId AND status = :status ORDER BY name")
    suspend fun getByStatus(userId: Long, status: String): List<Product>

    @Query("SELECT * FROM Products WHERE id = :id")
    suspend fun getById(id: Long): Product?

    // Delete button on a My Products card
    @Query("DELETE FROM Products WHERE id = :id")
    suspend fun deleteById(id: Long)

    // Duplicate check used by the Product Scan screen (same name, ignoring upper/lower case).
    // RECOMMENDED rows are ignored because they are suggestions, not products the user saved.
    @Query(
        "SELECT * FROM Products WHERE userId = :userId AND status != 'RECOMMENDED' " +
                "AND LOWER(name) = LOWER(:name) LIMIT 1"
    )
    suspend fun findByName(userId: Long, name: String): Product?
}
