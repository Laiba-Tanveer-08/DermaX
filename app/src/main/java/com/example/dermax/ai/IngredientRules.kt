package com.example.dermax.ai

import com.example.dermax.data.IngredientNames

/**
 * THE RULE BOOK for CompatibilityChecker.
 *
 * Everything the checker "knows" is written in this one file as plain lists, so it can be read,
 * corrected and extended without touching the checker logic:
 *
 *   1. IngredientGroup   - which ingredient names belong to which family (retinoids, AHAs ...)
 *   2. PairRule          - "family X used together with family Y can cause ..."
 *   3. IrritantRule      - "family X can irritate on its own"
 *   4. Shared-active     - the same active family appears in two different products
 *
 * How to add a rule: add a line to the right list below. Nothing else needs to change.
 *
 * IMPORTANT: these rules are general, widely repeated skincare guidance. They are NOT medical
 * advice, they do not know the strength (%) of an ingredient, and they do not know your skin.
 * Every explanation is worded with "can" / "may" on purpose.
 */

/** How serious a finding is. A higher rank is shown first. */
enum class Severity(val rank: Int, val label: String) {
    KNOWN_INTERACTION(3, "Known potential interaction"),
    POSSIBLE_IRRITATION(2, "Possible irritation"),
    NEEDS_CONTEXT(1, "Needs more context")
}

private fun words(vararg regex: String): List<Regex> = regex.map { Regex(it) }

/**
 * Ingredient families. The patterns are matched against a simplified version of the label text
 * (lower case, punctuation replaced by spaces), see IngredientRules.normalize().
 */
enum class IngredientGroup(val label: String, val patterns: List<Regex>) {

    RETINOID(
        "retinoid (vitamin A type)",
        words(
            "\\bretinol\\b", "\\bretinal\\b", "\\bretinaldehyde\\b", "\\btretinoin\\b",
            "\\badapalene\\b", "\\bretinoic acid\\b", "\\bhydroxypinacolone retinoate\\b",
            "\\btazarotene\\b"
        )
    ),

    AHA(
        "AHA exfoliating acid",
        words(
            "\\bglycolic acid\\b", "\\blactic acid\\b", "\\bmandelic acid\\b",
            "\\bmalic acid\\b", "\\btartaric acid\\b"
        )
    ),

    BHA(
        "BHA (salicylic acid type)",
        words("\\bsalicylic acid\\b", "\\bbetaine salicylate\\b")
    ),

    PHA(
        "PHA exfoliating acid",
        words("\\bgluconolactone\\b", "\\blactobionic acid\\b")
    ),

    BENZOYL_PEROXIDE(
        "benzoyl peroxide",
        words("\\bbenzoyl peroxide\\b")
    ),

    // Pure (L-)ascorbic acid only. Gentler derivatives such as "Ascorbyl Glucoside" or
    // "Ethyl Ascorbic Acid" are deliberately NOT matched, because the rules below are about the acid form.
    VITAMIN_C(
        "vitamin C (ascorbic acid)",
        words("(?<!ethyl )\\b(?:l )?ascorbic acid\\b")
    ),

    NIACINAMIDE(
        "niacinamide",
        words("\\bniacinamide\\b", "\\bnicotinamide\\b")
    ),

    COPPER_PEPTIDE(
        "copper peptide",
        words("\\bcopper tripeptide\\b", "\\bcopper peptide", "\\bghk cu\\b")
    ),

    FRAGRANCE(
        "fragrance",
        words("\\bfragrance\\b", "\\bparfum\\b", "\\bperfume\\b", "\\baroma\\b")
    ),

    // Individual fragrance ingredients that EU rules require to be listed by name
    FRAGRANCE_ALLERGEN(
        "listed fragrance allergen",
        words(
            "\\blinalool\\b", "\\blimonene\\b", "\\bcitronellol\\b", "\\bgeraniol\\b",
            "\\beugenol\\b", "\\bisoeugenol\\b", "\\bcoumarin\\b", "\\bcitral\\b",
            "\\bfarnesol\\b", "\\bhexyl cinnamal\\b", "\\bamyl cinnamal\\b", "\\bcinnamal\\b",
            "\\bbenzyl salicylate\\b", "\\bbenzyl benzoate\\b", "\\bhydroxycitronellal\\b",
            "\\bbutylphenyl methylpropional\\b", "\\balpha isomethyl ionone\\b"
        )
    ),

    ESSENTIAL_OIL(
        "essential oil or similar",
        words(
            "\\bessential oil\\b", "\\blavandula\\b", "\\blavender\\b", "\\bmentha\\b",
            "\\bpeppermint\\b", "\\bspearmint\\b", "\\bmelaleuca\\b", "\\btea tree\\b",
            "\\beucalyptus\\b", "\\bmenthol\\b", "\\bcamphor\\b", "\\bylang\\b",
            "\\bpeel oil\\b", "\\bcinnamomum\\b"
        )
    ),

    // Drying alcohols only. "Cetyl Alcohol" and "Cetearyl Alcohol" are fatty alcohols and are NOT matched.
    ALCOHOL(
        "drying alcohol",
        words(
            "^alcohol$", "\\balcohol denat\\b", "\\bdenatured alcohol\\b", "\\bsd alcohol\\b",
            "^ethanol$", "\\bisopropyl alcohol\\b"
        )
    ),

    HARSH_SURFACTANT(
        "sulfate cleanser (SLS)",
        words("\\bsodium lauryl sulfate\\b", "\\bsodium lauryl sulphate\\b", "^sls$")
    ),

    PHYSICAL_EXFOLIANT(
        "physical scrub particles",
        words(
            "\\bshell powder\\b", "\\bkernel powder\\b", "\\bseed powder\\b", "\\bwalnut shell\\b",
            "\\bpumice\\b", "\\bjojoba esters\\b"
        )
    ),

    // Common ingredients the rule book knows about but has NO concern rule for.
    // They count as "recognised" so the summary can say how much of the list was actually checked.
    // "No rule" does not mean "proven safe for everyone".
    KNOWN_NO_RULE(
        "common ingredient with no rule",
        words(
            "^water$", "^aqua$", "^glycerin$", "^glycerine$", "\\bhyaluronic acid\\b",
            "\\bsodium hyaluronate\\b", "\\bpanthenol\\b", "\\bceramide", "\\bsqualane\\b",
            "\\ballantoin\\b", "\\bzinc pca\\b", "\\btocopherol\\b", "\\bdimethicone\\b",
            "\\bcetyl alcohol\\b", "\\bcetearyl alcohol\\b", "\\bstearic acid\\b",
            "\\bxanthan gum\\b", "\\bcarbomer\\b", "\\bphenoxyethanol\\b",
            "\\bethylhexylglycerin\\b", "\\bpropanediol\\b", "\\bbutylene glycol\\b",
            "\\bshea butter\\b", "\\bzinc oxide\\b", "\\btitanium dioxide\\b",
            "\\bcholesterol\\b", "\\bpetrolatum\\b", "\\bsodium chloride\\b"
        )
    );

    fun matches(normalizedName: String): Boolean = patterns.any { it.containsMatchIn(normalizedName) }
}

/** "Family A with family B". Either product can hold either side. */
data class PairRule(
    val id: String,
    val sideA: Set<IngredientGroup>,
    val sideB: Set<IngredientGroup>,
    val severity: Severity,
    val title: String,
    val why: String,
    val advice: String
)

/** "Family X can irritate on its own". */
data class IrritantRule(
    val group: IngredientGroup,
    val severity: Severity,
    val why: String,
    val advice: String
)

object IngredientRules {

    private val percentages = Regex("\\d+(?:[.,]\\d+)?\\s*%")

    /** Lower case, percentages removed, every character that is not a letter or digit becomes a space. */
    fun normalize(label: String): String =
        label.lowercase()
            .replace(percentages, " ")
            .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
            .trim()

    /**
     * All families an ingredient label belongs to (empty set = not covered by the rule book).
     * The label is checked twice: as printed ("Parfum (Fragrance)") and without the bracket
     * note ("Parfum"), so both "Aqua (Water)" and "Retinol (Vitamin A)" are understood.
     */
    fun groupsFor(label: String): Set<IngredientGroup> {
        val full = normalize(label)
        if (full.isEmpty()) return emptySet()
        val base = normalize(IngredientNames.baseName(label))
        return IngredientGroup.values().filter { it.matches(full) || it.matches(base) }.toSet()
    }

    /** Active families: using more than one of these together is what the rules below look at. */
    val ACTIVE_GROUPS: Set<IngredientGroup> = setOf(
        IngredientGroup.RETINOID, IngredientGroup.AHA, IngredientGroup.BHA,
        IngredientGroup.BENZOYL_PEROXIDE, IngredientGroup.VITAMIN_C
    )

    // ------------------------------------------------------------------
    // 1. Pair rules (ingredients in DIFFERENT products)
    // ------------------------------------------------------------------
    val pairRules: List<PairRule> = listOf(

        PairRule(
            id = "RETINOID_BPO",
            sideA = setOf(IngredientGroup.RETINOID),
            sideB = setOf(IngredientGroup.BENZOYL_PEROXIDE),
            severity = Severity.KNOWN_INTERACTION,
            title = "Retinoid with benzoyl peroxide",
            why = "Benzoyl peroxide is an oxidising ingredient and can break down some retinoids " +
                    "(this has been reported for tretinoin in particular). Both can also dry and " +
                    "irritate the skin.",
            advice = "Use them at different times of day (for example benzoyl peroxide in the morning " +
                    "and the retinoid at night) or ask a pharmacist or dermatologist. Some prescription " +
                    "products are made to be used together."
        ),

        PairRule(
            id = "VITC_BPO",
            sideA = setOf(IngredientGroup.VITAMIN_C),
            sideB = setOf(IngredientGroup.BENZOYL_PEROXIDE),
            severity = Severity.KNOWN_INTERACTION,
            title = "Vitamin C with benzoyl peroxide",
            why = "Benzoyl peroxide is an oxidising ingredient and may break down ascorbic acid, " +
                    "which could make the vitamin C less effective.",
            advice = "Use them at different times of day rather than layered together."
        ),

        PairRule(
            id = "RETINOID_ACID",
            sideA = setOf(IngredientGroup.RETINOID),
            sideB = setOf(IngredientGroup.AHA, IngredientGroup.BHA),
            severity = Severity.POSSIBLE_IRRITATION,
            title = "Retinoid with an exfoliating acid",
            why = "Both speed up how the skin sheds and renews. Used together they can add up to " +
                    "dryness, stinging, redness or peeling.",
            advice = "Many people use them on alternate nights or at different times of day, and " +
                    "start slowly. Stop and ask a professional if your skin becomes sore."
        ),

        PairRule(
            id = "AHA_BHA",
            sideA = setOf(IngredientGroup.AHA),
            sideB = setOf(IngredientGroup.BHA),
            severity = Severity.POSSIBLE_IRRITATION,
            title = "Two different exfoliating acids",
            why = "Using two chemical exfoliants close together can over-exfoliate the skin " +
                    "(dryness, redness, stinging).",
            advice = "Pick one for a given night, or alternate them, and watch how your skin reacts."
        ),

        PairRule(
            id = "BPO_ACID",
            sideA = setOf(IngredientGroup.BENZOYL_PEROXIDE),
            sideB = setOf(IngredientGroup.AHA, IngredientGroup.BHA),
            severity = Severity.POSSIBLE_IRRITATION,
            title = "Benzoyl peroxide with an exfoliating acid",
            why = "Each of them can dry or irritate the skin on its own. Together the effect can add up.",
            advice = "Avoid layering them in the same routine step and introduce them one at a time."
        ),

        PairRule(
            id = "SCRUB_ACTIVE",
            sideA = setOf(IngredientGroup.PHYSICAL_EXFOLIANT),
            sideB = setOf(
                IngredientGroup.RETINOID, IngredientGroup.AHA,
                IngredientGroup.BHA, IngredientGroup.BENZOYL_PEROXIDE
            ),
            severity = Severity.POSSIBLE_IRRITATION,
            title = "Scrub particles with an active ingredient",
            why = "Scrubbing the skin while also using an exfoliating or drying active can increase " +
                    "irritation.",
            advice = "Keep the scrub for a different day from the active, or choose a non-scrub option."
        ),

        PairRule(
            id = "VITC_RETINOID",
            sideA = setOf(IngredientGroup.VITAMIN_C),
            sideB = setOf(IngredientGroup.RETINOID),
            severity = Severity.NEEDS_CONTEXT,
            title = "Vitamin C with a retinoid",
            why = "These two are often placed in different parts of a routine (vitamin C in the " +
                    "morning, retinoid at night). This is a common habit and not a strict rule, " +
                    "and it depends on the strength of each product and on your skin.",
            advice = "If you use both, consider morning vs night and introduce them one at a time."
        ),

        PairRule(
            id = "VITC_ACID",
            sideA = setOf(IngredientGroup.VITAMIN_C),
            sideB = setOf(IngredientGroup.AHA, IngredientGroup.BHA),
            severity = Severity.NEEDS_CONTEXT,
            title = "Vitamin C with an exfoliating acid",
            why = "All of them are acidic and can sting. Whether this is a problem depends on the " +
                    "strengths, which the label does not show.",
            advice = "Try one new product at a time and patch test."
        ),

        PairRule(
            id = "NIACINAMIDE_VITC",
            sideA = setOf(IngredientGroup.NIACINAMIDE),
            sideB = setOf(IngredientGroup.VITAMIN_C),
            severity = Severity.NEEDS_CONTEXT,
            title = "Niacinamide with vitamin C",
            why = "This pair is widely discussed. It is not a firm conflict and many products " +
                    "combine them, but some people notice flushing or stinging.",
            advice = "If your skin reacts, use them at different times of day."
        ),

        PairRule(
            id = "COPPER_VITC",
            sideA = setOf(IngredientGroup.COPPER_PEPTIDE),
            sideB = setOf(IngredientGroup.VITAMIN_C),
            severity = Severity.NEEDS_CONTEXT,
            title = "Copper peptide with vitamin C",
            why = "Copper peptides are often advised to be used separately from vitamin C. " +
                    "Product directions differ.",
            advice = "Check the directions on both products, or use them at different times of day."
        ),

        PairRule(
            id = "COPPER_ACID",
            sideA = setOf(IngredientGroup.COPPER_PEPTIDE),
            sideB = setOf(IngredientGroup.AHA, IngredientGroup.BHA),
            severity = Severity.NEEDS_CONTEXT,
            title = "Copper peptide with an exfoliating acid",
            why = "Strongly acidic products are often advised to be kept apart from copper peptides. " +
                    "Product directions differ.",
            advice = "Check the directions on both products, or use them on different days."
        ),

        PairRule(
            id = "PHA_ACTIVE",
            sideA = setOf(IngredientGroup.PHA),
            sideB = setOf(IngredientGroup.RETINOID, IngredientGroup.AHA, IngredientGroup.BHA),
            severity = Severity.NEEDS_CONTEXT,
            title = "PHA with another exfoliating active",
            why = "PHAs are usually described as milder exfoliants, but they still exfoliate. " +
                    "Combined with a retinoid or another acid the total effect depends on your skin.",
            advice = "Introduce them one at a time."
        )
    )

    // ------------------------------------------------------------------
    // 2. Single-ingredient irritation rules
    // ------------------------------------------------------------------
    val irritantRules: Map<IngredientGroup, IrritantRule> = listOf(

        IrritantRule(
            IngredientGroup.RETINOID, Severity.POSSIBLE_IRRITATION,
            "Retinoids commonly cause dryness, redness or peeling, especially when you start.",
            "Start slowly (a few nights a week) and use sunscreen in the morning."
        ),
        IrritantRule(
            IngredientGroup.AHA, Severity.POSSIBLE_IRRITATION,
            "Exfoliating acids can sting or dry the skin and can make it more sensitive to the sun.",
            "Start slowly and use sunscreen in the morning."
        ),
        IrritantRule(
            IngredientGroup.BHA, Severity.POSSIBLE_IRRITATION,
            "Salicylic acid can cause dryness, peeling or irritation, especially on sensitive skin.",
            "Start slowly and moisturise."
        ),
        IrritantRule(
            IngredientGroup.BENZOYL_PEROXIDE, Severity.POSSIBLE_IRRITATION,
            "Benzoyl peroxide can dry the skin and cause redness or peeling.",
            "Start with a low frequency and moisturise."
        ),
        IrritantRule(
            IngredientGroup.VITAMIN_C, Severity.NEEDS_CONTEXT,
            "Ascorbic acid is acidic and can sting some skin. How strong it is depends on the " +
                    "concentration, which the label does not show.",
            "Patch test first."
        ),
        IrritantRule(
            IngredientGroup.FRAGRANCE, Severity.POSSIBLE_IRRITATION,
            "Fragrance is a common cause of irritation and contact allergy in skincare, " +
                    "especially for sensitive skin.",
            "Patch test first, or choose a fragrance-free version if your skin is sensitive."
        ),
        IrritantRule(
            IngredientGroup.FRAGRANCE_ALLERGEN, Severity.POSSIBLE_IRRITATION,
            "This is a fragrance ingredient that must be named on labels because it can trigger " +
                    "reactions in some people.",
            "Patch test first, or choose a fragrance-free version if your skin is sensitive."
        ),
        IrritantRule(
            IngredientGroup.ESSENTIAL_OIL, Severity.POSSIBLE_IRRITATION,
            "Essential oils and similar plant ingredients can irritate sensitive skin.",
            "Patch test first."
        ),
        IrritantRule(
            IngredientGroup.ALCOHOL, Severity.POSSIBLE_IRRITATION,
            "Drying alcohols can sting or dry the skin, particularly if the skin barrier is damaged.",
            "Watch for tightness or stinging and moisturise."
        ),
        IrritantRule(
            IngredientGroup.HARSH_SURFACTANT, Severity.POSSIBLE_IRRITATION,
            "Sodium lauryl sulfate is a strong cleansing agent that can dry or irritate some skin.",
            "Watch for tightness after washing."
        ),
        IrritantRule(
            IngredientGroup.PHYSICAL_EXFOLIANT, Severity.POSSIBLE_IRRITATION,
            "Coarse scrub particles can be abrasive on facial skin, especially if it is sensitive " +
                    "or has active breakouts.",
            "Use gentle pressure and not too often, or choose a chemical or enzyme exfoliant."
        )
    ).associateBy { it.group }

    // ------------------------------------------------------------------
    // 3. Same active in two different products ("doubling up")
    // ------------------------------------------------------------------
    val sharedActiveSeverity: Map<IngredientGroup, Severity> = mapOf(
        IngredientGroup.RETINOID to Severity.POSSIBLE_IRRITATION,
        IngredientGroup.AHA to Severity.POSSIBLE_IRRITATION,
        IngredientGroup.BHA to Severity.POSSIBLE_IRRITATION,
        IngredientGroup.BENZOYL_PEROXIDE to Severity.POSSIBLE_IRRITATION,
        IngredientGroup.VITAMIN_C to Severity.NEEDS_CONTEXT
    )

    // ------------------------------------------------------------------
    // 4. Words in "Sensitivities" (Profile) -> which families they mean
    // ------------------------------------------------------------------
    val sensitivityWords: Map<String, Set<IngredientGroup>> = mapOf(
        "fragrance" to setOf(IngredientGroup.FRAGRANCE, IngredientGroup.FRAGRANCE_ALLERGEN),
        "parfum" to setOf(IngredientGroup.FRAGRANCE, IngredientGroup.FRAGRANCE_ALLERGEN),
        "perfume" to setOf(IngredientGroup.FRAGRANCE, IngredientGroup.FRAGRANCE_ALLERGEN),
        "scent" to setOf(IngredientGroup.FRAGRANCE, IngredientGroup.FRAGRANCE_ALLERGEN),
        "essential oil" to setOf(IngredientGroup.ESSENTIAL_OIL),
        "alcohol" to setOf(IngredientGroup.ALCOHOL),
        "sulfate" to setOf(IngredientGroup.HARSH_SURFACTANT),
        "sulphate" to setOf(IngredientGroup.HARSH_SURFACTANT),
        "retinol" to setOf(IngredientGroup.RETINOID),
        "retinoid" to setOf(IngredientGroup.RETINOID),
        "aha" to setOf(IngredientGroup.AHA),
        "salicylic" to setOf(IngredientGroup.BHA),
        "benzoyl" to setOf(IngredientGroup.BENZOYL_PEROXIDE),
        "vitamin c" to setOf(IngredientGroup.VITAMIN_C)
    )
}
