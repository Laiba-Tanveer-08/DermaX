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
}