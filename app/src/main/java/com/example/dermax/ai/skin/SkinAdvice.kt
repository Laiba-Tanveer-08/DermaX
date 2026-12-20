package com.example.dermax.ai.skin

/**
 * Turns a result + the saved profile into a short summary and next steps.
 * Wording is deliberately cautious: observations and general skincare habits, never a diagnosis.
 */
object SkinAdvice {

    data class AdviceText(val summary: String, val steps: List<String>)

    private fun Level?.atLeastMild() = this != null && this != Level.LOW
    private fun Level?.atLeastModerate() = this == Level.MODERATE || this == Level.HIGH

    fun build(
        result: SkinAnalysisResult,
        concerns: List<String>,
        sensitivities: List<String>,
        skinType: String
    ): AdviceText {
        val noticed = result.analyzedMetrics.filter { it.level.atLeastMild() }
        val summary = if (noticed.isEmpty()) {
            "No notable visible features were measured in this photo. This reflects one photo under its lighting only."
        } else {
            "Visible features measured in this photo: " +
                    noticed.joinToString(", ") { "${it.label.lowercase()} (${it.level!!.label.lowercase()})" } +
                    ". These are image measurements from one photo, not a diagnosis."
        }

        val steps = ArrayList<String>()
        val dark = result.metric(MetricKeys.DARK_SPOTS)?.takeIf { it.analyzed }
        val red = result.metric(MetricKeys.ACNE_LIKE)?.takeIf { it.analyzed }
        val redness = result.metric(MetricKeys.REDNESS)?.takeIf { it.analyzed }
        val tone = result.metric(MetricKeys.TONE)?.takeIf { it.analyzed }
        val texture = result.metric(MetricKeys.TEXTURE)?.takeIf { it.analyzed }

        if (dark?.level.atLeastMild()) {
            steps += "Dark spots tend to look darker with sun exposure, so daily broad-spectrum sunscreen is a common habit to consider."
        }
        if (red?.level.atLeastMild()) {
            steps += "Keep cleansing gentle and avoid picking at spots. If spots are painful, widespread or keep returning, a dermatologist can advise you."
        }
        if (redness?.level.atLeastModerate()) {
            steps += "For visible redness, fragrance-free, gentle products are usually a safer choice. See a dermatologist if redness persists, burns or itches."
        }
        if (tone?.level.atLeastModerate() || texture?.level.atLeastModerate()) {
            steps += "Tone and texture readings depend a lot on lighting and focus. Retake the photo in soft daylight to check whether they stay the same."
        }

        // Use the saved profile (only what the person actually saved)
        val saved = concerns.map { it.trim() }.filter { it.isNotEmpty() }
        if (saved.isNotEmpty()) {
            val unsupported = saved.filter { it in UNSUPPORTED_CONCERNS }
            val supported = saved - unsupported.toSet()
            if (supported.isNotEmpty()) {
                steps += "Your profile lists: ${supported.joinToString(", ")}. Check the matching results above and compare after your next scan."
            }
            if (unsupported.isNotEmpty()) {
                steps += "${unsupported.joinToString(", ")} cannot be reliably measured from a photo, so this scan does not report on it."
            }
        }
        val sens = sensitivities.map { it.trim() }.filter { it.isNotEmpty() }
        if (sens.isNotEmpty()) {
            steps += "Your profile lists sensitivities (${sens.joinToString(", ")}). Use Scan Product to check ingredient lists before adding new products."
        }
        if (skinType.isNotBlank()) {
            steps += "Your saved skin type is $skinType. A photo cannot confirm skin type, so this scan keeps your saved choice."
        }
        steps += "Rescan in about two weeks in similar lighting to see changes over time."
        return AdviceText(summary, steps)
    }

    /** Concerns from the profile chips that a normal photo cannot measure. */
    private val UNSUPPORTED_CONCERNS = setOf("Dryness & barrier", "Blackheads", "Comedones", "Whiteheads")
}
