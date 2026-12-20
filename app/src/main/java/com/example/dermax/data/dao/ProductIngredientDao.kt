package com.example.dermax.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.dermax.data.entity.Product
import com.example.dermax.data.entity.ProductIngredient
import com.example.dermax.data.model.ProductIngredientRow

/**
 * Works with the ProductIngredients junction table.
 * Do not call this directly from screens: use ProductRepository, which wraps
 * the writes in one transaction.
 */
@Dao
interface ProductIngredientDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(links: List<ProductIngredient>)

    @Query("DELETE FROM ProductIngredients WHERE productId = :productId")
    suspend fun deleteForProduct(productId: Long)

    // All ingredients of one product, in label order
    @Query(
        "SELECT pi.productId AS productId, pi.ingredientId AS ingredientId, i.name AS name, " +
                "pi.labelName AS labelName, pi.position AS position, i.purpose AS purpose, " +
                "i.precautions AS precautions, i.isIrritant AS isIrritant " +
                "FROM ProductIngredients pi " +
                "INNER JOIN Ingredients i ON i.id = pi.ingredientId " +
                "WHERE pi.productId = :productId ORDER BY pi.position"
    )
    suspend fun getForProduct(productId: Long): List<ProductIngredientRow>

    // Ingredients of every saved product of a user (RECOMMENDED suggestions are not included)
    @Query(
        "SELECT pi.productId AS productId, pi.ingredientId AS ingredientId, i.name AS name, " +
                "pi.labelName AS labelName, pi.position AS position, i.purpose AS purpose, " +
                "i.precautions AS precautions, i.isIrritant AS isIrritant " +
                "FROM ProductIngredients pi " +
                "INNER JOIN Ingredients i ON i.id = pi.ingredientId " +
                "INNER JOIN Products p ON p.id = pi.productId " +
                "WHERE p.userId = :userId AND p.status NOT IN ('RECOMMENDED', 'PLANNED') " +
                "ORDER BY pi.productId, pi.position"
    )
    suspend fun getRowsForUser(userId: Long): List<ProductIngredientRow>

    // Products that contain one ingredient (by Ingredients.id)
    @Query(
        "SELECT p.* FROM Products p " +
                "INNER JOIN ProductIngredients pi ON pi.productId = p.id " +
                "WHERE pi.ingredientId = :ingredientId AND p.userId = :userId " +
                "AND p.status NOT IN ('RECOMMENDED', 'PLANNED') ORDER BY p.name"
    )
    suspend fun getProductsWithIngredient(userId: Long, ingredientId: Long): List<Product>

    // Products that contain one ingredient (by the lower-case key of its name)
    @Query(
        "SELECT p.* FROM Products p " +
                "INNER JOIN ProductIngredients pi ON pi.productId = p.id " +
                "INNER JOIN Ingredients i ON i.id = pi.ingredientId " +
                "WHERE i.normalizedName = :key AND p.userId = :userId " +
                "AND p.status NOT IN ('RECOMMENDED', 'PLANNED') ORDER BY p.name"
    )
    suspend fun getProductsWithIngredientKey(userId: Long, key: String): List<Product>

    @Query("SELECT COUNT(*) FROM ProductIngredients WHERE productId = :productId")
    suspend fun countForProduct(productId: Long): Int

    @Query("SELECT COUNT(*) FROM ProductIngredients WHERE ingredientId = :ingredientId")
    suspend fun countForIngredient(ingredientId: Long): Int

    // Integrity checks (used by the tests): both must always be 0
    @Query("SELECT COUNT(*) FROM ProductIngredients WHERE productId NOT IN (SELECT id FROM Products)")
    suspend fun countLinksWithoutProduct(): Int

    @Query("SELECT COUNT(*) FROM ProductIngredients WHERE ingredientId NOT IN (SELECT id FROM Ingredients)")
    suspend fun countLinksWithoutIngredient(): Int
}
