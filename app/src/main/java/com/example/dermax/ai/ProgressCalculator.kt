package com.example.dermax.ai

import com.example.dermax.data.entity.SkinScan
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

/**
 * Turns saved scans into the numbers and words shown on the Progress screen.
 * Pure Kotlin (no Android classes), so it can be unit tested easily.
 */
object ProgressCalculator {

    enum class Range(val days: Int?) {
        LAST_30(30),
        LAST_90(90),
        ALL(null)
    }

    enum class Trend(val label: String) {
        IMPROVING("Improving"),
        STABLE("Stable"),
        NEEDS_ATTENTION("Needs attention")
    }

    /** First scan vs last scan of the chosen period. */
    data class Comparison(val before: SkinScan, val after: SkinScan) {
        val healthChange: Int get() = after.healthScore - before.healthScore
        val hydrationChange: Int get() = after.hydration - before.hydration

        // Pigmentation is "visible spots": a LOWER number is better.
        val spotsChange: Int get() = after.pigmentation - before.pigmentation
        val trend: Trend get() = trendFor(healthChange)
    }

    private val shortFormat = DateTimeFormatter.ofPattern("MMM d", Locale.US)
    private val longFormat = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US)

    private fun parse(date: String): LocalDate? = runCatching { LocalDate.parse(date) }.getOrNull()

    /** Scans inside the chosen period, oldest first. Dates are "yyyy-MM-dd". */
    fun filter(scans: List<SkinScan>, today: String, range: Range): List<SkinScan> {
        val sorted = scans.sortedWith(compareBy({ it.date }, { it.id }))
        val days = range.days ?: return sorted
        val todayDate = parse(today) ?: return sorted
        val cutoff = todayDate.minusDays(days.toLong()).toString() // ISO: yyyy-MM-dd
        return sorted.filter { it.date >= cutoff }
    }

    /** Needs the list oldest first (as returned by [filter]). Null when there are fewer than 2 scans. */
    fun compare(scans: List<SkinScan>): Comparison? =
        if (scans.size < 2) null else Comparison(scans.first(), scans.last())

    fun trendFor(healthChange: Int): Trend = when {
        healthChange >= 3 -> Trend.IMPROVING
        healthChange <= -3 -> Trend.NEEDS_ATTENTION
        else -> Trend.STABLE
    }

    /** The scans drawn as bars: the newest [max] ones, oldest first. */
    fun barScans(scans: List<SkinScan>, max: Int = 6): List<SkinScan> = scans.takeLast(max)

    // ---- Words for the screen ----

    fun shortDate(date: String): String = parse(date)?.format(shortFormat) ?: date

    fun longDate(date: String): String = parse(date)?.format(longFormat) ?: date

    fun comparisonTitle(c: Comparison): String =
        "${shortDate(c.before.date)} vs ${longDate(c.after.date)}"

    fun badgeText(c: Comparison): String = when (c.trend) {
        Trend.IMPROVING -> "${c.healthChange}% better"
        Trend.STABLE -> "Stable"
        Trend.NEEDS_ATTENTION -> "${abs(c.healthChange)}% lower"
    }

    fun statsLine(scan: SkinScan): String =
        "Health ${scan.healthScore}% · Hydration ${scan.hydration}%"

    private fun signed(value: Int) = if (value > 0) "+$value%" else "$value%"

    fun summaryText(scans: List<SkinScan>, comparison: Comparison?): String {
        if (scans.isEmpty()) {
            return "No scans in this period yet. Take a face scan to start tracking your skin."
        }
        if (comparison == null) {
            return "Only one scan in this period. Take another scan to see how your skin changes."
        }
        val sampleNote =
            if (scans.any { it.isSample }) " These are sample estimates, not medical advice." else ""
        return "Skin health went from ${comparison.before.healthScore}% to " +
                "${comparison.after.healthScore}% (${signed(comparison.healthChange)}). " +
                "Hydration changed by ${signed(comparison.hydrationChange)} and " +
                "visible spots by ${signed(comparison.spotsChange)}.$sampleNote"
    }
}