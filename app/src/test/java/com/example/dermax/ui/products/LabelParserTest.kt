package com.example.dermax.ui.products

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LabelParserTest {

    @Test
    fun clearLabel_withHeadingAndStopWords() {
        val r = LabelParser.parse(
            "Dermive Barrier Repair Moisturizer is formulated with ceramides.\nNET WT 50 g\n" +
                    "Ingredients: Aqua, Glycerin, Niacinamide (Vitamin B3, Nicotinamide), Ceramide NP,\n" +
                    "Phenoxyethanol.\nDirections: Apply twice daily."
        )
        assertEquals("Dermive Barrier Repair Moisturizer", r.name)
        assertTrue(r.headingFound)
        assertEquals(
            listOf("Aqua", "Glycerin", "Niacinamide (Vitamin B3, Nicotinamide)", "Ceramide NP", "Phenoxyethanol"),
            r.ingredients
        )
    }

    @Test
    fun headingWithoutColon_andOcrTypo() {
        val a = LabelParser.parse("GlowBoost Serum\nINGREDIENTS\nWater, Niacinamide, Zinc PCA,\nPanthenol")
        assertEquals(listOf("Water", "Niacinamide", "Zinc PCA", "Panthenol"), a.ingredients)

        val b = LabelParser.parse("Calm Cleanser\nlngredients: Aqua, Glycerin, Parfum")
        assertEquals(listOf("Aqua", "Glycerin", "Parfum"), b.ingredients)
    }

    @Test
    fun noHeading_listIsGuessedAndFlagged() {
        val r = LabelParser.parse("Daily Moisturizer\nHydrates all day\nAqua, Glycerin, Squalane, Dimethicone,\nShea Butter, Parfum")
        assertFalse(r.headingFound)
        assertEquals(6, r.ingredients.size)
        assertEquals("Daily Moisturizer", r.name)
    }

    @Test
    fun noIngredients_returnsEmpty() {
        val r = LabelParser.parse("Hello world\nBuy now")
        assertTrue(r.ingredients.isEmpty())
        assertNull(LabelParser.parse("   ").name)
    }
}
