package com.example.dermax.data.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index

/**
 * Junction table: one row says "this product contains this ingredient".
 * Products and Ingredients are many-to-many (one product has many ingredients, one ingredient
 * is used by many products), so they need a table in the middle.
 *
 *  - Delete a product    -> its rows here are deleted automatically (CASCADE).
 *  - Delete an ingredient that is still used -> blocked (RESTRICT), so no product silently
 *    loses an ingredient.
 *
 * position  = order on the label (0 = first listed, the "key ingredient").
 * labelName = the text exactly as printed on this product ("Niacinamide 5%"), because the
 *             shared Ingredients row only keeps the clean name ("Niacinamide").
 */
@Entity(
    tableName = "ProductIngredients",
    primaryKeys = ["productId", "ingredientId"],
    foreignKeys = [
        ForeignKey(
            entity = Product::class,
            parentColumns = ["id"],
            childColumns = ["productId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = Ingredient::class,
            parentColumns = ["id"],
            childColumns = ["ingredientId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [Index("ingredientId")]
)
data class ProductIngredient(
    val productId: Long,
    val ingredientId: Long,

    @ColumnInfo(defaultValue = "0")
    val position: Int = 0,

    @ColumnInfo(defaultValue = "''")
    val labelName: String = ""
)
