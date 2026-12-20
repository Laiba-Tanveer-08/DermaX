package com.example.dermax

import com.example.dermax.ai.RoutineGenerator
import com.example.dermax.data.Db
import com.example.dermax.data.entity.Product
import com.example.dermax.data.entity.User
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RoutineGeneratorTest {

    private val user = User(
        id = 1, name = "Demo", ageGroup = "18-24", skinType = "Combination",
        concerns = "Acne,Dark spots", budget = "Medium", sensitivities = ""
    )

    private val products = listOf(
        Product(1, 1, "Clarifying Cleanser", "B", "Cleanser", "Salicylic Acid,Glycerin"),
        Product(2, 1, "Night Renewal Serum", "B", "Serum", "Retinol"),
        Product(3, 1, "Exfoliating Toner", "B", "Toner", "Glycolic Acid")
    )

    private val generator = RoutineGenerator()

    @Test
    fun morningEndsWithSunscreenAndHasNoActives() {
        val morning = generator.generate(user, products).filter { it.type == Db.MORNING }
        assertTrue(morning.last().productName.contains("Sunscreen"))
        assertTrue(morning.none { it.productName == "Night Renewal Serum" })
        assertTrue(morning.none { it.productName == "Exfoliating Toner" })
    }

    @Test
    fun activesNeverShareANight() {
        val activeSteps = generator.generate(user, products)
            .filter { it.type == Db.NIGHT && it.days != Db.DAILY }
        assertEquals(2, activeSteps.size)
        val allDays = activeSteps.flatMap { it.days.split(",") }
        assertEquals(allDays.size, allDays.toSet().size)
    }

    @Test
    fun retinolGetsThreeNightsPerWeek() {
        val retinol = generator.generate(user, products).first { it.productName == "Night Renewal Serum" }
        assertEquals("MON,WED,FRI", retinol.days)
        assertEquals("3x per week", retinol.frequency)
    }

    @Test
    fun sensitiveUserNeverGetsRetinol() {
        val sensitive = user.copy(sensitivities = "Retinol")
        val routine = generator.generate(sensitive, products)
        assertTrue(routine.none { it.productName == "Night Renewal Serum" })
    }

    @Test
    fun missingProductsAreMarkedAsSuggested() {
        val routine = generator.generate(user, emptyList())
        assertTrue(routine.all { it.productName.contains("(suggested)") })
        assertTrue(routine.all { it.productId == null })
    }

    @Test
    fun ownedProductIsLinkedToItsStep() {
        val cleanser = generator.generate(user, products)
            .first { it.type == Db.MORNING && it.category == "Cleanser" }
        assertEquals(1L, cleanser.productId)
        assertEquals("08:00", cleanser.time)
    }

    @Test
    fun productMarkedReplaceIsLeftOutOfTheRoutine() {
        val bad = Product(
            userId = 1, name = "Bad Cleanser", brand = "B", category = "Cleanser",
            ingredients = "Glycerin", verdict = Db.REPLACE
        )
        val routine = generator.generate(user, listOf(bad))
        assertTrue(routine.none { it.productName == "Bad Cleanser" })
    }

    @Test
    fun plannedProductIsInTheRoutineAndMarkedAsToBuy() {
        val planned = Product(
            id = 9, userId = 1, name = "New Cleanser", brand = "B", category = "Cleanser",
            ingredients = "Glycerin", status = Db.PLANNED
        )
        val step = generator.generate(user, listOf(planned)).first { it.productName == "New Cleanser" }
        assertTrue(step.reason.contains("still need to buy"))
    }
}