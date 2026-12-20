package com.example.dermax.ai.skin

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

/**
 * Runs on your computer (no phone needed): Android Studio -> right-click -> Run.
 * These tests build SYNTHETIC faces (a flat skin colour + noise + painted spots) and check that the
 * measurements react in the right direction. They do NOT prove accuracy on real faces.
 */
class SkinPixelAnalyzerTest {

    private val w = 512
    private val h = 640

    private fun rgb(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r.coerceIn(0, 255) shl 16) or (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255)

    private fun ellipse(cx: Float, cy: Float, rx: Float, ry: Float, points: Int = 36): FloatArray {
        val out = FloatArray(points * 2)
        for (i in 0 until points) {
            val t = 2.0 * Math.PI * i / points
            out[2 * i] = (cx + rx * Math.cos(t)).toFloat()
            out[2 * i + 1] = (cy + ry * Math.sin(t)).toFloat()
        }
        return out
    }

    private fun faceMask(): BooleanArray = FaceMask.build(
        w, h,
        ellipse(256f, 320f, 190f, 250f),
        listOf(ellipse(180f, 250f, 30f, 15f), ellipse(332f, 250f, 30f, 15f), FaceMask.convexHull(ellipse(256f, 470f, 50f, 20f)))
    )

    /** Flat skin colour with a little noise, then [paint] can change pixels. */
    private fun face(seed: Long = 1, paint: (IntArray) -> Unit = {}): IntArray {
        val px = IntArray(w * h) { rgb(40, 40, 40) }
        val rnd = Random(seed)
        for (i in px.indices) {
            val n = rnd.nextInt(7) - 3
            px[i] = rgb(225 + n, 175 + n, 150 + n)
        }
        paint(px)
        return px
    }

    private fun disc(px: IntArray, cx: Int, cy: Int, r: Int, color: Int) {
        for (y in cy - r..cy + r) for (x in cx - r..cx + r) {
            if ((x - cx) * (x - cx) + (y - cy) * (y - cy) <= r * r && x in 0 until w && y in 0 until h) px[y * w + x] = color
        }
    }

    /** 4 x 3 grid of well separated spots on the cheeks / forehead / chin. */
    private fun spotCenters(): List<Pair<Int, Int>> {
        val list = ArrayList<Pair<Int, Int>>()
        for (cx in listOf(170, 235, 300, 365)) for (cy in listOf(150, 340, 400)) list += cx to cy
        return list
    }

    private fun analyze(px: IntArray, faceWidth: Int = 500, sharpness: Double = 80.0): SkinAnalysisResult {
        val a = SkinPixelAnalyzer(px, w, h, faceMask())
        val q = a.quality()
        return SkinAnalysisResult(a.metrics(faceWidth, sharpness), q, faceWidth, SkinAnalysisConfig.ENGINE_VERSION)
    }

    // ---------------------------------------------------------------- face mask

    @Test
    fun faceMask_isRoughlyTheEllipse_andHolesAreRemoved() {
        val mask = faceMask()
        assertTrue("centre of face is skin", mask[320 * w + 256])
        assertFalse("corner is not skin", mask[5 * w + 5])
        assertFalse("left eye removed", mask[250 * w + 180])
        assertFalse("lips removed", mask[470 * w + 256])
        val area = mask.count { it }
        val ellipseArea = Math.PI * 190 * 250 * 0.92 * 0.92
        assertTrue("area $area vs $ellipseArea", area > ellipseArea * 0.85 && area < ellipseArea)
    }

    @Test
    fun convexHull_ofSquareWithInnerPoint_isTheSquare() {
        val hull = FaceMask.convexHull(floatArrayOf(0f, 0f, 10f, 0f, 10f, 10f, 0f, 10f, 5f, 5f))
        assertEquals(8, hull.size) // 4 corner points, the inner point is dropped
    }

    // ---------------------------------------------------------------- measurements

    @Test
    fun cleanFace_hasNoSpots_andLowEverything() {
        val r = analyze(face())
        assertEquals(0, r.metric(MetricKeys.DARK_SPOTS)!!.count)
        assertEquals(0, r.metric(MetricKeys.ACNE_LIKE)!!.count)
        assertEquals(Level.LOW, r.metric(MetricKeys.REDNESS)!!.level)
        assertEquals(Level.LOW, r.metric(MetricKeys.TONE)!!.level)
        assertEquals(Level.LOW, r.metric(MetricKeys.TEXTURE)!!.level)
    }

    @Test
    fun darkSpots_areCounted_andNotMixedWithRedSpots() {
        val centers = spotCenters()
        val px = face { for ((cx, cy) in centers) disc(it, cx, cy, 3, rgb(150, 112, 95)) }
        val r = analyze(px)
        val dark = r.metric(MetricKeys.DARK_SPOTS)!!
        assertTrue("dark count ${dark.count}", dark.count in 10..12)
        assertTrue("dark level", dark.level == Level.MODERATE || dark.level == Level.HIGH)
        assertTrue("red spots should stay low, got ${r.metric(MetricKeys.ACNE_LIKE)!!.count}", r.metric(MetricKeys.ACNE_LIKE)!!.count <= 1)
    }

    @Test
    fun redSpots_areCounted_andNotMixedWithDarkSpots() {
        val centers = spotCenters()
        val px = face { for ((cx, cy) in centers) disc(it, cx, cy, 3, rgb(215, 120, 115)) }
        val r = analyze(px)
        val red = r.metric(MetricKeys.ACNE_LIKE)!!
        assertTrue("red count ${red.count}", red.count in 10..12)
        assertTrue("dark spots should stay low, got ${r.metric(MetricKeys.DARK_SPOTS)!!.count}", r.metric(MetricKeys.DARK_SPOTS)!!.count <= 1)
    }

    @Test
    fun moreSpots_giveHigherIndex() {
        val few = analyze(face { for ((cx, cy) in spotCenters().take(3)) disc(it, cx, cy, 3, rgb(150, 112, 95)) })
        val many = analyze(face { for ((cx, cy) in spotCenters()) disc(it, cx, cy, 3, rgb(150, 112, 95)) })
        assertTrue(many.metric(MetricKeys.DARK_SPOTS)!!.index > few.metric(MetricKeys.DARK_SPOTS)!!.index)
    }

    @Test
    fun largeRedPatch_raisesDiffuseRedness() {
        val clean = analyze(face())
        val px = face { for (y in 250..420) for (x in 90..230) it[y * w + x] = rgb(225, 150, 135) }
        val r = analyze(px)
        val redness = r.metric(MetricKeys.REDNESS)!!
        assertTrue("redness ${redness.value} vs clean ${clean.metric(MetricKeys.REDNESS)!!.value}", redness.value > 8.0)
        assertTrue(redness.level != Level.LOW)
    }

    @Test
    fun smoothLightingGradient_doesNotMakeToneUneven() {
        val px = face { for (y in 0 until h) for (x in 0 until w) {
            val k = 0.85 + 0.15 * x / w // left side 15% darker than the right
            val c = it[y * w + x]
            it[y * w + x] = rgb((((c shr 16) and 0xFF) * k).toInt(), (((c shr 8) and 0xFF) * k).toInt(), ((c and 0xFF) * k).toInt())
        } }
        assertEquals(Level.LOW, analyze(px).metric(MetricKeys.TONE)!!.level)
    }

    @Test
    fun blotchyTone_scoresHigherThanEvenTone() {
        val even = analyze(face()).metric(MetricKeys.TONE)!!.value
        val rnd = Random(7)
        val px = face {
            var by = 0
            while (by < h) {
                var bx = 0
                while (bx < w) {
                    val dr = rnd.nextInt(41) - 20; val dg = rnd.nextInt(31) - 15
                    for (y in by until minOf(h, by + 48)) for (x in bx until minOf(w, bx + 48)) {
                        val c = it[y * w + x]
                        it[y * w + x] = rgb(((c shr 16) and 0xFF) + dr, ((c shr 8) and 0xFF) + dg, (c and 0xFF) + dg / 2)
                    }
                    bx += 48
                }
                by += 48
            }
        }
        val blotchy = analyze(px).metric(MetricKeys.TONE)!!.value
        assertTrue("blotchy $blotchy vs even $even", blotchy > even * 3 && blotchy > 2.0)
    }

    @Test
    fun noisierSkin_hasHigherTextureRoughness() {
        val smooth = analyze(face(seed = 3)).metric(MetricKeys.TEXTURE)!!.value
        val rnd = Random(9)
        val rough = analyze(face { for (i in it.indices) {
            val n = rnd.nextInt(21) - 10
            val c = it[i]
            it[i] = rgb(((c shr 16) and 0xFF) + n, ((c shr 8) and 0xFF) + n, (c and 0xFF) + n)
        } }).metric(MetricKeys.TEXTURE)!!.value
        assertTrue("rough $rough vs smooth $smooth", rough > smooth * 2)
    }

    // ---------------------------------------------------------------- honesty rules

    @Test
    fun poresAreNotAnalyzed_whenPhotoIsNotSharpOrCloseEnough() {
        val soft = analyze(face(), faceWidth = 500, sharpness = 60.0).metric(MetricKeys.PORES)!!
        val far = analyze(face(), faceWidth = 300, sharpness = 200.0).metric(MetricKeys.PORES)!!
        assertFalse(soft.analyzed); assertNull(soft.level)
        assertFalse(far.analyzed); assertNull(far.level)
        assertTrue(analyze(face(), faceWidth = 500, sharpness = 200.0).metric(MetricKeys.PORES)!!.analyzed)
    }

    @Test
    fun oilinessAndUnderEye_areNeverAnalyzed_andResultIsPartial() {
        val r = analyze(face())
        assertFalse(r.metric(MetricKeys.OILINESS)!!.analyzed)
        assertFalse(r.metric(MetricKeys.UNDER_EYE)!!.analyzed)
        assertEquals("PARTIAL", r.status)
        assertTrue(r.metrics.none { it.label.contains("hydration", ignoreCase = true) })
    }

    // ---------------------------------------------------------------- quality gate

    @Test
    fun quality_darkPhoto_isMeasuredDark() {
        val dark = IntArray(w * h) { rgb(40, 30, 25) }
        val q = SkinPixelAnalyzer(dark, w, h, faceMask()).quality()
        assertTrue(q.meanLuma < SkinAnalysisConfig.MIN_MEAN_LUMA)
    }

    @Test
    fun quality_blurredPhoto_hasLowerSharpnessThanSharp() {
        val sharp = SkinPixelAnalyzer(face(), w, h, faceMask()).quality().sharpness
        val flat = SkinPixelAnalyzer(IntArray(w * h) { rgb(225, 175, 150) }, w, h, faceMask()).quality().sharpness
        assertTrue("sharp $sharp flat $flat", sharp > SkinAnalysisConfig.MIN_SHARPNESS && flat < SkinAnalysisConfig.MIN_SHARPNESS)
    }

    @Test
    fun pixelChecks_returnTheRightReason() {
        fun q(mean: Double = 150.0, clip: Double = 0.0, sharp: Double = 100.0, skin: Int = 100_000) = QualityStats(mean, clip, sharp, skin)
        assertNull(SkinImageQualityChecker.checkPixels(q()))
        assertEquals(RejectReason.TOO_DARK, SkinImageQualityChecker.checkPixels(q(mean = 40.0)))
        assertEquals(RejectReason.TOO_BRIGHT, SkinImageQualityChecker.checkPixels(q(mean = 230.0)))
        assertEquals(RejectReason.TOO_BRIGHT, SkinImageQualityChecker.checkPixels(q(clip = 0.2)))
        assertEquals(RejectReason.BLURRY, SkinImageQualityChecker.checkPixels(q(sharp = 5.0)))
        assertEquals(RejectReason.SKIN_AREA_TOO_SMALL, SkinImageQualityChecker.checkPixels(q(skin = 1000)))
    }

    @Test
    fun faceChecks_returnTheRightReason() {
        fun g(count: Int = 1, l: Float = 400f, t: Float = 300f, r: Float = 900f, b: Float = 1000f, yaw: Float = 0f, second: Float = 0f) =
            FaceGeometry(1300, 1700, count, l, t, r, b, yaw, 0f, 0f, second)
        assertNull(SkinImageQualityChecker.checkFace(g()))
        assertEquals(RejectReason.NO_FACE, SkinImageQualityChecker.checkFace(g(count = 0)))
        assertEquals(RejectReason.MULTIPLE_FACES, SkinImageQualityChecker.checkFace(g(count = 2, second = 0.8f)))
        assertNull("a tiny background face is ignored", SkinImageQualityChecker.checkFace(g(count = 2, second = 0.05f)))
        assertEquals(RejectReason.FACE_TOO_SMALL, SkinImageQualityChecker.checkFace(g(l = 600f, r = 800f)))
        assertEquals(RejectReason.FACE_CUT_OFF, SkinImageQualityChecker.checkFace(g(l = -50f)))
        assertEquals(RejectReason.FACE_CUT_OFF, SkinImageQualityChecker.checkFace(g(b = 1699f)))
        assertEquals(RejectReason.FACE_TURNED, SkinImageQualityChecker.checkFace(g(yaw = 35f)))
        assertEquals(RejectReason.IMAGE_TOO_SMALL, SkinImageQualityChecker.checkImageSize(300, 400))
        assertNull(SkinImageQualityChecker.checkImageSize(1200, 1600))
    }

    // ---------------------------------------------------------------- advice

    @Test
    fun advice_usesOnlySavedProfile_andNeverPromisesHydration() {
        val r = analyze(face())
        val none = SkinAdvice.build(r, emptyList(), emptyList(), "")
        assertTrue(none.steps.none { it.contains("Your profile lists") })
        val withProfile = SkinAdvice.build(r, listOf("Dark spots", "Dryness & barrier"), listOf("Fragrance"), "Combination")
        assertTrue(withProfile.steps.any { it.contains("Dark spots") })
        assertTrue(withProfile.steps.any { it.contains("cannot be reliably measured") })
        assertTrue(withProfile.steps.any { it.contains("Fragrance") })
        assertNotNull(withProfile.summary)
    }
}
