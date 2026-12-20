package com.example.dermax.data.repository

import android.content.Context
import androidx.room.withTransaction
import com.example.dermax.data.AppDatabase
import com.example.dermax.data.Db
import com.example.dermax.data.IngredientNames
import com.example.dermax.data.entity.Ingredient
import com.example.dermax.data.entity.Product
import com.example.dermax.data.entity.ProductIngredient
import com.example.dermax.data.model.ProductIngredientRow
import com.example.dermax.data.model.SavedProduct

/**
 * The one place that saves products together with their ingredients.
 *
 * Every write runs inside ONE database transaction: either the product, its ingredient rows
 * and its links are all saved, or nothing is (no half-saved products).
 *
 * Rules:
 *  - an ingredient name is stored once in Ingredients and reused (matched by IngredientNames.key)
 *  - ProductIngredients is the source of truth for "which ingredients does this product have"
 *  - Products.ingredients (comma separated text) is kept in sync for the older screens
 */
class ProductRepository(private val db: AppDatabase) {

    private val productDao = db.productDao()
    private val ingredientDao = db.ingredientDao()
    private val linkDao = db.productIngredientDao()

    // ------------------------------------------------------------------
    // Write
    // ------------------------------------------------------------------

    /**
     * Inserts the product (id == 0) or updates it (id != 0) and replaces its ingredient links.
     * Returns the product id.
     */
    suspend fun saveProduct(product: Product, ingredientLabels: List<String>): Long =
        db.withTransaction {

            val labels = IngredientNames.cleanList(ingredientLabels)
            val toStore = product.copy(ingredients = labels.joinToString(","))

            val productId = if (toStore.id == 0L) {
                productDao.insert(toStore)
            } else {
                productDao.update(toStore)
                toStore.id
            }

            writeLinks(productId, labels)
            productId
        }

    /** Replaces the ingredients of an existing product (updating its associations). */
    suspend fun setIngredients(productId: Long, ingredientLabels: List<String>) {
        db.withTransaction {
            val product = productDao.getById(productId)
            if (product != null) {
                val labels = IngredientNames.cleanList(ingredientLabels)
                productDao.update(product.copy(ingredients = labels.joinToString(",")))
                writeLinks(productId, labels)
            }
        }
    }

    /**
     * Deletes a product. Its ingredient links are removed with it.
     * The Ingredients rows stay (they are shared and may belong to other products).
     */
    suspend fun deleteProduct(productId: Long) {
        db.withTransaction {
            linkDao.deleteForProduct(productId)
            productDao.deleteById(productId)
        }
    }

    // ------------------------------------------------------------------
    // Read
    // ------------------------------------------------------------------

    /** All ingredients of one product in label order. */
    suspend fun getIngredients(productId: Long): List<ProductIngredientRow> =
        linkDao.getForProduct(productId)

    /** Products of this user that contain an ingredient, found by name (any capital letters, %, brackets). */
    suspend fun getProductsContaining(userId: Long, ingredientName: String): List<Product> =
        linkDao.getProductsWithIngredientKey(userId, IngredientNames.key(ingredientName))

    suspend fun getProductsContaining(userId: Long, ingredientId: Long): List<Product> =
        linkDao.getProductsWithIngredient(userId, ingredientId)

    /**
     * Every product on the user's shelf (OWNED and SCANNED, not RECOMMENDED or PLANNED) with its ingredients.
     * Pass excludeProductId to leave out the product you are comparing against.
     */
    suspend fun getSavedProducts(userId: Long, excludeProductId: Long? = null): List<SavedProduct> {

        val products = productDao.getAllForUser(userId)
            .filter {
                it.status != Db.RECOMMENDED && it.status != Db.PLANNED && it.id != excludeProductId
            }

        val rowsByProduct = linkDao.getRowsForUser(userId).groupBy { it.productId }

        return products.map { SavedProduct(it, rowsByProduct[it.id].orEmpty()) }
    }

    /** One saved product with its ingredients, or null. */
    suspend fun getSavedProduct(productId: Long): SavedProduct? {
        val product = productDao.getById(productId) ?: return null
        return SavedProduct(product, linkDao.getForProduct(productId))
    }

    // ------------------------------------------------------------------
    // Inside the transaction
    // ------------------------------------------------------------------

    private suspend fun writeLinks(productId: Long, labels: List<String>) {

        linkDao.deleteForProduct(productId)

        val links = labels.mapIndexed { index, label ->
            ProductIngredient(
                productId = productId,
                ingredientId = findOrCreateIngredient(label),
                position = index,
                labelName = label
            )
        }

        linkDao.insertAll(links)
    }

    /** Re-uses the existing ingredient with the same key, or creates a new one. */
    private suspend fun findOrCreateIngredient(label: String): Long {

        val key = IngredientNames.key(label)

        ingredientDao.findByKey(key)?.let { return it.id }

        val newId = ingredientDao.insertIfNew(
            Ingredient(
                name = IngredientNames.displayName(label),
                purpose = "",
                precautions = "",
                conflictsWith = "",
                normalizedName = key
            )
        )

        // -1 means another row with this key appeared in the meantime: use that one
        return if (newId != -1L) newId else ingredientDao.findByKey(key)!!.id
    }

    companion object {
        fun from(context: Context): ProductRepository =
            ProductRepository(AppDatabase.getInstance(context.applicationContext))
    }
}
