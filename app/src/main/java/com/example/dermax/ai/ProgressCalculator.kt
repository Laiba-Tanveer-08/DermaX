package com.example.dermax.ai

import com.example.dermax.data.entity.SkinScan
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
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

    /**
     * Overall skin score of one scan (0-100, higher is better).
     *  - Demo scans have a saved health score: use it.
     *  - Real face scans do NOT measure health or hydration (they are saved as 0), so the score is
     *    worked out from what the scan did measure: 100 minus the average of acne, redness and dark spots.
     *    A measure that was "not analyzed" (saved as 0) is left out. 0 if nothing was measured.
     */
    fun healthOf(scan: SkinScan): Int {
        if (scan.healthScore > 0) return scan.healthScore
        val measured = listOf(scan.acne, scan.redness, scan.pigmentation).filter { it > 0 }
        return if (measured.isEmpty()) 0 else 100 - measured.average().toInt()
    }

    /** First scan vs last scan of the chosen period. */
    data class Comparison(val before: SkinScan, val after: SkinScan) {
        val healthChange: Int get() = healthOf(after) - healthOf(before)

        /** Only meaningful when [hydrationMeasured] (real face scans cannot measure hydration). */
        val hydrationChange: Int get() = after.hydration - before.hydration
        val hydrationMeasured: Boolean get() = before.hydration > 0 && after.hydration > 0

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
        if (scan.hydration > 0) "Health ${healthOf(scan)}% · Hydration ${scan.hydration}%"
        else "Skin health ${healthOf(scan)}% · Spots ${scan.pigmentation}%"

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
        val changes = if (comparison.hydrationMeasured) {
            "Hydration changed by ${signed(comparison.hydrationChange)} and " +
                    "visible spots by ${signed(comparison.spotsChange)}."
        } else {
            "Visible spots changed by ${signed(comparison.spotsChange)}."
        }
        return "Skin health went from ${healthOf(comparison.before)}% to " +
                "${healthOf(comparison.after)}% (${signed(comparison.healthChange)}). " +
                "$changes$sampleNote"
    }
    // ---- What each time filter is showing ----

    /**
     * "Dec 4 – Dec 18 · 3 scans" for the period that is on screen.
     * Null when there are no scans.
     */
    fun periodLine(scans: List<SkinScan>): String? {
        if (scans.isEmpty()) return null
        val count = if (scans.size == 1) "1 scan" else "${scans.size} scans"
        val first = shortDate(scans.first().date)
        val last = shortDate(scans.last().date)
        return if (first == last) "$first · $count" else "$first – $last · $count"
    }

    /**
     * Explains WHY a filter looks the same as another one. With scans that are all recent,
     * 30 days, 3 months and All contain exactly the same scans, and that used to look like a bug.
     * Null when this filter really shows something different.
     */
    fun rangeNote(all: List<SkinScan>, today: String, range: Range): String? {
        if (all.isEmpty()) return null
        val in30 = filter(all, today, Range.LAST_30).size
        val in90 = filter(all, today, Range.LAST_90).size
        val total = all.size
        return when (range) {
            Range.LAST_30 ->
                if (in30 == total) "All your scans are from the last 30 days, so 3 months and All show the " +
                        "same scans for now. They will differ once you have older scans." else null
            Range.LAST_90 ->
                if (in90 == in30) "You have no scans between 30 days and 3 months old yet, " +
                        "so this matches the 30 days view." else null
            Range.ALL ->
                if (total == in90) "You have no scans older than 3 months yet, " +
                        "so this matches the 3 months view." else null
        }
    }

    /** One column of the trend chart. */
    data class BarColumn(val label: String, val health: Int, val spots: Int, val detail: String = "")

    private val timeFormat = DateTimeFormatter.ofPattern("h:mm a", Locale.US)

    private fun timeOf(scan: SkinScan): String? =
        if (scan.createdAt <= 0L) null
        else Instant.ofEpochMilli(scan.createdAt).atZone(ZoneId.systemDefault()).format(timeFormat)

    /**
     * The columns of the trend chart, oldest first, at most [max].
     *  - Up to [max] scans: one column per scan (so a few scans never get blurred together).
     *  - More scans: 3 months groups them by week and All groups them by month (averages), so a long
     *    history still fits and the three filters really look different.
     *  - 30 days with many scans: the newest [max] scans.
     */
    fun columns(scans: List<SkinScan>, range: Range, max: Int = 6): List<BarColumn> {
        // Two scans on the same day would both say "Dec 20", so those also show the time of the scan.
        val sameDay = scans.groupingBy { it.date }.eachCount().filterValues { it > 1 }.keys
        fun single(scan: SkinScan): BarColumn {
            val time = timeOf(scan)
            val label = if (scan.date in sameDay && time != null) shortDate(scan.date) + "\n" + time else shortDate(scan.date)
            val whenText = longDate(scan.date) + (time?.let { ", $it" } ?: "")
            val detail = "$whenText: skin health ${healthOf(scan)}%, visible spots ${scan.pigmentation}%" +
                    if (scan.isSample) " (demo data)" else ""
            return BarColumn(label, healthOf(scan), scan.pigmentation, detail)
        }
        if (scans.size <= max || range == Range.LAST_30) return barScans(scans, max).map { single(it) }

        val groups = LinkedHashMap<String, MutableList<SkinScan>>()
        scans.forEach { scan ->
            val date = parse(scan.date)
            val key = when {
                date == null -> scan.date
                range == Range.LAST_90 -> date.minusDays((date.dayOfWeek.value - 1).toLong()).toString()
                else -> date.withDayOfMonth(1).toString()
            }
            groups.getOrPut(key) { mutableListOf() }.add(scan)
        }
        return groups.entries.toList().takeLast(max).map { (key, list) ->
            val label = parse(key)?.format(
                if (range == Range.LAST_90) DateTimeFormatter.ofPattern("'Wk' MMM d", Locale.US)
                else DateTimeFormatter.ofPattern("MMM", Locale.US)
            ) ?: key
            val h = list.map { healthOf(it) }.average().toInt()
            val sp = list.map { it.pigmentation }.average().toInt()
            BarColumn(label, h, sp, "$label (average of ${list.size} scans): skin health $h%, visible spots $sp%")
        }
    }
}