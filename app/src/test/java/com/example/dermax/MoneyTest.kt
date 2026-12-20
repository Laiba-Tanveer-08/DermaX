package com.example.dermax

import com.example.dermax.data.Money
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MoneyTest {
    @Test
    fun amountsAreShownInRupees() {
        assertEquals("Rs 10,000", Money.rs(10000))
        assertEquals("Rs 500", Money.rs(500f))
        assertEquals("Rs 25,000/mo", Money.perMonth(25000f))
    }

    @Test
    fun budgetTiersAreValidSliderValues() {
        // Slider.setValue throws if the value is not valueFrom + n * stepSize
        listOf(Money.TIER_ESSENTIAL, Money.TIER_BALANCED, Money.TIER_CLINICAL).forEach {
            assertTrue((it - Money.BUDGET_MIN) % Money.BUDGET_STEP == 0f)
            assertTrue(it in Money.BUDGET_MIN..Money.BUDGET_MAX)
        }
    }

    @Test
    fun priceLevelsHaveWords() {
        assertEquals("Budget-friendly", Money.tierWord(1))
        assertEquals("Mid-range", Money.tierWord(2))
        assertEquals("Premium", Money.tierWord(3))
    }
}
