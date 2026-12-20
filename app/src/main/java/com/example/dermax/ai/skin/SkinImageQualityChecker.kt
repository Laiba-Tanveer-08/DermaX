package com.example.dermax.ai.skin

import com.example.dermax.ai.skin.SkinAnalysisConfig as C

/** What the face detector found, in plain numbers (so the checks can be unit tested). */
data class FaceGeometry(
    val imageWidth: Int,
    val imageHeight: Int,
    val faceCount: Int,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val yaw: Float,
    val pitch: Float,
    val roll: Float,
    /** area of the 2nd biggest face divided by the biggest (0 when there is only one) */
    val secondFaceAreaRatio: Float = 0f
)

/** Decides whether a photo is good enough to analyse. Returns null when it is fine. */
object SkinImageQualityChecker {

    fun checkImageSize(width: Int, height: Int): RejectReason? =
        if (width <= 0 || height <= 0 || minOf(width, height) < C.MIN_IMAGE_SHORT_SIDE) RejectReason.IMAGE_TOO_SMALL else null

    fun checkFace(g: FaceGeometry): RejectReason? {
        if (g.faceCount == 0) return RejectReason.NO_FACE
        if (g.faceCount > 1 && g.secondFaceAreaRatio > C.SECOND_FACE_AREA_RATIO) return RejectReason.MULTIPLE_FACES

        val faceWidth = g.right - g.left
        if (faceWidth < C.MIN_FACE_WIDTH_PX || faceWidth / g.imageWidth < C.MIN_FACE_WIDTH_RATIO) {
            return RejectReason.FACE_TOO_SMALL
        }

        val margin = C.EDGE_MARGIN_RATIO * maxOf(g.imageWidth, g.imageHeight)
        if (g.left < margin || g.top < margin || g.right > g.imageWidth - margin || g.bottom > g.imageHeight - margin) {
            return RejectReason.FACE_CUT_OFF
        }

        if (Math.abs(g.yaw) > C.MAX_YAW || Math.abs(g.pitch) > C.MAX_PITCH || Math.abs(g.roll) > C.MAX_ROLL) {
            return RejectReason.FACE_TURNED
        }
        return null
    }

    fun checkPixels(q: QualityStats): RejectReason? = when {
        q.skinPixels < C.MIN_SKIN_PIXELS -> RejectReason.SKIN_AREA_TOO_SMALL
        q.meanLuma < C.MIN_MEAN_LUMA -> RejectReason.TOO_DARK
        q.meanLuma > C.MAX_MEAN_LUMA || q.clippedFraction > C.MAX_CLIPPED_FRACTION -> RejectReason.TOO_BRIGHT
        q.sharpness < C.MIN_SHARPNESS -> RejectReason.BLURRY
        else -> null
    }
}
