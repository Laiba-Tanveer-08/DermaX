package com.example.dermax.ai

import com.example.dermax.data.Db
import com.example.dermax.data.Money
import com.example.dermax.data.entity.Product
import com.example.dermax.data.entity.User

/** One product shown on the Recommend screen. */
data class Pick(
    val product: CatalogProduct,
    val reason: String,
    val overBudget: Boolean
)

/** A group of picks with a heading, e.g. "For Acne" or "Basics you are missing: Sunscreen". */
data class PickSection(
    val title: String,
    val picks: List<Pick>,
    val emptyMessage: String
)

/**
 * Chooses products from [ProductCatalog] for ONE user.
 *
 * Uses: the concern chosen after the scan, the profile concerns, the monthly budget, the
 * Local / International / Both choice, the user's sensitivities, and what is already on
 * the shelf. Pure Kotlin (no Android classes), so it can be unit tested on the computer.
 *
 * Rules:
 *  1. Section 1: products that help the chosen concern (at most 3).
 *  2. Then one section for each basic the user is missing: cleanser, moisturizer, sunscreen.
 *  3. Never suggest an ingredient the user said they react to.
 *  4. Never suggest an ingredient the user already has on the shelf.
 *  5. Respect Local / International. If a group has no match, say so and give label advice.
 *  6. Stay inside the budget. If every match is above it, show the cheapest one, marked.
 */
class ProductPicker(private val catalog: List<CatalogProduct> = ProductCatalog.all) {

    /**
     * @param shelf products the user keeps (OWNED or SCANNED, not REPLACE).
     * @param preference Db.LOCAL, Db.INTERNATIONAL or Db.BOTH.
     */
    fun pick(
        user: User,
        targetConcern: String,
        shelf: List<Product>,
        preference: String
    ): List<PickSection> {

        val profileConcerns = user.concerns.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        val wanted = (listOf(targetConcern) + profileConcerns).filter { it.isNotBlank() }.toSet()
        val reactsTo = user.sensitivities.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        val maxTier = maxTierFor(user.budgetAmount)

        fun originOk(p: CatalogProduct) = when (preference) {
            Db.LOCAL -> p.origin == Db.LOCAL
            Db.INTERNATIONAL -> p.origin == Db.INTERNATIONAL
            else -> true
        }

        fun safe(p: CatalogProduct) =
            p.keyIngredients.none { ing -> reactsTo.any { clash(ing, it) } }

        fun alreadyHave(p: CatalogProduct) = p.keyIngredients.isNotEmpty() &&
                p.keyIngredients.all { ing ->
                    shelf.any { it.ingredients.contains(ing, ignoreCase = true) }
                }

        fun relevance(p: CatalogProduct) = p.helpsWith.count { it in wanted }

        // Best first: more useful for this user, then cheaper, then by name.
        fun ranked(list: List<CatalogProduct>) = list.sortedWith(
            compareByDescending<CatalogProduct> { relevance(it) }
                .thenBy { it.priceTier }
                .thenBy { it.name }
        )

        // Applies the budget rule to a ranked list.
        fun withBudget(list: List<CatalogProduct>, max: Int, why: (CatalogProduct) -> String): List<Pick> {
            val inside = list.filter { it.priceTier <= maxTier }
            return if (inside.isNotEmpty()) {
                inside.take(max).map { Pick(it, why(it), overBudget = false) }
            } else {
                list.sortedBy { it.priceTier }.take(1).map { Pick(it, why(it), overBudget = true) }
            }
        }

        val usable = catalog.filter { originOk(it) && safe(it) && !alreadyHave(it) }
        val sections = mutableListOf<PickSection>()
        val used = mutableSetOf<String>()

        // ---- 1. The chosen concern ----
        if (targetConcern.isNotBlank()) {
            val forConcern = ranked(usable.filter { targetConcern in it.helpsWith })
            val picks = withBudget(forConcern, 3) { "Helps with $targetConcern. ${it.note}".trim() }
            picks.forEach { used += it.product.id }
            sections += PickSection(
                title = "For $targetConcern",
                picks = picks,
                emptyMessage = "No ${originWord(preference)}product in our list yet for this. " +
                        "Look for: ${lookFor(targetConcern)}."
            )
        }

        // ---- 2. Basics the user does not have yet ----
        for (category in listOf("Cleanser", "Moisturizer", "Sunscreen")) {
            val have = shelf.any { it.category.equals(category, ignoreCase = true) }
            val alreadyPicked = sections.any { s -> s.picks.any { it.product.category == category } }
            if (have || alreadyPicked) continue

            val forBasic = ranked(usable.filter { it.category == category && it.id !in used })
            val picks = withBudget(forBasic, 2) { "You do not have a ${category.lowercase()} yet. ${it.note}".trim() }
            picks.forEach { used += it.product.id }
            sections += PickSection(
                title = "Missing basic: $category",
                picks = picks,
                emptyMessage = "No ${originWord(preference)}$category in our list yet. " +
                        "Look for: ${basicLookFor(category)}."
            )
        }
        return sections
    }

    // Budget (the monthly amount in Rs) -> the highest price tier shown.
    internal fun maxTierFor(budgetAmount: Float): Int = when {
        budgetAmount < Money.TIER_1_BELOW -> 1
        budgetAmount < Money.TIER_2_BELOW -> 2
        else -> 3
    }

    private fun originWord(preference: String) = when (preference) {
        Db.LOCAL -> "Pakistani "
        Db.INTERNATIONAL -> "international "
        else -> ""
    }

    private fun lookFor(concern: String) = when (concern) {
        "Acne" -> "salicylic acid, azelaic acid or niacinamide"
        "Blackheads", "Comedones", "Whiteheads" -> "salicylic acid (BHA)"
        "Dark spots" -> "niacinamide, vitamin C or azelaic acid, plus daily sunscreen"
        "Skin texture" -> "lactic acid, mandelic acid or PHA"
        else -> "hyaluronic acid, ceramides or panthenol"
    }

    private fun basicLookFor(category: String) = when (category) {
        "Cleanser" -> "a gentle, fragrance-free cleanser"
        "Moisturizer" -> "hyaluronic acid or ceramides"
        else -> "SPF 30 or higher"
    }

    // "Fragrance" vs "Zinc PCA" -> false. "salicylic acid" vs "Salicylic Acid" -> true.
    private fun clash(ingredient: String, sensitivity: String): Boolean =
        ingredient.contains(sensitivity, ignoreCase = true) ||
                sensitivity.contains(ingredient, ignoreCase = true)
}
