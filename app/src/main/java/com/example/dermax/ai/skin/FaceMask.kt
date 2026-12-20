package com.example.dermax.ai.skin

/**
 * Builds the "skin only" mask from the face outline that ML Kit gives us.
 * Points are packed as [x0, y0, x1, y1, ...]. No Android classes here, so it can be unit tested on a PC.
 */
object FaceMask {

    fun build(
        width: Int,
        height: Int,
        outline: FloatArray,
        holes: List<FloatArray>,
        outlineShrink: Float = SkinAnalysisConfig.OUTLINE_SHRINK,
        holeGrow: Float = SkinAnalysisConfig.HOLE_GROW
    ): BooleanArray {
        val mask = BooleanArray(width * height)
        fill(mask, width, height, scaleAbout(outline, outlineShrink), true)
        for (hole in holes) {
            if (hole.size >= 6) fill(mask, width, height, scaleAbout(hole, holeGrow), false)
        }
        return mask
    }

    /** Scales a polygon around its own centre (factor < 1 shrinks, > 1 grows). */
    fun scaleAbout(points: FloatArray, factor: Float): FloatArray {
        val count = points.size / 2
        if (count == 0) return points
        var cx = 0f
        var cy = 0f
        for (i in 0 until count) {
            cx += points[2 * i]
            cy += points[2 * i + 1]
        }
        cx /= count
        cy /= count
        val out = FloatArray(points.size)
        for (i in 0 until count) {
            out[2 * i] = cx + (points[2 * i] - cx) * factor
            out[2 * i + 1] = cy + (points[2 * i + 1] - cy) * factor
        }
        return out
    }

    /** Convex hull (Andrew's monotone chain). Used for eyes, eyebrows and lips, whose point order is not reliable. */
    fun convexHull(points: FloatArray): FloatArray {
        val count = points.size / 2
        if (count < 3) return points
        val idx = (0 until count).sortedWith(compareBy({ points[2 * it] }, { points[2 * it + 1] }))

        fun cross(o: Int, a: Int, b: Int): Float =
            (points[2 * a] - points[2 * o]) * (points[2 * b + 1] - points[2 * o + 1]) -
                    (points[2 * a + 1] - points[2 * o + 1]) * (points[2 * b] - points[2 * o])

        val hull = ArrayList<Int>()
        for (i in idx) {
            while (hull.size >= 2 && cross(hull[hull.size - 2], hull[hull.size - 1], i) <= 0f) hull.removeAt(hull.size - 1)
            hull.add(i)
        }
        val lowerSize = hull.size + 1
        for (k in idx.size - 2 downTo 0) {
            val i = idx[k]
            while (hull.size >= lowerSize && cross(hull[hull.size - 2], hull[hull.size - 1], i) <= 0f) hull.removeAt(hull.size - 1)
            hull.add(i)
        }
        hull.removeAt(hull.size - 1)
        val out = FloatArray(hull.size * 2)
        for ((k, i) in hull.withIndex()) {
            out[2 * k] = points[2 * i]
            out[2 * k + 1] = points[2 * i + 1]
        }
        return out
    }

    /** Even-odd scanline polygon fill. A pixel is inside when its centre (x+0.5, y+0.5) is inside. */
    fun fill(mask: BooleanArray, width: Int, height: Int, poly: FloatArray, value: Boolean) {
        val n = poly.size / 2
        if (n < 3) return
        var minY = Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        for (i in 0 until n) {
            minY = minOf(minY, poly[2 * i + 1])
            maxY = maxOf(maxY, poly[2 * i + 1])
        }
        val yStart = maxOf(0, Math.floor(minY.toDouble()).toInt())
        val yEnd = minOf(height - 1, Math.ceil(maxY.toDouble()).toInt())
        val xs = FloatArray(n)
        for (y in yStart..yEnd) {
            val yc = y + 0.5f
            var hits = 0
            for (i in 0 until n) {
                val j = (i + 1) % n
                val x1 = poly[2 * i]; val y1 = poly[2 * i + 1]
                val x2 = poly[2 * j]; val y2 = poly[2 * j + 1]
                if ((y1 <= yc && y2 > yc) || (y2 <= yc && y1 > yc)) {
                    xs[hits++] = x1 + (yc - y1) * (x2 - x1) / (y2 - y1)
                }
            }
            java.util.Arrays.sort(xs, 0, hits)
            var k = 0
            while (k + 1 < hits) {
                val from = maxOf(0, Math.ceil((xs[k] - 0.5f).toDouble()).toInt())
                val to = minOf(width - 1, Math.floor((xs[k + 1] - 0.5f).toDouble()).toInt())
                for (x in from..to) mask[y * width + x] = value
                k += 2
            }
        }
    }
}
