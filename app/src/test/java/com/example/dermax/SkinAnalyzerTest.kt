package com.example.dermax

import com.example.dermax.ai.SkinAnalyzer
import com.example.dermax.data.entity.User
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class SkinAnalyzerTest {

    private val analyzer = SkinAnalyzer()

    private fun user(skinType: String = "Combination", concerns: String = "") =
        User(id = 1, name = "Demo", skinType = skinType, concerns = concerns)

    @Test
    fun allValuesStayBetween0And100() {
        for (seed in 1L..50L) {
            val s = analyzer.analyze(user(concerns = "Acne,Dark spots"), null, null, "2026-12-19", seed)
            listOf(s.acne, s.redness, s.pigmentation, s.pores, s.healthScore, s.hydration, s.texture)
                .forEach { assertTrue(it in 0..100) }
        }
    }

    @Test
    fun resultIsAlwaysMarkedAsSample() {
        val s = analyzer.analyze(user(), null, null, "2026-12-19", 1L)
        assertTrue(s.isSample)
    }

    @Test
    fun sameSeedGivesSameResult() {
        val a = analyzer.analyze(user(), null, null, "2026-12-19", 7L)
        val b = analyzer.analyze(user(), null, null, "2026-12-19", 7L)
        assertEquals(a, b)
    }

    @Test
    fun acneConcernGivesHigherAcne() {
        for (seed in 1L..20L) {
            val withAcne = analyzer.analyze(user(concerns = "Acne"), null, null, "d", seed)
            val without = analyzer.analyze(user(concerns = "Dark spots"), null, null, "d", seed)
            assertTrue(withAcne.acne > without.acne)
        }
    }

    @Test
    fun drySkinHasLessHydrationThanOilySkin() {
        for (seed in 1L..20L) {
            val dry = analyzer.analyze(user(skinType = "Dry"), null, null, "d", seed)
            val oily = analyzer.analyze(user(skinType = "Oily"), null, null, "d", seed)
            assertTrue(dry.hydration < oily.hydration)
        }
    }

    @Test
    fun rescanStaysCloseToPreviousScan() {
        val first = analyzer.analyze(user(concerns = "Acne"), null, null, "2026-12-01", 1L)
        val second = analyzer.analyze(user(concerns = "Acne"), first, null, "2026-12-14", 2L)
        assertTrue(abs(second.acne - first.acne) <= 6)
        assertTrue(abs(second.pores - first.pores) <= 6)
    }
}