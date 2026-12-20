package com.example.dermax.ai

import com.example.dermax.data.entity.Product
import com.example.dermax.data.entity.SkinScan
import com.example.dermax.data.entity.User
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProductRecommenderTest {

    private val recommender = ProductRecommender()

    private fun user(
        skinType: String = "Combination",
        concerns: String = "",
        sensitivities: String = ""
    ) = User(
        id = 1, name = "Demo", skinType = skinType, concerns = concerns,
        sensitivities = sensitivities
    )

    private fun product(name: String, category: String, ingredients: String) =
        Product(userId = 1, name = name, brand = "B", category = category, ingredients = ingredients)

    private fun scan(
        acne: Int = 20, redness: Int = 20, pigmentation: Int = 20, pores: Int = 30, hydration: Int = 70
    ) = SkinScan(
        userId = 1, date = "2026-12-14", acne = acne, redness = redness,
        pigmentation = pigmentation, pores = pores, hydration = hydration
    )

    private val basics = listOf(
        product("C", "Cleanser", "Glycerin"),
        product("S", "Sunscreen", "Zinc Oxide"),
        product("M", "Moisturizer", "Ceramides")
    )

    @Test
    fun basicsComeFirstWhenNothingIsOwned() {
        val recs = recommender.recommend(user(concerns = "Dark spots"), null, emptyList(), max = 3)
        assertEquals(setOf("Cleanser", "Sunscreen"), recs.take(2).map { it.category }.toSet())
        assertTrue(recs.take(2).all { it.priority == 1 })
    }

    @Test
    fun ownedCategoriesAreNotSuggestedAgain() {
        val recs = recommender.recommend(user(), null, basics, max = 5)
        assertTrue(recs.isEmpty())
    }

    @Test
    fun darkSpotConcernSuggestsNiacinamideOrVitaminCSerum() {
        val rec = recommender.recommend(user(concerns = "Dark spots"), null, basics).single()
        assertEquals("Serum", rec.category)
        assertTrue(rec.lookFor.contains("Niacinamide"))
    }

    @Test
    fun alreadyOwningNiacinamideSkipsThatSuggestion() {
        val owned = basics + product("N", "Serum", "Niacinamide")
        assertTrue(recommender.recommend(user(concerns = "Dark spots"), null, owned).isEmpty())
    }

    @Test
    fun highAcneInTheScanSuggestsSalicylicAcid() {
        val rec = recommender.recommend(user(), scan(acne = 70), basics).single()
        assertEquals("Toner", rec.category)
        assertTrue(rec.lookFor.contains("Salicylic Acid"))
    }

    @Test
    fun sensitiveSkinGetsAzelaicAcidInsteadOfSalicylic() {
        val rec = recommender.recommend(user(skinType = "Sensitive", concerns = "Acne"), null, basics).single()
        assertTrue(rec.lookFor.contains("Azelaic Acid"))
        assertFalse(rec.lookFor.contains("Salicylic"))
    }

    @Test
    fun ingredientTheUserReactsToIsNeverSuggested() {
        val recs = recommender.recommend(
            user(concerns = "Acne", sensitivities = "Salicylic Acid"), null, basics
        )
        assertTrue(recs.isEmpty())
    }

    @Test
    fun reactingToOneIngredientRemovesOnlyThatIngredient() {
        val recs = recommender.recommend(user(sensitivities = "Glycerin"), null, emptyList(), max = 5)
        val cleanser = recs.first { it.category == "Cleanser" }
        assertFalse(cleanser.lookFor.contains("Glycerin"))
    }

    @Test
    fun lowHydrationSuggestsHydratingSerum() {
        val rec = recommender.recommend(user(), scan(hydration = 40), basics).single()
        assertTrue(rec.lookFor.contains("Hyaluronic Acid"))
    }

    @Test
    fun neverSuggestsStrongActives() {
        val recs = recommender.recommend(
            user(concerns = "Acne,Dark spots,Dryness & barrier,Skin texture"),
            scan(acne = 90, redness = 80, pigmentation = 90, pores = 90, hydration = 20),
            emptyList(), max = 20
        )
        val text = recs.joinToString(" ") { it.title + " " + it.lookFor }.lowercase()
        assertFalse(text.contains("retinol"))
        assertFalse(text.contains("glycolic"))
        assertFalse(text.contains("benzoyl"))
    }

    @Test
    fun resultIsLimitedToMaxAndSortedByPriority() {
        val recs = recommender.recommend(
            user(concerns = "Acne,Dark spots,Dryness & barrier,Skin texture"), null, emptyList(), max = 2
        )
        assertEquals(2, recs.size)
        assertTrue(recs[0].priority <= recs[1].priority)
    }
}
