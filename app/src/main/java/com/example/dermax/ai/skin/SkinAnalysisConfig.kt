package com.example.dermax.ai.skin

/**
 * Every number the skin analysis uses lives here, so you can tune it in one place.
 *
 * IMPORTANT (honesty): these thresholds are PROVISIONAL. They were chosen from the maths of each
 * measurement and checked on synthetic test images only. They are NOT calibrated on a clinical data set.
 * Use the Logcat tag "DermaXSkin" (every scan prints its raw measurements) to calibrate them with your own photos.
 */
object SkinAnalysisConfig {

    const val ENGINE_VERSION = "dermax-heuristic-1.0"

    /** The face crop is resized to this width before measuring, so thresholds do not depend on camera resolution. */
    const val WORK_WIDTH = 512

    // ---- photo / face checks -------------------------------------------------
    const val MIN_IMAGE_SHORT_SIDE = 480
    const val MIN_FACE_WIDTH_PX = 240
    const val MIN_FACE_WIDTH_RATIO = 0.22f      // face width / photo width
    const val EDGE_MARGIN_RATIO = 0.01f         // face must stay this far from the photo edge
    const val SECOND_FACE_AREA_RATIO = 0.35f    // another face this big (vs the largest) = "more than one face"
    const val MAX_YAW = 20f                     // left/right turn, degrees
    const val MAX_PITCH = 20f                   // up/down tilt, degrees
    const val MAX_ROLL = 25f                    // head tilt toward the shoulder, degrees

    // ---- pixel checks (on the 512 px wide face crop) -------------------------
    const val MIN_SKIN_PIXELS = 40_000
    const val MIN_MEAN_LUMA = 70.0
    const val MAX_MEAN_LUMA = 215.0
    const val MAX_CLIPPED_FRACTION = 0.08
    const val MIN_SHARPNESS = 35.0

    // ---- skin mask -----------------------------------------------------------
    const val OUTLINE_SHRINK = 0.92f            // keep away from hairline / jaw edge
    const val HOLE_GROW = 1.20f                 // widen eyes / brows / lips holes
    const val EDGE_ERODE_RADIUS = 4

    // ---- detectors -----------------------------------------------------------
    const val LOCAL_RADIUS = 20                 // "what is normal around here" window
    const val DARK_SPOT_DELTA_L = 9f            // pixel this much darker than its surroundings
    const val DARK_SPOT_MAX_REDNESS = 4f        // ... and not redder (otherwise it is a red spot)
    const val RED_SPOT_DELTA_A = 8f             // pixel this much redder than its surroundings
    const val SPOT_MIN_AREA = 12
    const val SPOT_MAX_AREA = 700
    const val DIFFUSE_RED_RADIUS = 8
    const val DIFFUSE_RED_DELTA_A = 4.5f        // redder than the face's median tone
    const val TONE_BLOCK = 32
    const val TONE_MIN_BLOCKS = 12
    const val TEXTURE_RADIUS = 2
    const val PORE_RADIUS = 4
    const val PORE_DELTA_L = 5f
    const val PORE_MIN_AREA = 2
    const val PORE_MAX_AREA = 30
    /** Pores need a sharp, close photo, otherwise they are not measured at all. */
    const val PORE_MIN_SHARPNESS = 120.0
    const val PORE_MIN_FACE_WIDTH_PX = 400

    // ---- levels: (mild, moderate, high) lower bounds of each level -----------
    class Thresholds(val mild: Double, val moderate: Double, val high: Double) {
        fun level(v: Double): Level = when {
            v < mild -> Level.LOW
            v < moderate -> Level.MILD
            v < high -> Level.MODERATE
            else -> Level.HIGH
        }
        /** 0-100 scale where the HIGH threshold sits at 75. For comparing your own scans only. */
        fun index(v: Double): Int = Math.round((v / high * 75.0).coerceIn(0.0, 100.0)).toInt()
    }

    val DARK_SPOT_COUNT = Thresholds(3.0, 10.0, 25.0)
    val RED_SPOT_COUNT = Thresholds(3.0, 10.0, 25.0)
    val REDNESS_COVERAGE_PCT = Thresholds(3.0, 10.0, 25.0)
    val TONE_VARIATION = Thresholds(2.0, 3.5, 5.5)
    val TEXTURE_ROUGHNESS = Thresholds(1.0, 2.0, 3.2)
    val PORE_DENSITY = Thresholds(5.0, 15.0, 35.0)
}
