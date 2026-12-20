package com.example.dermax.ai

import com.example.dermax.data.IngredientNames

/**
 * Rule-based ingredient compatibility checker.
 *
 * It looks at the REAL ingredient lists of products (not at product names) and applies the
 * rules written in IngredientRules.kt. It has no Android code and no database code, so it is
 * easy to test on a normal computer (see CompatibilityCheckerTest).
 *
 * What it can tell you (see Severity / OverallStatus):
 *   - Known potential interaction  (two ingredients that are known to work against each other)
 *   - Possible irritation          (an ingredient, or a combination, that can irritate)
 *   - Needs more context           (often discussed, depends on strength / skin / directions)
 *   - No known conflict found      (none of the implemented rules was triggered)
 *
 * What it can NOT do (the screen says this too):
 *   - It does not know the strength (%) of any ingredient, only the label order.
 *   - It does not know your skin, your allergies or your doctor's advice.
 *   - It only knows the ingredients written in IngredientRules.kt. Others are counted as "not covered".
 *   - "No known conflict found" never means "proven safe".
 */

/** One product to analyse: its name and its ingredient labels (as printed, in label order). */
data class ProductInput(val name: String, val ingredients: List<String>)

/** One warning or note produced by a rule. */
data class Finding(
    val ruleId: String,
    val severity: Severity,
    val title: String,
    val explanation: String,
    val recommendation: String,
    val ingredients: List<String>,   // the ingredient labels that triggered it
    val products: List<String>       // product names involved (1 for irritation, 2 for a pair)
)

enum class OverallStatus(val label: String) {
    KNOWN_INTERACTION("Known potential interaction"),
    POSSIBLE_IRRITATION("Possible irritation"),
    NEEDS_CONTEXT("Needs more context"),
    NO_KNOWN_CONFLICT("No known conflict found"),
    NOT_ENOUGH_DATA("Not enough data")
}

data class CompatibilityReport(
    val status: OverallStatus,
    val findings: List<Finding>,
    val analysedProduct: String?,          // the product the check is about (null = all products equally)
    val comparedWith: List<String>,        // other products that were compared
    val skippedProducts: List<String>,     // products without ingredient data
    val sharedIngredients: List<String>,   // ingredients that appear in more than one product
    val recognisedCount: Int,              // ingredients the rule book knows ...
    val totalCount: Int                    // ... out of all ingredients checked
) {

    // ---------------- Text for the four views on the Product Scanner screen ----------------

    /** tv_score: the result status (never a percentage). */
    val scoreText: String
        get() = status.label

    /** tv_fit: what was compared. */
    val fitText: String
        get() = when {
            status == OverallStatus.NOT_ENOUGH_DATA -> "Check not possible yet"
            comparedWith.isEmpty() -> "This product only"
            comparedWith.size == 1 -> "Compared with 1 saved product"
            else -> "Compared with ${comparedWith.size} saved products"
        }

    /** tv_summary: plain-language explanation of the result. */
    val summaryText: String
        get() {
            val parts = mutableListOf<String>()

            parts += when (status) {
                OverallStatus.NOT_ENOUGH_DATA ->
                    "There are not enough recognised ingredients to run a check. " +
                            "Add or correct the ingredient list with Edit scanned details."

                OverallStatus.NO_KNOWN_CONFLICT ->
                    "No known conflict was detected by the implemented rules."

                else -> countSentence()
            }

            if (status != OverallStatus.NOT_ENOUGH_DATA) {
                parts += if (comparedWith.isEmpty()) {
                    "Only this product's own ingredients were checked (no other saved products " +
                            "were compared)."
                } else {
                    "Compared with: ${comparedWith.joinToString(", ")}."
                }
                parts += "The rules recognised $recognisedCount of $totalCount ingredients."
            }

            if (sharedIngredients.isNotEmpty()) {
                parts += "Shared with other products: ${sharedIngredients.take(6).joinToString(", ")}" +
                        (if (sharedIngredients.size > 6) " and more." else ".")
            }

            if (skippedProducts.isNotEmpty()) {
                parts += "Not compared (no ingredients saved): ${skippedProducts.joinToString(", ")}."
            }

            return parts.joinToString(" ")
        }

    /** tv_caution: the detected warnings and concerns, then the limits of the check. */
    val cautionText: String
        get() {
            val body = if (findings.isEmpty()) {
                "No warnings were triggered by the implemented rules."
            } else {
                findings.joinToString("\n\n") { it.asBullet() }
            }
            return body + "\n\n" + CompatibilityChecker.LIMITATIONS
        }

    private fun countSentence(): String {
        val known = findings.count { it.severity == Severity.KNOWN_INTERACTION }
        val irritation = findings.count { it.severity == Severity.POSSIBLE_IRRITATION }
        val context = findings.count { it.severity == Severity.NEEDS_CONTEXT }

        val items = mutableListOf<String>()
        if (known > 0) items += "$known known potential interaction${if (known > 1) "s" else ""}"
        if (irritation > 0) items += "$irritation possible irritation note${if (irritation > 1) "s" else ""}"
        if (context > 0) items += "$context note${if (context > 1) "s" else ""} that need more context"

        val list = when (items.size) {
            1 -> items[0]
            2 -> "${items[0]} and ${items[1]}"
            else -> items.dropLast(1).joinToString(", ") + " and " + items.last()
        }
        return "The rules found $list."
    }
}

private fun Finding.asBullet(): String =
    "• ${severity.label}: $title\n" +
            "  ${explanation}\n" +
            "  What you can do: $recommendation"

class CompatibilityChecker {

    // One ingredient label together with the families it belongs to
    private class Item(val label: String, val groups: Set<IngredientGroup>)

    private class Analysed(val index: Int, val name: String, val items: List<Item>) {
        fun itemsIn(groups: Set<IngredientGroup>): List<Item> =
            items.filter { item -> item.groups.any { it in groups } }

        fun has(group: IngredientGroup): Boolean = items.any { group in it.groups }
    }

    /**
     * Analyses one or more products.
     *
     * @param products     the products with their ingredient labels.
     * @param focusIndex   index of the product the user cares about (for example the one just
     *                     scanned). Only findings that involve this product are reported.
     *                     null = report everything between all products.
     * @param sensitivities words from the user's profile, e.g. ["Fragrance"].
     */
    fun analyze(
        products: List<ProductInput>,
        focusIndex: Int? = null,
        sensitivities: List<String> = emptyList()
    ): CompatibilityReport {

        val all = products.mapIndexed { index, product ->
            Analysed(
                index = index,
                name = product.name.trim().ifBlank { "Unnamed product" },
                items = IngredientNames.cleanList(product.ingredients)
                    .map { Item(it, IngredientRules.groupsFor(it)) }
            )
        }

        val focus = focusIndex?.let { all.getOrNull(it) }
        val withData = all.filter { it.items.isNotEmpty() }

        fun inScope(product: Analysed) = focus == null || product.index == focus.index

        // Nothing to check
        if ((focus != null && focus.items.isEmpty()) || withData.isEmpty()) {
            return CompatibilityReport(
                status = OverallStatus.NOT_ENOUGH_DATA,
                findings = emptyList(),
                analysedProduct = focus?.name,
                comparedWith = emptyList(),
                skippedProducts = all.filter { it.items.isEmpty() && !inScope(it) }.map { it.name },
                sharedIngredients = emptyList(),
                recognisedCount = 0,
                totalCount = 0
            )
        }

        val sensitive = SensitivityMatcher(sensitivities)
        val findings = mutableListOf<Finding>()

        // 1. Things that concern a single product
        withData.filter { inScope(it) }.forEach { product ->
            findings += irritationFindings(product, sensitive)
            findings += multipleActivesFinding(product)
            findings += customSensitivityFindings(product, sensitive)
        }

        // 2. Things that concern two different products
        for (a in withData) {
            for (b in withData) {
                if (a.index >= b.index) continue
                if (focus != null && a.index != focus.index && b.index != focus.index) continue
                findings += pairFindings(a, b)
                findings += sharedActiveFindings(a, b)
            }
        }

        val sorted = findings
            .distinctBy { Triple(it.ruleId, it.products, it.ingredients) }
            .sortedWith(compareByDescending<Finding> { it.severity.rank }.thenBy { it.title })

        // Coverage: how many of the checked ingredients does the rule book know?
        val checked = withData.filter { inScope(it) }
        val total = checked.sumOf { it.items.size }
        val recognised = checked.sumOf { p -> p.items.count { it.groups.isNotEmpty() } }

        val compared = if (focus != null) {
            withData.filter { it.index != focus.index }.map { it.name }
        } else {
            emptyList()
        }

        val status = when {
            sorted.any { it.severity == Severity.KNOWN_INTERACTION } -> OverallStatus.KNOWN_INTERACTION
            sorted.any { it.severity == Severity.POSSIBLE_IRRITATION } -> OverallStatus.POSSIBLE_IRRITATION
            sorted.any { it.severity == Severity.NEEDS_CONTEXT } -> OverallStatus.NEEDS_CONTEXT
            recognised == 0 -> OverallStatus.NOT_ENOUGH_DATA
            else -> OverallStatus.NO_KNOWN_CONFLICT
        }

        return CompatibilityReport(
            status = status,
            findings = sorted,
            analysedProduct = focus?.name,
            comparedWith = compared,
            skippedProducts = all.filter { it.items.isEmpty() && !inScope(it) }.map { it.name },
            sharedIngredients = sharedIngredients(withData, focus),
            recognisedCount = recognised,
            totalCount = total
        )
    }

    // ------------------------------------------------------------------
    // Single product
    // ------------------------------------------------------------------

    private fun irritationFindings(product: Analysed, sensitive: SensitivityMatcher): List<Finding> =
        IngredientRules.irritantRules.values.mapNotNull { rule ->

            val hits = product.items.filter { rule.group in it.groups }
            if (hits.isEmpty()) return@mapNotNull null

            val personal = sensitive.wordFor(rule.group)
            val explanation = rule.why +
                    (if (personal != null) {
                        " You listed \"$personal\" as a sensitivity, so take extra care with this one."
                    } else {
                        ""
                    })

            Finding(
                ruleId = "IRRITANT_${rule.group.name}",
                severity = rule.severity,
                title = "${hits.joinToString(", ") { it.label }} in ${product.name}",
                explanation = explanation,
                recommendation = rule.advice,
                ingredients = hits.map { it.label },
                products = listOf(product.name)
            )
        }

    /** Several strong actives in ONE product: formulators may have balanced them on purpose. */
    private fun multipleActivesFinding(product: Analysed): List<Finding> {

        val present = IngredientRules.ACTIVE_GROUPS.filter { product.has(it) }
        if (present.size < 2) return emptyList()

        return listOf(
            Finding(
                ruleId = "MULTIPLE_ACTIVES",
                severity = Severity.NEEDS_CONTEXT,
                title = "Several active ingredients in ${product.name}",
                explanation = "This product contains more than one active family: " +
                        present.joinToString(", ") { it.label } + ". Products like this are often " +
                        "formulated on purpose, so how it feels depends on the strengths, which the " +
                        "label does not show.",
                recommendation = "Patch test first and add it to your routine gradually.",
                ingredients = product.itemsIn(present.toSet()).map { it.label },
                products = listOf(product.name)
            )
        )
    }

    /** An ingredient that matches a word the user typed as a sensitivity, but has no rule of its own. */
    private fun customSensitivityFindings(product: Analysed, sensitive: SensitivityMatcher): List<Finding> =
        sensitive.customWords.mapNotNull { word ->
            val normalized = IngredientRules.normalize(word)
            if (normalized.length < 3) return@mapNotNull null

            val hits = product.items.filter {
                Regex("\\b${Regex.escape(normalized)}\\b").containsMatchIn(IngredientRules.normalize(it.label))
            }
            if (hits.isEmpty()) return@mapNotNull null

            Finding(
                ruleId = "SENSITIVITY_$normalized",
                severity = Severity.POSSIBLE_IRRITATION,
                title = "Matches a sensitivity you listed: $word",
                explanation = "${product.name} contains ${hits.joinToString(", ") { it.label }}, " +
                        "which matches \"$word\" from your profile.",
                recommendation = "Patch test first, or choose a product without it.",
                ingredients = hits.map { it.label },
                products = listOf(product.name)
            )
        }

    // ------------------------------------------------------------------
    // Two products
    // ------------------------------------------------------------------

    private fun pairFindings(a: Analysed, b: Analysed): List<Finding> =
        IngredientRules.pairRules.mapNotNull { rule ->

            // Side A of the rule in product a and side B in product b ... or the other way round
            val aFirst = a.itemsIn(rule.sideA)
            val bSecond = b.itemsIn(rule.sideB)
            val aSecond = a.itemsIn(rule.sideB)
            val bFirst = b.itemsIn(rule.sideA)

            val fromA = mutableListOf<Item>()
            val fromB = mutableListOf<Item>()
            if (aFirst.isNotEmpty() && bSecond.isNotEmpty()) { fromA += aFirst; fromB += bSecond }
            if (aSecond.isNotEmpty() && bFirst.isNotEmpty()) { fromA += aSecond; fromB += bFirst }

            if (fromA.isEmpty() || fromB.isEmpty()) return@mapNotNull null

            val labelsA = fromA.map { it.label }.distinct()
            val labelsB = fromB.map { it.label }.distinct()

            Finding(
                ruleId = rule.id,
                severity = rule.severity,
                title = "${rule.title}: ${labelsA.joinToString(", ")} (${a.name}) + " +
                        "${labelsB.joinToString(", ")} (${b.name})",
                explanation = rule.why,
                recommendation = rule.advice,
                ingredients = labelsA + labelsB,
                products = listOf(a.name, b.name)
            )
        }

    /** The same active family in both products: you would be applying it twice. */
    private fun sharedActiveFindings(a: Analysed, b: Analysed): List<Finding> =
        IngredientRules.sharedActiveSeverity.mapNotNull { (group, severity) ->

            if (!a.has(group) || !b.has(group)) return@mapNotNull null

            val labelsA = a.items.filter { group in it.groups }.map { it.label }
            val labelsB = b.items.filter { group in it.groups }.map { it.label }

            Finding(
                ruleId = "SHARED_${group.name}",
                severity = severity,
                title = "Both products contain a ${group.label}: ${labelsA.joinToString(", ")} (${a.name}) " +
                        "and ${labelsB.joinToString(", ")} (${b.name})",
                explanation = "Using two products with the same kind of active ingredient means you apply " +
                        "it twice. The effects, including irritation, can add up. The label does not show " +
                        "how strong each one is.",
                recommendation = "Check whether you need both, and avoid using both in the same routine.",
                ingredients = labelsA + labelsB,
                products = listOf(a.name, b.name)
            )
        }

    // ------------------------------------------------------------------
    // Shared ingredients (information only, not a warning)
    // ------------------------------------------------------------------

    private fun sharedIngredients(products: List<Analysed>, focus: Analysed?): List<String> {

        fun keys(product: Analysed) = product.items.map { IngredientNames.key(it.label) }.toSet()

        val keyToName = linkedMapOf<String, String>()
        products.forEach { p ->
            p.items.forEach { keyToName.putIfAbsent(IngredientNames.key(it.label), IngredientNames.displayName(it.label)) }
        }

        val shared = if (focus != null) {
            val others = products.filter { it.index != focus.index }.flatMap { keys(it) }.toSet()
            keys(focus).filter { it in others }
        } else {
            products.flatMap { keys(it) }
                .groupingBy { it }.eachCount()
                .filter { it.value >= 2 }.keys
        }

        return shared.mapNotNull { keyToName[it] }.sorted()
    }

    // ------------------------------------------------------------------
    // The user's "Sensitivities" words
    // ------------------------------------------------------------------

    private class SensitivityMatcher(words: List<String>) {

        private val cleaned = words.map { it.trim() }.filter { it.isNotBlank() }

        // word typed by the user -> families it means (empty = a word the rule book does not know)
        private val mapping: Map<String, Set<IngredientGroup>> = cleaned.associateWith { word ->
            val normalized = IngredientRules.normalize(word)
            IngredientRules.sensitivityWords
                .filterKeys { key -> Regex("\\b${Regex.escape(key)}\\b").containsMatchIn(normalized) }
                .values.flatten().toSet()
        }

        /** The user's word that refers to this family, or null. */
        fun wordFor(group: IngredientGroup): String? =
            mapping.entries.firstOrNull { group in it.value }?.key

        /** Words the rule book has no family for: matched directly against ingredient names. */
        val customWords: List<String>
            get() = mapping.filterValues { it.isEmpty() }.keys.toList()
    }

    companion object {
        /** Shown under every result so nobody reads "no warnings" as "safe". */
        const val LIMITATIONS =
            "About this check: it is rule-based and general. It does not know ingredient strengths, " +
                    "the full formula or your skin, and it only covers the ingredients in its rule list. " +
                    "No warning does not mean a product is safe or suitable for you. " +
                    "Patch test new products, and ask a pharmacist or dermatologist about medical concerns."
    }
}
