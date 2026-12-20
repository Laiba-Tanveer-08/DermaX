package com.example.dermax.ai.skin

import com.example.dermax.ai.skin.SkinAnalysisConfig as C

/**
 * Measures visible skin features from the pixels of ONE face crop.
 *
 * This is classic image processing (colour maths + blob finding). It is NOT a trained AI model.
 * It has no Android classes, so it can be unit tested on a normal PC.
 *
 * @param rgb  ARGB pixels (Bitmap.getPixels order), size = width * height
 * @param mask true where the pixel is facial skin (eyes, brows, lips already removed)
 */
class SkinPixelAnalyzer(
    private val rgb: IntArray,
    private val width: Int,
    private val height: Int,
    private val mask: BooleanArray
) {
    private val n = width * height
    private val luma = FloatArray(n)
    private val labL = FloatArray(n)
    private val labA = FloatArray(n)
    private val labB = FloatArray(n)

    /** Skin pixels that are neither deep shadow nor blown-out white. */
    private val valid = BooleanArray(n)

    /** Valid pixels that are also away from the mask edge. Every detector only looks at these. */
    private val eligible: BooleanArray by lazy { erode(valid, C.EDGE_ERODE_RADIUS) }
    private val eligibleCount: Int by lazy { eligible.count { it } }

    init {
        require(rgb.size == n && mask.size == n) { "rgb and mask must have width*height entries" }
        for (i in 0 until n) {
            val p = rgb[i]
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            luma[i] = 0.299f * r + 0.587f * g + 0.114f * b

            val rl = LINEAR[r]; val gl = LINEAR[g]; val bl = LINEAR[b]
            val x = (0.4124564f * rl + 0.3575761f * gl + 0.1804375f * bl) / 0.95047f
            val y = 0.2126729f * rl + 0.7151522f * gl + 0.0721750f * bl
            val z = (0.0193339f * rl + 0.1191920f * gl + 0.9503041f * bl) / 1.08883f
            val fx = labF(x); val fy = labF(y); val fz = labF(z)
            labL[i] = 116f * fy - 16f
            labA[i] = 500f * (fx - fy)
            labB[i] = 200f * (fy - fz)

            valid[i] = mask[i] && luma[i] >= 25f && luma[i] <= 253f
        }
    }

    // ------------------------------------------------------------------ quality

    /** Brightness, glare, sharpness and amount of measurable skin. */
    fun quality(): QualityStats {
        var sum = 0.0
        var clipped = 0
        var count = 0
        for (i in 0 until n) if (mask[i]) {
            sum += luma[i]
            if (luma[i] >= 250f) clipped++
            count++
        }
        val mean = if (count > 0) sum / count else 0.0
        val clippedFraction = if (count > 0) clipped.toDouble() / count else 0.0

        // Sharpness = variance of the Laplacian (a standard focus measure)
        var lapSum = 0.0
        var lapSq = 0.0
        var lapCount = 0
        for (y in 1 until height - 1) for (x in 1 until width - 1) {
            val i = y * width + x
            if (!mask[i]) continue
            val lap = 4f * luma[i] - luma[i - 1] - luma[i + 1] - luma[i - width] - luma[i + width]
            lapSum += lap
            lapSq += lap.toDouble() * lap
            lapCount++
        }
        val sharpness = if (lapCount > 0) lapSq / lapCount - (lapSum / lapCount) * (lapSum / lapCount) else 0.0

        return QualityStats(mean, clippedFraction, sharpness, eligibleCount)
    }

    // ------------------------------------------------------------------ metrics

    fun metrics(sourceFaceWidthPx: Int, sharpness: Double): List<MetricResult> {
        val elig = eligible
        val total = eligibleCount
        if (total == 0) return emptyList()

        val lSmooth = boxMean(labL, valid, 1)
        val aSmooth = boxMean(labA, valid, 1)
        val lLocal = boxMean(labL, valid, C.LOCAL_RADIUS)
        val aLocal = boxMean(labA, valid, C.LOCAL_RADIUS)

        val darkFlag = BooleanArray(n)
        val redFlag = BooleanArray(n)
        for (i in 0 until n) if (elig[i]) {
            val dL = lSmooth[i] - lLocal[i]
            val dA = aSmooth[i] - aLocal[i]
            if (dL < -C.DARK_SPOT_DELTA_L && dA < C.DARK_SPOT_MAX_REDNESS) darkFlag[i] = true
            if (dA > C.RED_SPOT_DELTA_A) redFlag[i] = true
        }

        val spotPixels = BooleanArray(n) // pixels belonging to an accepted spot (used to keep texture/tone clean)
        val dark = findBlobs(darkFlag, C.SPOT_MIN_AREA, C.SPOT_MAX_AREA, spotPixels)
        val red = findBlobs(redFlag, C.SPOT_MIN_AREA, C.SPOT_MAX_AREA, spotPixels)

        val out = ArrayList<MetricResult>()
        out += spotMetric(
            MetricKeys.ACNE_LIKE, "Acne-like red spots", red, total, C.RED_SPOT_COUNT,
            "Counts small red, roundish spots. It cannot tell acne from other red marks, and it cannot tell blackheads, " +
                    "whiteheads or comedones apart. This is not a diagnosis."
        )
        out += rednessMetric(elig, total)
        out += spotMetric(
            MetricKeys.DARK_SPOTS, "Dark spots", dark, total, C.DARK_SPOT_COUNT,
            "Counts small spots darker than the skin around them. Moles, freckles, shadows, stubble and hair can also be counted."
        )
        out += toneMetric(elig, spotPixels)
        out += textureMetric(elig, spotPixels)
        out += poresMetric(elig, spotPixels, total, sourceFaceWidthPx, sharpness)

        out += notAnalyzed(
            MetricKeys.OILINESS, "Oiliness",
            "Not analyzed. Shine in a photo depends mostly on lighting and the camera flash, so it cannot be measured reliably."
        )
        out += notAnalyzed(
            MetricKeys.UNDER_EYE, "Under-eye appearance",
            "Not analyzed. Dark circles depend on lighting, shadows and head angle, which this method cannot separate reliably."
        )
        return out
    }

    private fun spotMetric(
        key: String, label: String, blobs: List<Blob>, total: Int,
        thresholds: C.Thresholds, note: String
    ): MetricResult {
        val count = blobs.size
        val coverage = blobs.sumOf { it.area }.toDouble() / total * 100.0
        val plural = if (count == 1) "spot" else "spots"
        return MetricResult(
            key, label, true, thresholds.level(count.toDouble()), thresholds.index(count.toDouble()),
            count.toDouble(), count, "$count $plural found, covering ${fmt(coverage)}% of the measured skin", note
        )
    }

    private fun rednessMetric(elig: BooleanArray, total: Int): MetricResult {
        val aWide = boxMean(labA, valid, C.DIFFUSE_RED_RADIUS)
        val median = median(aWide, elig, -40f, 80f)
        var flagged = 0
        for (i in 0 until n) if (elig[i] && aWide[i] - median > C.DIFFUSE_RED_DELTA_A) flagged++
        val coverage = flagged.toDouble() / total * 100.0
        val t = C.REDNESS_COVERAGE_PCT
        return MetricResult(
            MetricKeys.REDNESS, "Redness", true, t.level(coverage), t.index(coverage), coverage, -1,
            "${fmt(coverage)}% of the measured skin looks redder than the rest of your face",
            "Compared with your own average skin tone in this photo. Warm light, flushing, exercise and make-up change it."
        )
    }

    private fun toneMetric(elig: BooleanArray, spotPixels: BooleanArray): MetricResult {
        val block = C.TONE_BLOCK
        val xs = ArrayList<Double>(); val ys = ArrayList<Double>()
        val ls = ArrayList<Double>(); val aa = ArrayList<Double>(); val bs = ArrayList<Double>()
        var by = 0
        while (by + block <= height) {
            var bx = 0
            while (bx + block <= width) {
                var cnt = 0; var sl = 0.0; var sa = 0.0; var sb = 0.0
                for (y in by until by + block) for (x in bx until bx + block) {
                    val i = y * width + x
                    if (elig[i] && !spotPixels[i]) {
                        cnt++; sl += labL[i]; sa += labA[i]; sb += labB[i]
                    }
                }
                if (cnt >= 0.6 * block * block) {
                    xs += (bx + block / 2.0) / width
                    ys += (by + block / 2.0) / height
                    ls += sl / cnt; aa += sa / cnt; bs += sb / cnt
                }
                bx += block
            }
            by += block
        }
        if (xs.size < C.TONE_MIN_BLOCKS) {
            return notAnalyzed(MetricKeys.TONE, "Uneven skin tone", "Not analyzed. Too little clear skin was visible to compare areas of the face.")
        }
        // Remove the smooth lighting gradient (one side of the face brighter) before measuring variation.
        val value = Math.sqrt(residualVariance(xs, ys, ls) + residualVariance(xs, ys, aa) + residualVariance(xs, ys, bs))
        val t = C.TONE_VARIATION
        return MetricResult(
            MetricKeys.TONE, "Uneven skin tone", true, t.level(value), t.index(value), value, -1,
            "Colour variation between areas of the face: ${fmt(value)} (lower means more even)",
            "A smooth left-to-right or top-to-bottom lighting gradient is removed first, but strong or uneven lighting can still affect this."
        )
    }

    private fun textureMetric(elig: BooleanArray, spotPixels: BooleanArray): MetricResult {
        val mean = boxMean(labL, valid, C.TEXTURE_RADIUS)
        var s = 0.0; var sq = 0.0; var cnt = 0
        for (i in 0 until n) if (elig[i] && !spotPixels[i]) {
            val hp = (labL[i] - mean[i]).toDouble()
            s += hp; sq += hp * hp; cnt++
        }
        if (cnt < 1000) return notAnalyzed(MetricKeys.TEXTURE, "Texture irregularities", "Not analyzed. Not enough clear skin was visible.")
        val std = Math.sqrt(maxOf(0.0, sq / cnt - (s / cnt) * (s / cnt)))
        val t = C.TEXTURE_ROUGHNESS
        return MetricResult(
            MetricKeys.TEXTURE, "Texture irregularities", true, t.level(std), t.index(std), std, -1,
            "Fine-detail roughness: ${fmt(std)} (lower means smoother)",
            "Depends strongly on photo sharpness, noise, beauty filters and lighting angle."
        )
    }

    private fun poresMetric(
        elig: BooleanArray, spotPixels: BooleanArray, total: Int, sourceFaceWidthPx: Int, sharpness: Double
    ): MetricResult {
        if (sharpness < C.PORE_MIN_SHARPNESS || sourceFaceWidthPx < C.PORE_MIN_FACE_WIDTH_PX) {
            return notAnalyzed(
                MetricKeys.PORES, "Visible pores",
                "Not analyzed. Pores need a very sharp, close-up photo (face at least ${C.PORE_MIN_FACE_WIDTH_PX}px wide and in focus)."
            )
        }
        val local = boxMean(labL, valid, C.PORE_RADIUS)
        val flag = BooleanArray(n)
        for (i in 0 until n) if (elig[i] && !spotPixels[i] && labL[i] - local[i] < -C.PORE_DELTA_L) flag[i] = true
        val dots = findBlobs(flag, C.PORE_MIN_AREA, C.PORE_MAX_AREA, null)
        val density = dots.size.toDouble() / total * 10_000.0
        val t = C.PORE_DENSITY
        return MetricResult(
            MetricKeys.PORES, "Visible pores", true, t.level(density), t.index(density), density, dots.size,
            "About ${dots.size} small pore-like dots found",
            "Counts tiny dark dots. Hair, stubble and noise can also be counted, so treat it as a rough estimate."
        )
    }

    private fun notAnalyzed(key: String, label: String, note: String) =
        MetricResult(key, label, false, null, 0, 0.0, -1, "Not analyzed", note)

    // ------------------------------------------------------------------ helpers

    /** Mean of [values] over the [within] pixels inside a (2r+1) square window. Uses integral images (fast). */
    private fun boxMean(values: FloatArray, within: BooleanArray, r: Int): FloatArray {
        val w1 = width + 1
        val sum = DoubleArray(w1 * (height + 1))
        val cnt = IntArray(w1 * (height + 1))
        for (y in 0 until height) {
            var rowSum = 0.0
            var rowCnt = 0
            for (x in 0 until width) {
                val i = y * width + x
                if (within[i]) { rowSum += values[i]; rowCnt++ }
                sum[(y + 1) * w1 + x + 1] = sum[y * w1 + x + 1] + rowSum
                cnt[(y + 1) * w1 + x + 1] = cnt[y * w1 + x + 1] + rowCnt
            }
        }
        val out = FloatArray(n)
        for (y in 0 until height) {
            val y0 = maxOf(0, y - r); val y1 = minOf(height, y + r + 1)
            for (x in 0 until width) {
                val x0 = maxOf(0, x - r); val x1 = minOf(width, x + r + 1)
                val c = cnt[y1 * w1 + x1] - cnt[y0 * w1 + x1] - cnt[y1 * w1 + x0] + cnt[y0 * w1 + x0]
                val i = y * width + x
                out[i] = if (c > 0) {
                    ((sum[y1 * w1 + x1] - sum[y0 * w1 + x1] - sum[y1 * w1 + x0] + sum[y0 * w1 + x0]) / c).toFloat()
                } else values[i]
            }
        }
        return out
    }

    /** Keeps only pixels whose whole (2r+1) square window is inside [src]. */
    private fun erode(src: BooleanArray, r: Int): BooleanArray {
        val w1 = width + 1
        val cnt = IntArray(w1 * (height + 1))
        for (y in 0 until height) {
            var rowCnt = 0
            for (x in 0 until width) {
                if (src[y * width + x]) rowCnt++
                cnt[(y + 1) * w1 + x + 1] = cnt[y * w1 + x + 1] + rowCnt
            }
        }
        val side = 2 * r + 1
        val out = BooleanArray(n)
        for (y in r until height - r) for (x in r until width - r) {
            val y0 = y - r; val y1 = y + r + 1; val x0 = x - r; val x1 = x + r + 1
            val c = cnt[y1 * w1 + x1] - cnt[y0 * w1 + x1] - cnt[y1 * w1 + x0] + cnt[y0 * w1 + x0]
            out[y * width + x] = c == side * side
        }
        return out
    }

    private class Blob(val area: Int)

    /**
     * Groups touching flagged pixels (4-neighbour) and keeps the groups that look like a small round spot:
     * right size, reasonably filled bounding box, not a long thin line (a hair or an edge).
     * Accepted pixels are written into [accepted] if given.
     */
    private fun findBlobs(flag: BooleanArray, minArea: Int, maxArea: Int, accepted: BooleanArray?): List<Blob> {
        val visited = BooleanArray(n)
        val queue = IntArray(n)
        var tail = 0
        val blobs = ArrayList<Blob>()
        for (start in 0 until n) {
            if (!flag[start] || visited[start]) continue
            val begin = tail
            queue[tail++] = start
            visited[start] = true
            var head = begin
            var minX = width; var maxX = 0; var minY = height; var maxY = 0
            while (head < tail) {
                val p = queue[head++]
                val px = p % width; val py = p / width
                if (px < minX) minX = px; if (px > maxX) maxX = px
                if (py < minY) minY = py; if (py > maxY) maxY = py
                if (px > 0 && flag[p - 1] && !visited[p - 1]) { visited[p - 1] = true; queue[tail++] = p - 1 }
                if (px < width - 1 && flag[p + 1] && !visited[p + 1]) { visited[p + 1] = true; queue[tail++] = p + 1 }
                if (py > 0 && flag[p - width] && !visited[p - width]) { visited[p - width] = true; queue[tail++] = p - width }
                if (py < height - 1 && flag[p + width] && !visited[p + width]) { visited[p + width] = true; queue[tail++] = p + width }
            }
            val area = tail - begin
            val bw = maxX - minX + 1
            val bh = maxY - minY + 1
            val fill = area.toDouble() / (bw * bh)
            val aspect = maxOf(bw, bh).toDouble() / minOf(bw, bh)
            if (area in minArea..maxArea && fill >= 0.30 && aspect <= 3.5) {
                blobs += Blob(area)
                if (accepted != null) for (k in begin until tail) accepted[queue[k]] = true
            }
        }
        return blobs
    }

    /** Median of [values] over [within], using a histogram (0.25 resolution). */
    private fun median(values: FloatArray, within: BooleanArray, lo: Float, hi: Float): Float {
        val bins = ((hi - lo) * 4).toInt() + 1
        val hist = IntArray(bins)
        var total = 0
        for (i in 0 until n) if (within[i]) {
            val b = ((values[i].coerceIn(lo, hi) - lo) * 4).toInt()
            hist[b]++; total++
        }
        var acc = 0
        for (b in 0 until bins) {
            acc += hist[b]
            if (acc * 2 >= total) return lo + b / 4f
        }
        return lo
    }

    /** Variance left after fitting the plane v = c0 + c1*x + c2*y (least squares). */
    private fun residualVariance(xs: List<Double>, ys: List<Double>, v: List<Double>): Double {
        val m = xs.size
        var sx = 0.0; var sy = 0.0; var sxx = 0.0; var syy = 0.0; var sxy = 0.0
        var sv = 0.0; var sxv = 0.0; var syv = 0.0
        for (i in 0 until m) {
            sx += xs[i]; sy += ys[i]; sxx += xs[i] * xs[i]; syy += ys[i] * ys[i]; sxy += xs[i] * ys[i]
            sv += v[i]; sxv += xs[i] * v[i]; syv += ys[i] * v[i]
        }
        // normal equations  [m sx sy; sx sxx sxy; sy sxy syy] * c = [sv sxv syv]
        val det = det3(m.toDouble(), sx, sy, sx, sxx, sxy, sy, sxy, syy)
        val c0: Double; val c1: Double; val c2: Double
        if (Math.abs(det) < 1e-12) {
            c0 = sv / m; c1 = 0.0; c2 = 0.0
        } else {
            c0 = det3(sv, sx, sy, sxv, sxx, sxy, syv, sxy, syy) / det
            c1 = det3(m.toDouble(), sv, sy, sx, sxv, sxy, sy, syv, syy) / det
            c2 = det3(m.toDouble(), sx, sv, sx, sxx, sxv, sy, sxy, syv) / det
        }
        var ss = 0.0
        for (i in 0 until m) {
            val r = v[i] - (c0 + c1 * xs[i] + c2 * ys[i])
            ss += r * r
        }
        return ss / m
    }

    private fun det3(a: Double, b: Double, c: Double, d: Double, e: Double, f: Double, g: Double, h: Double, i: Double) =
        a * (e * i - f * h) - b * (d * i - f * g) + c * (d * h - e * g)

    private fun fmt(v: Double): String = String.format(java.util.Locale.US, "%.1f", v)

    private fun labF(t: Float): Float =
        if (t > 0.008856f) Math.cbrt(t.toDouble()).toFloat() else 7.787f * t + 16f / 116f

    companion object {
        /** sRGB 0-255 -> linear light 0-1 */
        private val LINEAR = FloatArray(256) { i ->
            val c = i / 255f
            if (c <= 0.04045f) c / 12.92f else Math.pow(((c + 0.055f) / 1.055f).toDouble(), 2.4).toFloat()
        }
    }
}
