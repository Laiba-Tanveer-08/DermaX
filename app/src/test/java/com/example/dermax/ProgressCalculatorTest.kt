package com.example.dermax

import com.example.dermax.ai.ProgressCalculator
import com.example.dermax.ai.ProgressCalculator.Range
import com.example.dermax.ai.ProgressCalculator.Trend
import com.example.dermax.data.entity.SkinScan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProgressCalculatorTest {

    private fun scan(
        date: String,
        health: Int = 70,
        hydration: Int = 50,
        pigmentation: Int = 40,
        sample: Boolean = false,
        id: Long = 0
    ) = SkinScan(
        id = id, userId = 1, date = date,
        acne = 30, redness = 30, pigmentation = pigmentation, pores = 30,
        healthScore = health, hydration = hydration, isSample = sample
    )

    private val today = "2026-12-20"

    @Test
    fun last30DaysKeepsOnlyRecentScans() {
        val scans = listOf(scan("2026-10-01"), scan("2026-11-25"), scan("2026-12-19"))
        val result = ProgressCalculator.filter(scans, today, Range.LAST_30)
        assertEquals(listOf("2026-11-25", "2026-12-19"), result.map { it.date })
    }

    @Test
    fun last90DaysKeepsOlderScansToo() {
        val scans = listOf(scan("2026-07-01"), scan("2026-10-01"), scan("2026-12-19"))
        val result = ProgressCalculator.filter(scans, today, Range.LAST_90)
        assertEquals(listOf("2026-10-01", "2026-12-19"), result.map { it.date })
    }

    @Test
    fun allKeepsEverythingOldestFirst() {
        val scans = listOf(scan("2026-12-19"), scan("2025-01-01"), scan("2026-10-01"))
        val result = ProgressCalculator.filter(scans, today, Range.ALL)
        assertEquals(listOf("2025-01-01", "2026-10-01", "2026-12-19"), result.map { it.date })
    }

    @Test
    fun sameDayScansStayInSavedOrder() {
        val scans = listOf(scan("2026-12-19", id = 5), scan("2026-12-19", id = 2))
        val result = ProgressCalculator.filter(scans, today, Range.ALL)
        assertEquals(listOf(2L, 5L), result.map { it.id })
    }

    @Test
    fun badTodayDateDoesNotCrashAndKeepsAll() {
        val scans = listOf(scan("2026-01-01"), scan("2026-12-19"))
        assertEquals(2, ProgressCalculator.filter(scans, "not a date", Range.LAST_30).size)
    }

    @Test
    fun compareNeedsAtLeastTwoScans() {
        assertNull(ProgressCalculator.compare(emptyList()))
        assertNull(ProgressCalculator.compare(listOf(scan("2026-12-01"))))
    }

    @Test
    fun compareUsesFirstAndLastScan() {
        val scans = listOf(
            scan("2026-11-18", health = 72, hydration = 60, pigmentation = 55),
            scan("2026-12-01", health = 10),
            scan("2026-12-14", health = 86, hydration = 74, pigmentation = 35)
        )
        val c = ProgressCalculator.compare(scans)
        assertNotNull(c)
        assertEquals(14, c!!.healthChange)
        assertEquals(14, c.hydrationChange)
        assertEquals(-20, c.spotsChange) // fewer spots is good
        assertEquals(Trend.IMPROVING, c.trend)
    }

    @Test
    fun trendThresholds() {
        assertEquals(Trend.IMPROVING, ProgressCalculator.trendFor(3))
        assertEquals(Trend.STABLE, ProgressCalculator.trendFor(2))
        assertEquals(Trend.STABLE, ProgressCalculator.trendFor(-2))
        assertEquals(Trend.NEEDS_ATTENTION, ProgressCalculator.trendFor(-3))
    }

    @Test
    fun badgeTextMatchesTrend() {
        val better = ProgressCalculator.compare(listOf(scan("2026-11-01", health = 60), scan("2026-12-01", health = 74)))!!
        val worse = ProgressCalculator.compare(listOf(scan("2026-11-01", health = 74), scan("2026-12-01", health = 60)))!!
        val same = ProgressCalculator.compare(listOf(scan("2026-11-01", health = 70), scan("2026-12-01", health = 71)))!!
        assertEquals("14% better", ProgressCalculator.badgeText(better))
        assertEquals("14% lower", ProgressCalculator.badgeText(worse))
        assertEquals("Stable", ProgressCalculator.badgeText(same))
    }

    @Test
    fun barScansKeepsNewestSix() {
        val scans = (1..9).map { scan("2026-12-%02d".format(it)) }
        val bars = ProgressCalculator.barScans(scans)
        assertEquals(6, bars.size)
        assertEquals("2026-12-04", bars.first().date)
        assertEquals("2026-12-09", bars.last().date)
    }

    @Test
    fun datesAreFormattedForTheScreen() {
        assertEquals("Nov 18", ProgressCalculator.shortDate("2026-11-18"))
        assertEquals("Dec 14, 2026", ProgressCalculator.longDate("2026-12-14"))
        assertEquals("oops", ProgressCalculator.shortDate("oops")) // never crashes
    }

    @Test
    fun comparisonTitleShowsBothDates() {
        val c = ProgressCalculator.compare(listOf(scan("2026-11-18"), scan("2026-12-14")))!!
        assertEquals("Nov 18 vs Dec 14, 2026", ProgressCalculator.comparisonTitle(c))
    }

    @Test
    fun summaryHandlesEmptyAndSingleScan() {
        assertTrue(ProgressCalculator.summaryText(emptyList(), null).startsWith("No scans"))
        val one = listOf(scan("2026-12-01"))
        assertTrue(ProgressCalculator.summaryText(one, null).startsWith("Only one scan"))
    }

    @Test
    fun summaryMentionsSampleOnlyForSampleScans() {
        val sample = listOf(scan("2026-11-01", sample = true), scan("2026-12-01", sample = true))
        val real = listOf(scan("2026-11-01"), scan("2026-12-01"))
        val withNote = ProgressCalculator.summaryText(sample, ProgressCalculator.compare(sample))
        val withoutNote = ProgressCalculator.summaryText(real, ProgressCalculator.compare(real))
        assertTrue(withNote.contains("sample estimates"))
        assertTrue(!withoutNote.contains("sample estimates"))
    }

    @Test
    fun summaryShowsSignedChanges() {
        val scans = listOf(
            scan("2026-11-01", health = 60, hydration = 50, pigmentation = 50),
            scan("2026-12-01", health = 70, hydration = 45, pigmentation = 40)
        )
        val text = ProgressCalculator.summaryText(scans, ProgressCalculator.compare(scans))
        assertTrue(text.contains("from 60% to 70% (+10%)"))
        assertTrue(text.contains("Hydration changed by -5%"))
        assertTrue(text.contains("visible spots by -10%"))
    }

    // ---- real scans, filters that look the same, chart columns ----

    private fun realScan(date: String, acne: Int = 30, redness: Int = 30, spots: Int = 40) = SkinScan(
        userId = 1, date = date, acne = acne, redness = redness, pigmentation = spots, pores = 0
    ) // healthScore and hydration stay 0, like a real face scan

    @Test
    fun realScansGetAHealthScoreFromWhatWasMeasured() {
        assertEquals(67, ProgressCalculator.healthOf(realScan("2026-12-01")))
        assertEquals(0, ProgressCalculator.healthOf(realScan("2026-12-01", 0, 0, 0)))
        assertEquals(86, ProgressCalculator.healthOf(scan("2026-12-01", health = 86)))
    }

    @Test
    fun realScansShowATrendAndNoMadeUpHydration() {
        val c = ProgressCalculator.compare(
            listOf(realScan("2026-12-01", 50, 40, 60), realScan("2026-12-14", 30, 30, 40))
        )!!
        assertEquals(Trend.IMPROVING, c.trend)
        val text = ProgressCalculator.summaryText(listOf(c.before, c.after), c)
        assertTrue(!text.contains("Hydration"))
        assertEquals("Skin health 67% · Spots 40%", ProgressCalculator.statsLine(realScan("2026-12-01")))
    }

    @Test
    fun filtersThatLookTheSameAreExplained() {
        val recent = listOf(scan("2026-12-04"), scan("2026-12-10"), scan("2026-12-18"))
        assertTrue(ProgressCalculator.rangeNote(recent, today, Range.LAST_30)!!.contains("same scans"))
        assertNotNull(ProgressCalculator.rangeNote(recent, today, Range.LAST_90))
        assertNotNull(ProgressCalculator.rangeNote(recent, today, Range.ALL))

        val mixed = listOf(scan("2026-06-01"), scan("2026-10-20"), scan("2026-12-10"), scan("2026-12-18"))
        assertNull(ProgressCalculator.rangeNote(mixed, today, Range.LAST_30))
        assertNull(ProgressCalculator.rangeNote(mixed, today, Range.LAST_90))
        assertNull(ProgressCalculator.rangeNote(mixed, today, Range.ALL))
    }

    @Test
    fun periodLineShowsDatesAndCount() {
        val scans = listOf(scan("2026-12-04"), scan("2026-12-10"), scan("2026-12-18"))
        assertEquals("Dec 4 – Dec 18 · 3 scans", ProgressCalculator.periodLine(scans))
        assertNull(ProgressCalculator.periodLine(emptyList()))
    }

    @Test
    fun longHistoriesAreGroupedByWeekOrMonth() {
        val few = listOf(scan("2026-12-04"), scan("2026-12-10"))
        assertEquals(2, ProgressCalculator.columns(few, Range.LAST_90).size)

        val twelveDays = (1..12).map { scan("2026-12-%02d".format(it)) }
        assertEquals(6, ProgressCalculator.columns(twelveDays, Range.LAST_30).size)
        val weekly = ProgressCalculator.columns(twelveDays, Range.LAST_90)
        assertTrue(weekly.size < 6 && weekly.first().label.startsWith("Wk "))

        val months = (3..12).map { scan("2026-%02d-15".format(it)) }
        val monthly = ProgressCalculator.columns(months, Range.ALL)
        assertEquals(6, monthly.size)
        assertEquals("Dec", monthly.last().label)
    }
}
