package com.example.dermax.ai.skin

/** How strong a visible feature is. Based on fixed, provisional thresholds (see SkinAnalysisConfig). */
enum class Level(val label: String) {
    LOW("Low"), MILD("Mild"), MODERATE("Moderate"), HIGH("High")
}

/** Why a photo was refused. We never produce a result for these photos. */
enum class RejectReason(val message: String) {
    NO_IMAGE("No photo was selected. Please take or choose a photo."),
    IMAGE_TOO_SMALL("This photo's resolution is too low. Please use a larger, higher-quality photo."),
    NO_FACE("No face was detected. Please use a clear, front-facing photo of one face."),
    MULTIPLE_FACES("More than one face was found. Please use a photo that shows only your face."),
    FACE_TOO_SMALL("Your face is too small in the photo. Move closer so the face fills more of the frame."),
    FACE_CUT_OFF("Part of your face is outside the photo. Keep your whole face inside the frame."),
    FACE_TURNED("Your face is turned or tilted too much. Look straight at the camera."),
    SKIN_AREA_TOO_SMALL("Not enough visible skin could be measured. Hair, glasses, hands or shadows may be covering it."),
    TOO_DARK("The photo is too dark. Use soft, even daylight."),
    TOO_BRIGHT("The photo is overexposed or has harsh glare. Avoid direct flash or strong sunlight."),
    BLURRY("The photo is blurry. Hold the phone steady and let the camera focus."),
    DETECTOR_ERROR("The face detector could not process this photo. Please try another one.")
}

/** Keys used to find a metric in a result (also stored in the database JSON). */
object MetricKeys {
    const val ACNE_LIKE = "acne_like"
    const val REDNESS = "redness"
    const val DARK_SPOTS = "dark_spots"
    const val TONE = "tone"
    const val TEXTURE = "texture"
    const val PORES = "pores"
    const val OILINESS = "oiliness"
    const val UNDER_EYE = "under_eye"
}

/**
 * One measured (or not measured) feature.
 *
 * analyzed = false  -> level is null and [note] explains why nothing was measured.
 * [value] is the raw measurement (count, % of skin area, ...). [index] is only a 0-100 scale made from
 * that value to compare YOUR OWN scans over time. It is not a probability and not a clinical score.
 */
data class MetricResult(
    val key: String,
    val label: String,
    val analyzed: Boolean,
    val level: Level?,
    val index: Int,
    val value: Double,
    val count: Int,
    val detail: String,
    val note: String
)

/** Measurements of the photo itself. */
data class QualityStats(
    val meanLuma: Double,        // 0-255 average brightness of the measured skin
    val clippedFraction: Double, // share of skin pixels that are almost pure white
    val sharpness: Double,       // variance of the Laplacian on the face crop (higher = sharper)
    val skinPixels: Int          // number of skin pixels that could be measured
)

data class SkinAnalysisResult(
    val metrics: List<MetricResult>,
    val quality: QualityStats,
    val faceWidthPx: Int,
    val engineVersion: String
) {
    fun metric(key: String): MetricResult? = metrics.firstOrNull { it.key == key }
    val analyzedMetrics: List<MetricResult> get() = metrics.filter { it.analyzed }
    val notAnalyzed: List<MetricResult> get() = metrics.filter { !it.analyzed }
    /** COMPLETED = every supported feature was measured, PARTIAL = at least one was not. */
    val status: String get() = if (notAnalyzed.isEmpty()) "COMPLETED" else "PARTIAL"
}
