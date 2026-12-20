package com.example.dermax.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Runs on your computer (no phone needed). */
class CompatibilityCheckerTest {

    private val checker = CompatibilityChecker()

    private fun ids(report: CompatibilityReport) = report.findings.map { it.ruleId }

    // ---- The example from the Phase 2 brief ----------------------------------------------

    @Test
    fun briefExample_exfoliantAndFragrance_areIrritationConcerns_glycerinIsShared() {
        val a = ProductInput("Product A", listOf("Niacinamide", "Glycerin", "Zinc PCA"))
        val b = ProductInput("Product B", listOf("Glycolic Acid", "Fragrance", "Glycerin"))

        val report = checker.analyze(listOf(a, b))

        assertEquals(OverallStatus.POSSIBLE_IRRITATION, report.status)
        assertTrue(ids(report).contains("IRRITANT_AHA"))
        assertTrue(ids(report).contains("IRRITANT_FRAGRANCE"))
        assertEquals(listOf("Glycerin"), report.sharedIngredients)
        // Nothing in A is flagged
        assertTrue(report.findings.none { it.products == listOf("Product A") })
    }

    // ---- Known interactions ---------------------------------------------------------------

    @Test
    fun retinolWithBenzoylPeroxide_isKnownInteraction() {
        val report = checker.analyze(
            listOf(
                ProductInput("Night Serum", listOf("Aqua", "Retinol")),
                ProductInput("Spot Gel", listOf("Aqua", "Benzoyl Peroxide"))
            )
        )
        assertEquals(OverallStatus.KNOWN_INTERACTION, report.status)
        assertTrue(ids(report).contains("RETINOID_BPO"))
    }

    @Test
    fun vitaminC_withBenzoylPeroxide_isKnownInteraction() {
        val report = checker.analyze(
            listOf(
                ProductInput("C Serum", listOf("L-Ascorbic Acid")),
                ProductInput("Wash", listOf("Benzoyl Peroxide"))
            )
        )
        assertTrue(ids(report).contains("VITC_BPO"))
    }

    // ---- Irritation combinations ----------------------------------------------------------

    @Test
    fun retinolWithGlycolic_isPossibleIrritation_notKnownInteraction() {
        val report = checker.analyze(
            listOf(
                ProductInput("Night Renewal Serum", listOf("Retinol")),
                ProductInput("Exfoliating Toner", listOf("Glycolic Acid"))
            )
        )
        assertTrue(ids(report).contains("RETINOID_ACID"))
        assertTrue(report.findings.none { it.severity == Severity.KNOWN_INTERACTION })
        assertEquals(OverallStatus.POSSIBLE_IRRITATION, report.status)
    }

    @Test
    fun twoExfoliatingAcids_acrossProducts() {
        val report = checker.analyze(
            listOf(
                ProductInput("Toner", listOf("Glycolic Acid")),
                ProductInput("Cleanser", listOf("Salicylic Acid"))
            )
        )
        assertTrue(ids(report).contains("AHA_BHA"))
    }

    @Test
    fun scrubParticles_withAcid() {
        val report = checker.analyze(
            listOf(
                ProductInput("Scrub", listOf("Juglans Regia (Walnut) Shell Powder")),
                ProductInput("Toner", listOf("Glycolic Acid"))
            )
        )
        assertTrue(ids(report).contains("SCRUB_ACTIVE"))
    }

    @Test
    fun sameActiveInBothProducts_isDoublingUp() {
        val report = checker.analyze(
            listOf(
                ProductInput("Serum", listOf("Retinol")),
                ProductInput("Cream", listOf("Retinal"))
            )
        )
        assertTrue(ids(report).contains("SHARED_RETINOID"))
    }

    // ---- Needs more context ---------------------------------------------------------------

    @Test
    fun vitaminC_withNiacinamide_onlyNeedsContext() {
        val report = checker.analyze(
            listOf(
                ProductInput("C Serum", listOf("Ascorbic Acid")),
                ProductInput("B3 Serum", listOf("Niacinamide"))
            )
        )
        assertTrue(ids(report).contains("NIACINAMIDE_VITC"))
        assertTrue(report.findings.none { it.ruleId == "NIACINAMIDE_VITC" && it.severity != Severity.NEEDS_CONTEXT })
    }

    @Test
    fun severalActivesInOneProduct_needsContext_andNoPairRuleIsApplied() {
        val report = checker.analyze(listOf(ProductInput("Peel", listOf("Glycolic Acid", "Retinol"))))
        assertTrue(ids(report).contains("MULTIPLE_ACTIVES"))
        assertFalse(ids(report).contains("RETINOID_ACID"))
    }

    // ---- No conflict / no data ------------------------------------------------------------

    @Test
    fun gentleProduct_noKnownConflict_andSaysHowMuchWasRecognised() {
        val report = checker.analyze(
            listOf(ProductInput("Moisturizer", listOf("Aqua", "Glycerin", "Niacinamide", "Zinc PCA")))
        )
        assertEquals(OverallStatus.NO_KNOWN_CONFLICT, report.status)
        assertEquals(4, report.recognisedCount)
        assertEquals(4, report.totalCount)
        assertTrue(report.summaryText.contains("4 of 4"))
        // The limits are always shown
        assertTrue(report.cautionText.contains("does not mean a product is safe"))
    }

    @Test
    fun unknownIngredientsOnly_isNotClaimedAsFine() {
        val report = checker.analyze(listOf(ProductInput("Mystery", listOf("Xyzzyl Glycoside", "Foobar Extract"))))
        assertEquals(OverallStatus.NOT_ENOUGH_DATA, report.status)
    }

    @Test
    fun noIngredients_isNotEnoughData() {
        val report = checker.analyze(listOf(ProductInput("Empty", emptyList())), focusIndex = 0)
        assertEquals(OverallStatus.NOT_ENOUGH_DATA, report.status)
        assertTrue(report.findings.isEmpty())
    }

    // ---- Matching details -----------------------------------------------------------------

    @Test
    fun fattyAlcohols_areNotDryingAlcohol() {
        val report = checker.analyze(listOf(ProductInput("Cream", listOf("Aqua", "Cetyl Alcohol", "Cetearyl Alcohol"))))
        assertFalse(ids(report).contains("IRRITANT_ALCOHOL"))
        assertTrue(report.findings.isEmpty())
    }

    @Test
    fun denaturedAlcohol_isFlagged() {
        val report = checker.analyze(listOf(ProductInput("Toner", listOf("Aqua", "Alcohol Denat."))))
        assertTrue(ids(report).contains("IRRITANT_ALCOHOL"))
    }

    @Test
    fun vitaminCDerivatives_areNotTreatedAsAscorbicAcid() {
        val report = checker.analyze(
            listOf(ProductInput("Serum", listOf("Ascorbyl Glucoside", "Ethyl Ascorbic Acid", "Sodium Ascorbyl Phosphate")))
        )
        assertFalse(ids(report).contains("IRRITANT_VITAMIN_C"))
    }

    @Test
    fun percentagesAndBrackets_doNotHideAnIngredient() {
        val report = checker.analyze(
            listOf(ProductInput("Serum", listOf("Retinol 0.3%", "Parfum (Fragrance)", "Aqua (Water)")))
        )
        assertTrue(ids(report).contains("IRRITANT_RETINOID"))
        assertTrue(ids(report).contains("IRRITANT_FRAGRANCE"))
        assertEquals(3, report.recognisedCount)
    }

    // ---- Focus product and personal sensitivities -----------------------------------------

    @Test
    fun focusProduct_onlyReportsFindingsThatInvolveIt() {
        val scanned = ProductInput("Scanned", listOf("Aqua", "Glycerin"))
        val other = ProductInput("Other", listOf("Aqua", "Fragrance", "Retinol")) // has its own irritants

        val report = checker.analyze(listOf(scanned, other), focusIndex = 0)

        assertTrue(report.findings.isEmpty())
        assertEquals(listOf("Other"), report.comparedWith)
        assertEquals(OverallStatus.NO_KNOWN_CONFLICT, report.status)
    }

    @Test
    fun focusProduct_pairWithOtherProduct_isReported() {
        val scanned = ProductInput("Scanned", listOf("Glycolic Acid"))
        val other = ProductInput("Other", listOf("Retinol"))
        val report = checker.analyze(listOf(scanned, other), focusIndex = 0)
        assertTrue(ids(report).contains("RETINOID_ACID"))
    }

    @Test
    fun profileSensitivity_addsAPersonalNote() {
        val report = checker.analyze(
            listOf(ProductInput("Cream", listOf("Aqua", "Parfum"))),
            sensitivities = listOf("Fragrance")
        )
        val finding = report.findings.first { it.ruleId == "IRRITANT_FRAGRANCE" }
        assertTrue(finding.explanation.contains("You listed \"Fragrance\""))
    }

    @Test
    fun customSensitivityWord_isMatchedAgainstIngredientNames() {
        val report = checker.analyze(
            listOf(ProductInput("Cream", listOf("Aqua", "Lanolin"))),
            sensitivities = listOf("Lanolin")
        )
        assertTrue(ids(report).any { it.startsWith("SENSITIVITY_") })
    }

    // ---- Wording rules --------------------------------------------------------------------

    @Test
    fun scoreText_isAStatus_neverAPercentage() {
        val report = checker.analyze(listOf(ProductInput("X", listOf("Retinol", "Fragrance"))))
        assertFalse(report.scoreText.contains("%"))
        assertEquals("Possible irritation", report.scoreText)
    }

    @Test
    fun everyRuleHasAnExplanationAndAdvice() {
        IngredientRules.pairRules.forEach {
            assertTrue(it.id, it.why.isNotBlank() && it.advice.isNotBlank() && it.title.isNotBlank())
        }
        IngredientRules.irritantRules.values.forEach {
            assertTrue(it.group.name, it.why.isNotBlank() && it.advice.isNotBlank())
        }
    }
}
