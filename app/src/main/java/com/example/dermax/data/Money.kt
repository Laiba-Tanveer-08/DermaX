package com.example.dermax.data

import java.util.Locale

/**
 * The app is made for Pakistan, so every amount is in Pakistani rupees.
 * Amounts are stored as plain numbers (Users.budgetAmount); this is the one place that turns
 * them into text, so "Rs" is never typed by hand in a screen.
 */
object Money {

    // Budget slider (Rs per month)
    const val BUDGET_MIN = 1000f
    const val BUDGET_MAX = 50000f
    const val BUDGET_STEP = 500f

    // The three tiers on the budget screen
    const val TIER_ESSENTIAL = 5000f
    const val TIER_BALANCED = 10000f
    const val TIER_CLINICAL = 25000f

    // Products are grouped by price level: 1 = budget-friendly, 2 = mid-range, 3 = premium
    const val TIER_1_BELOW = 6000f
    const val TIER_2_BELOW = 15000f

    /** 10000 -> "Rs 10,000" */
    fun rs(amount: Int): String = "Rs " + String.format(Locale.US, "%,d", amount)

    fun rs(amount: Float): String = rs(amount.toInt())

    /** The text saved in Users.budget, e.g. "Rs 10,000/mo" */
    fun perMonth(amount: Float): String = rs(amount) + "/mo"

    /** Words for a price level (see ProductCatalog.priceTier). */
    fun tierWord(priceTier: Int): String = when (priceTier) {
        1 -> "Budget-friendly"
        2 -> "Mid-range"
        else -> "Premium"
    }
}
