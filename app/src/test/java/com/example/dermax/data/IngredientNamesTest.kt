package com.example.dermax.data

import org.junit.Assert.assertEquals
import org.junit.Test

/** Runs on your computer (no phone needed): Android Studio -> right-click -> Run. */
class IngredientNamesTest {

    @Test
    fun sameIngredient_differentSpelling_sameKey() {
        val key = IngredientNames.key("Niacinamide")
        assertEquals(key, IngredientNames.key("  NIACINAMIDE "))
        assertEquals(key, IngredientNames.key("Niacinamide 5%"))
        assertEquals(key, IngredientNames.key("Niacinamide (Vitamin B3, Nicotinamide)"))
    }

    @Test
    fun differentIngredients_differentKeys() {
        assert(IngredientNames.key("Glycolic Acid") != IngredientNames.key("Salicylic Acid"))
        assert(IngredientNames.key("Cetyl Alcohol") != IngredientNames.key("Alcohol"))
    }

    @Test
    fun bracketOnlyLabel_isNotEmpty() {
        assertEquals("(water)", IngredientNames.key("(Water)"))
    }

    @Test
    fun displayName_titleCasesShoutingLabels() {
        assertEquals("Sodium Hyaluronate", IngredientNames.displayName("SODIUM HYALURONATE"))
        assertEquals("Aqua", IngredientNames.displayName("Aqua (Water)"))
        assertEquals("PCA", IngredientNames.displayName("PCA")) // 3 letters or fewer stay as typed
    }

    @Test
    fun cleanList_removesDuplicatesAndBlanks_keepsOrder() {
        val result = IngredientNames.cleanList(
            listOf("Aqua", "  ", "Glycerin", "AQUA", "Niacinamide 5%", "niacinamide")
        )
        assertEquals(listOf("Aqua", "Glycerin", "Niacinamide 5%"), result)
    }
}
