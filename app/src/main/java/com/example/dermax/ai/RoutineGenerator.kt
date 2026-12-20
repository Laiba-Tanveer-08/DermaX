package com.example.dermax.ai

import com.example.dermax.data.Db
import com.example.dermax.data.entity.Product
import com.example.dermax.data.entity.Routine
import com.example.dermax.data.entity.User

class RoutineGenerator {

    private data class Step(
        val category: String,
        val product: Product?,
        val suggestedName: String,
        val reason: String,
        val frequency: String = "Daily",
        val days: String = Db.DAILY
    )

    // Strong actives, most important first. Only ONE is used on any given night.
    private val actives = listOf("Retinol", "Glycolic Acid", "Salicylic Acid", "Benzoyl Peroxide", "Lactic Acid")

    // Fixed nights for each active. The nights never overlap, so strong products never meet.
    private val nightSlots = listOf(
        "MON,WED,FRI" to "3x per week",
        "TUE,SAT" to "2x per week",
        "THU,SUN" to "2x per week"
    )

    /**
     * Builds the morning and night routine for a user.
     * Pass the products the user has or plans to buy (ProductDao.getForRoutine).
     * Products marked REPLACE (by the shelf check) or that contain a sensitivity are left out.
     * targetConcern = the concern the user chose to work on first ("" if none).
     * The returned rows are ready to insert into the Routines table.
     */
    fun generate(user: User, products: List<Product>, targetConcern: String = ""): List<Routine> {
        val usable = products.filter { !triggersSensitivity(user, it) && it.verdict != Db.REPLACE }
        val morning = morningSteps(user, usable, targetConcern).toRoutines(user.id, Db.MORNING, 8 * 60, 5)
        val night = nightSteps(user, usable).toRoutines(user.id, Db.NIGHT, 21 * 60, 10)
        return morning + night
    }

    private fun morningSteps(user: User, products: List<Product>, targetConcern: String): List<Step> {
        val steps = mutableListOf<Step>()

        steps += Step(
            "Cleanser", products.firstIn("Cleanser"),
            "Gentle Cleanser (suggested)", cleanserReason(user.skinType)
        )

        // Morning serum must not contain a strong active (those wait for the night).
        val serum = products.inCategory("Serum").firstOrNull { p -> actives.none { p.has(it) } }
        if (serum != null) {
            steps += Step("Serum", serum, serum.name, concernsReason(user, targetConcern))
        }

        steps += Step(
            "Moisturizer", products.firstIn("Moisturizer"),
            "Moisturizer (suggested)", moisturizerReason(user.skinType)
        )

        steps += Step(
            "Sunscreen", products.firstIn("Sunscreen"),
            "Sunscreen SPF 30+ (suggested)",
            "Protects against UV and stops dark spots from getting darker"
        )
        return steps
    }

    private fun nightSteps(user: User, products: List<Product>): List<Step> {
        val steps = mutableListOf<Step>()

        steps += Step(
            "Cleanser", products.firstIn("Cleanser"),
            "Gentle Cleanser (suggested)", "Removes dirt, oil and sunscreen"
        )

        // Products with a strong active, most important active first.
        val candidates = products.inCategory("Serum", "Toner")
            .filter { p -> actives.any { p.has(it) } }
            .sortedBy { p -> actives.indexOfFirst { p.has(it) } }
            .take(nightSlots.size)

        candidates.forEachIndexed { index, product ->
            val (days, frequency) = nightSlots[index]
            steps += Step(
                product.category, product, product.name,
                "Active treatment. Kept on its own nights so strong ingredients never overlap",
                frequency, days
            )
        }

        steps += Step(
            "Moisturizer", products.firstIn("Moisturizer"),
            "Moisturizer (suggested)", "Repairs the skin barrier overnight"
        )
        return steps
    }

    private fun cleanserReason(skinType: String) = when (skinType.lowercase()) {
        "oily", "combination" -> "Removes excess oil"
        "dry" -> "Cleans without stripping moisture"
        else -> "Removes dirt and impurities"
    }

    private fun moisturizerReason(skinType: String) = when (skinType.lowercase()) {
        "oily" -> "Light hydration that will not clog pores"
        "dry" -> "Locks in moisture"
        else -> "Keeps skin hydrated and balanced"
    }

    private fun concernsReason(user: User, targetConcern: String): String = when {
        targetConcern.isNotBlank() -> "Supports your main focus: $targetConcern"
        user.concerns.isBlank() -> "Targets your skin concerns"
        else -> "Targets your concerns: ${user.concerns.replace(",", ", ")}"
    }

    private fun instructions(category: String) = when (category) {
        "Cleanser" -> "Massage on wet skin for 60 seconds, then rinse."
        "Toner" -> "Apply with a cotton pad on clean skin."
        "Serum" -> "Use a pea-sized amount on clean, dry skin."
        "Moisturizer" -> "Apply an even layer to face and neck."
        "Sunscreen" -> "Apply two finger lengths as the last morning step."
        else -> ""
    }

    // True if the product contains something the user said they react to.
    private fun triggersSensitivity(user: User, product: Product): Boolean =
        user.sensitivities.split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .any { product.ingredients.contains(it, ignoreCase = true) }

    private fun Product.has(ingredient: String) = ingredients.contains(ingredient, ignoreCase = true)

    private fun List<Product>.inCategory(vararg names: String) =
        filter { p -> names.any { it.equals(p.category, ignoreCase = true) } }

    private fun List<Product>.firstIn(vararg names: String): Product? =
        inCategory(*names).firstOrNull()

    // Turns steps into database rows, with a time for each step (e.g. 08:00, 08:05 ...).
    private fun List<Step>.toRoutines(
        userId: Long,
        type: String,
        startMinutes: Int,
        gapMinutes: Int
    ): List<Routine> = mapIndexed { index, step ->
        val minutes = startMinutes + index * gapMinutes
        Routine(
            userId = userId,
            type = type,
            stepOrder = index + 1,
            productName = step.product?.name ?: step.suggestedName,
            reason = if (step.product?.status == Db.PLANNED) {
                step.reason + ". You still need to buy this product"
            } else {
                step.reason
            },
            productId = step.product?.id,
            category = step.category,
            frequency = step.frequency,
            instructions = instructions(step.category),
            time = "%02d:%02d".format(minutes / 60, minutes % 60),
            days = step.days
        )
    }
}