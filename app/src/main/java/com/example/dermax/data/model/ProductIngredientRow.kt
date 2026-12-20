package com.example.dermax.data.model

import com.example.dermax.data.entity.Product

/**
 * One ingredient of one product, joined from ProductIngredients + Ingredients.
 * (This is a query result, not a table.)
 */
data class ProductIngredientRow(
    val productId: Long,
    val ingredientId: Long,
    val name: String,          // clean shared name, e.g. "Niacinamide"
    val labelName: String,     // as printed on this product, e.g. "Niacinamide 5%"
    val position: Int,
    val purpose: String,
    val precautions: String,
    val isIrritant: Boolean
) {
    /** The text to show / analyse: what the label said, or the clean name if that is empty. */
    val displayLabel: String
        get() = labelName.ifBlank { name }
}

/** A saved product together with its ingredients in label order. */
data class SavedProduct(
    val product: Product,
    val ingredients: List<ProductIngredientRow>
)
