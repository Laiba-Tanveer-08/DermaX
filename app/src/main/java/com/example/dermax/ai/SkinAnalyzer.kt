package com.example.dermax.ai

import com.example.dermax.data.entity.SkinScan
import com.example.dermax.data.entity.User
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * SAMPLE skin analysis. It does NOT read the photo yet.
 * It creates realistic demo numbers from the user's profile and previous scan.
 * Every result is marked isSample = true. A real AI model will replace this later.
 */
class SkinAnalyzer {

    fun analyze(
        user: User,
        previous: SkinScan?,
        imagePath: String?,
        date: String,
        seed: Long
    ): SkinScan {
        val random = Random(seed)
        val concerns = user.concerns.split(",").map { it.trim().lowercase() }
        fun has(concern: String) = concerns.contains(concern)

        fun jitter(base: Int, from: Int, until: Int) =
            (base + random.nextInt(from, until + 1)).coerceIn(0, 100)

        // With a previous scan: stay close to it (tiny improvement). Without: start from the concerns.
        fun pick(old: Int?, base: Int) =
            if (old != null) jitter(old, -6, 3) else jitter(base, -8, 8)

        val acne = pick(previous?.acne, if (has("acne")) 55 else 25)
        val redness = pick(previous?.redness, if (has("dryness & barrier")) 45 else 25)
        val pigmentation = pick(previous?.pigmentation, if (has("dark spots")) 55 else 25)
        val pores = pick(
            previous?.pores,
            if (has("blackheads") || has("skin texture")) 55 else 35
        )

        val hydrationBase = baseHydration(user.skinType, has("dryness & barrier"))
        val hydration =
            if (previous != null && previous.hydration > 0) jitter(previous.hydration, -3, 6)
            else jitter(hydrationBase, -8, 8)

        val severity = acne * 0.3 + redness * 0.2 + pigmentation * 0.25 + pores * 0.25
        val healthScore =
            (100 - 0.3 * severity - 0.1 * (100 - hydration)).roundToInt().coerceIn(0, 100)

        val topConcern = listOf(
            "Acne" to acne,
            "Redness" to redness,
            "Dark spots" to pigmentation,
            "Pores" to pores
        ).maxByOrNull { it.second }?.first ?: "Acne"

        val advice = when {
            previous == null || previous.healthScore <= 0 ->
                "Start your routine and rescan in ${user.rescanIntervalDays} days to see changes."
            healthScore >= previous.healthScore - 3 ->
                "Your skin is stable or improving. Keep your current routine."
            else ->
                "Your score dropped a little. Use sunscreen daily and avoid layering strong actives."
        }

        return SkinScan(
            userId = user.id,
            date = date,
            imagePath = imagePath,
            acne = acne,
            redness = redness,
            pigmentation = pigmentation,
            pores = pores,
            healthScore = healthScore,
            hydration = hydration,
            blackheads = (pores * 0.3).roundToInt(),
            comedones = (acne * 0.15).roundToInt(),
            whiteheads = (acne * 0.1).roundToInt(),
            darkSpotCount = (pigmentation * 0.27).roundToInt(),
            texture = (100 - (pores * 0.4 + acne * 0.15)).roundToInt().coerceIn(0, 100),
            skinTypeDetected = detectSkinType(user.skinType, hydration),
            summary = "Sample analysis: ${topConcern.lowercase()} is the main area to work on. " +
                    "Skin health is $healthScore%.",
            advice = advice,
            isSample = true
        )
    }

    private fun baseHydration(skinType: String, dryConcern: Boolean): Int {
        val base = when (skinType.lowercase()) {
            "dry" -> 45
            "oily" -> 70
            "combination" -> 62
            "normal" -> 75
            "sensitive" -> 55
            else -> 60
        }
        return if (dryConcern) base - 10 else base
    }

    private fun detectSkinType(profileType: String, hydration: Int): String = when {
        profileType.isNotBlank() -> profileType
        hydration < 50 -> "Dry"
        hydration > 70 -> "Oily"
        else -> "Combination"
    }
}