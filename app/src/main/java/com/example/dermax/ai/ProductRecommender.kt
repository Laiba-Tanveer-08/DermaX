package com.example.dermax.ai

import com.example.dermax.data.entity.Product
import com.example.dermax.data.entity.SkinScan
import com.example.dermax.data.entity.User

/**
 * One suggestion shown under "Recommended Additions" on the Routine screen.
 * It names a CATEGORY and the ingredients to look for. It never names a brand.
 */
data class Recommendation(
    val category: String,       // one of Db.PRODUCT_CATEGORIES
    val title: String,          // e.g. "Niacinamide or Vitamin C serum"
    val lookFor: String,        // key ingredients to look for on the label
    val reason: String,         // why it is suggested for THIS user
    val priority: Int           // 1 = most important
)

/**
 * Suggests product categories the user is missing, based on:
 *  - the profile (skin type, concerns, sensitivities)
 *  - the latest scan numbers (acne, redness, pigmentation, hydration, pores)
 *  - the products the user already owns
 *
 * Rules:
 *  1. Basics first: cleanser, sunscreen, moisturizer.
 *  2. Then one gentle product per concern.
 *  3. Never suggest strong actives (retinol, glycolic acid, benzoyl peroxide).
 *  4. Never suggest an ingredient the user said they react to.
 *  5. Never suggest an ingredient the user already owns.
 *
 * Pure Kotlin (no Android classes), so it can be unit tested on the computer.
 */
class ProductRecommender {

    private data class Candidate(
        val category: String,
        val title: String,
        val lookFor: List<String>,        // used for the label text AND for the checks below
        val reason: String,
        val priority: Int,
        val alreadyCovered: Boolean       // true if the user already owns something that does this job
    )

    fun recommend(
        user: User,
        latestScan: SkinScan?,
        owned: List<Product>,
        max: Int = 3
    ): List<Recommendation> {
        val concerns = user.concerns.split(",").map { it.trim().lowercase() }.filter { it.isNotEmpty() }
        fun concern(vararg names: String) = names.any { n -> concerns.any { it == n.lowercase() } }

        val acneHigh = concern("acne", "blackheads", "comedones", "whiteheads") ||
                (latestScan?.acne ?: 0) >= 55
        val spotsHigh = concern("dark spots") || (latestScan?.pigmentation ?: 0) >= 55
        val drynessHigh = concern("dryness & barrier") ||
                (latestScan != null && latestScan.hydration in 1..44) ||
                (latestScan?.redness ?: 0) >= 55
        val textureHigh = concern("skin texture") ||
                ((latestScan?.pores ?: 0) >= 60 && !acneHigh)
        val sensitiveSkin = user.skinType.equals("sensitive", ignoreCase = true) ||
                (latestScan?.redness ?: 0) >= 55

        fun owns(vararg ingredients: String) =
            owned.any { p -> ingredients.any { p.ingredients.contains(it, ignoreCase = true) } }

        fun ownsCategory(category: String) =
            owned.any { it.category.equals(category, ignoreCase = true) }

        val candidates = mutableListOf<Candidate>()

        // ---- 1. Basics ----
        candidates += Candidate(
            "Cleanser", "Gentle cleanser", cleanserIngredients(user.skinType),
            "A gentle cleanser is the base of every routine. " + cleanserWhy(user.skinType),
            1, ownsCategory("Cleanser")
        )
        candidates += Candidate(
            "Sunscreen", "Sunscreen SPF 30 or higher", listOf("Zinc Oxide", "Titanium Dioxide"),
            if (spotsHigh) "Sun makes dark spots darker, so daily sunscreen matters most for your concerns."
            else "Daily sunscreen protects your skin and makes every other product work better.",
            1, ownsCategory("Sunscreen")
        )
        candidates += Candidate(
            "Moisturizer", "Light moisturizer", moisturizerIngredients(user.skinType),
            moisturizerWhy(user.skinType),
            2, ownsCategory("Moisturizer")
        )

        // ---- 2. One gentle product per concern ----
        if (spotsHigh) {
            candidates += Candidate(
                "Serum", "Niacinamide or Vitamin C serum",
                listOf("Niacinamide", "Vitamin C"),
                "Helps fade dark spots and even out skin tone.",
                3, owns("Niacinamide", "Ascorbic Acid", "Vitamin C")
            )
        }
        if (acneHigh) {
            if (sensitiveSkin) {
                // Azelaic acid is gentler than salicylic acid for reactive skin.
                candidates += Candidate(
                    "Serum", "Azelaic acid serum", listOf("Azelaic Acid"),
                    "A gentler option for breakouts and redness on reactive skin.",
                    3, owns("Azelaic Acid")
                )
            } else {
                candidates += Candidate(
                    "Toner", "Salicylic acid (BHA) toner or serum", listOf("Salicylic Acid"),
                    "Clears oil and dead skin from pores, which helps blackheads and breakouts.",
                    3, owns("Salicylic Acid")
                )
            }
        }
        if (drynessHigh) {
            candidates += Candidate(
                "Serum", "Hydrating serum", listOf("Hyaluronic Acid", "Glycerin", "Panthenol"),
                "Adds water to skin that looks dry or irritated, and supports the skin barrier.",
                3, owns("Hyaluronic Acid", "Panthenol")
            )
        }
        if (textureHigh) {
            candidates += Candidate(
                "Toner", "Gentle exfoliating toner", listOf("Lactic Acid", "PHA", "Gluconolactone"),
                "A mild exfoliant that smooths rough texture without the sting of stronger acids.",
                4, owns("Lactic Acid", "Gluconolactone", "Glycolic Acid", "Salicylic Acid", "Mandelic Acid")
            )
        }

        // ---- 3. Filter: skip what is covered or what the user reacts to ----
        val reactsTo = user.sensitivities.split(",").map { it.trim() }.filter { it.isNotEmpty() }

        return candidates
            .filter { !it.alreadyCovered }
            .map { c -> c.copy(lookFor = c.lookFor.filter { ing -> !reactsTo.any { sens -> clash(ing, sens) } }) }
            // A basic product is still needed even if every ingredient we would name is a trigger.
            // For a concern product with nothing safe left to suggest, drop it.
            .map { c -> if (c.lookFor.isEmpty() && c.priority <= 2) c.copy(lookFor = listOf("Fragrance-free", "Gentle formula")) else c }
            .filter { it.lookFor.isNotEmpty() }
            .sortedBy { it.priority }   // sortedBy is stable: equal priorities keep the order above
            .take(max)
            .map {
                Recommendation(
                    category = it.category,
                    title = it.title,
                    lookFor = it.lookFor.joinToString(", "),
                    reason = it.reason,
                    priority = it.priority
                )
            }
    }

    // "Fragrance" vs "Zinc Oxide" -> false. "salicylic acid" vs "Salicylic Acid" -> true.
    private fun clash(ingredient: String, sensitivity: String): Boolean =
        ingredient.contains(sensitivity, ignoreCase = true) ||
                sensitivity.contains(ingredient, ignoreCase = true)

    private fun cleanserIngredients(skinType: String) = when (skinType.lowercase()) {
        "dry", "sensitive" -> listOf("Glycerin", "Ceramides")
        "oily" -> listOf("Glycerin", "Zinc PCA")
        else -> listOf("Glycerin")
    }

    private fun cleanserWhy(skinType: String) = when (skinType.lowercase()) {
        "dry", "sensitive" -> "Choose a creamy, fragrance-free one that does not strip moisture."
        "oily" -> "Choose a gel or foaming one that removes oil without squeaky-dry skin."
        else -> "Choose a gel or lotion one that cleans without drying."
    }

    private fun moisturizerIngredients(skinType: String) = when (skinType.lowercase()) {
        "dry", "sensitive" -> listOf("Ceramides", "Hyaluronic Acid", "Squalane")
        "oily" -> listOf("Hyaluronic Acid", "Niacinamide")
        else -> listOf("Hyaluronic Acid", "Ceramides")
    }

    private fun moisturizerWhy(skinType: String) = when (skinType.lowercase()) {
        "dry", "sensitive" -> "Locks in moisture and repairs the skin barrier."
        "oily" -> "Even oily skin needs hydration. Pick an oil-free gel that will not clog pores."
        else -> "Keeps skin hydrated and balanced."
    }
}
