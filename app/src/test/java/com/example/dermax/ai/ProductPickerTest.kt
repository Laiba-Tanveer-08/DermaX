package com.example.dermax.ai

import com.example.dermax.data.Db
import com.example.dermax.data.entity.Product
import com.example.dermax.data.entity.User
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProductPickerTest {

    private val picker = ProductPicker()

    private fun user(
        concerns: String = "Acne",
        sensitivities: String = "",
        budget: Float = 10000f
    ) = User(
        id = 1, name = "Demo", skinType = "Combination", concerns = concerns,
        sensitivities = sensitivities, budgetAmount = budget
    )

    private fun product(name: String, category: String, ingredients: String) =
        Product(userId = 1, name = name, brand = "B", category = category, ingredients = ingredients)

    private fun allPicks(sections: List<PickSection>) = sections.flatMap { it.picks }

    @Test
    fun localOnlyNeverShowsInternationalProducts() {
        val picks = allPicks(picker.pick(user(), "Acne", emptyList(), Db.LOCAL))
        assertTrue(picks.isNotEmpty())
        assertTrue(picks.all { it.product.origin == Db.LOCAL })
    }

    @Test
    fun internationalOnlyNeverShowsLocalProducts() {
        val picks = allPicks(picker.pick(user(), "Acne", emptyList(), Db.INTERNATIONAL))
        assertTrue(picks.isNotEmpty())
        assertTrue(picks.all { it.product.origin == Db.INTERNATIONAL })
    }

    @Test
    fun sectionWithoutALocalProductSaysSoInsteadOfBeingHidden() {
        val sections = picker.pick(user(), "Acne", emptyList(), Db.LOCAL)
        val moisturizer = sections.first { it.title.contains("Moisturizer") }
        assertTrue(moisturizer.picks.isEmpty())
        assertTrue(moisturizer.emptyMessage.contains("Look for"))
    }

    @Test
    fun neverSuggestsAnIngredientTheUserReactsTo() {
        val picks = allPicks(picker.pick(user(sensitivities = "Niacinamide"), "Acne", emptyList(), Db.BOTH))
        assertTrue(picks.none { p -> p.product.keyIngredients.any { it.contains("Niacinamide", true) } })
    }

    @Test
    fun skipsBasicsTheShelfAlreadyHas() {
        val shelf = listOf(
            product("C", "Cleanser", "Glycerin"),
            product("S", "Sunscreen", "Zinc Oxide")
        )
        val titles = picker.pick(user(), "Acne", shelf, Db.BOTH).map { it.title }
        assertFalse(titles.any { it.contains("Cleanser") })
        assertFalse(titles.any { it.contains("Sunscreen") })
        assertTrue(titles.any { it.contains("Moisturizer") })
    }

    @Test
    fun firstSectionIsTheChosenConcern() {
        val sections = picker.pick(user(concerns = "Dark spots"), "Dark spots", emptyList(), Db.BOTH)
        assertEquals("For Dark spots", sections.first().title)
        assertTrue(sections.first().picks.all { "Dark spots" in it.product.helpsWith })
    }

    @Test
    fun smallBudgetStaysInsideTierOneWhenPossible() {
        val sections = picker.pick(user(budget = 3000f), "Acne", emptyList(), Db.BOTH)
        val concernPicks = sections.first().picks
        assertTrue(concernPicks.all { it.product.priceTier == 1 && !it.overBudget })
    }

    @Test
    fun whenEverythingIsAboveTheBudgetTheCheapestIsShownAndMarked() {
        val sections = picker.pick(user(budget = 3000f), "Acne", emptyList(), Db.INTERNATIONAL)
        val sunscreen = sections.first { it.title.contains("Sunscreen") }
        assertEquals(1, sunscreen.picks.size)
        assertTrue(sunscreen.picks.first().overBudget)
    }

    @Test
    fun budgetTiers() {
        assertEquals(1, picker.maxTierFor(3000f))
        assertEquals(2, picker.maxTierFor(10000f))
        assertEquals(3, picker.maxTierFor(25000f))
    }

    @Test
    fun everyCatalogProductUsesAKnownCategoryAndConcern() {
        ProductCatalog.all.forEach { p ->
            assertTrue(p.name, p.category in Db.PRODUCT_CATEGORIES)
            assertTrue(p.name, p.helpsWith.all { it in Db.CONCERNS })
            assertTrue(p.name, p.priceTier in 1..3)
            assertTrue(p.name, p.origin == Db.LOCAL || p.origin == Db.INTERNATIONAL)
        }
        assertEquals(ProductCatalog.all.size, ProductCatalog.all.map { it.id }.toSet().size)
    }
}
