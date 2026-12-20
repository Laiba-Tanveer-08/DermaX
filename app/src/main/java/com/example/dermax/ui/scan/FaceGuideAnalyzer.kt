package com.example.dermax.ui.scan

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions

/** What the live camera guide tells the user. Only [GOOD] allows the photo to be taken. */
enum class GuideState(val message: String, val good: Boolean = false) {
    NO_FACE("Point your face at the camera"),
    MULTIPLE("Only one face, please"),
    TOO_FAR("Move closer"),
    TOO_CLOSE("Move back a little"),
    OFF_CENTER("Center your face in the circle"),
    TURNED("Look straight at the camera"),
    TOO_DARK("Need more light. Face a window or lamp"),
    TOO_BRIGHT("Too bright. Avoid direct sun or flash"),
    GOOD("Perfect! Hold still...", good = true)
}

/** A detected face in plain numbers (upright image pixels), so the rules can be unit tested. */
data class GuideFace(
    val left: Float, val top: Float, val right: Float, val bottom: Float,
    val yaw: Float, val pitch: Float, val roll: Float
) {
    val width get() = right - left
    val height get() = bottom - top
    val area get() = width * height
}

/** Size of the camera view and of the circle drawn on it, in view pixels. */
data class GuideGeometry(val viewW: Int, val viewH: Int, val guideW: Float, val guideH: Float)

/**
 * Looks at the live camera frames (a few times per second) and decides if the face is ready:
 * one face, inside the circle, big enough, looking straight, and enough (not too much) light.
 * It only GUIDES the user. The real checks still happen on the saved photo in SkinAnalysisEngine.
 */
class FaceGuideAnalyzer(
    private val geometry: () -> GuideGeometry,
    private val onState: (GuideState) -> Unit
) : ImageAnalysis.Analyzer {

    private val detector = FaceDetection.getClient(
        FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
            .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_NONE)
            .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_NONE)
            .setMinFaceSize(0.25f)
            .build()
    )
    private val main = Handler(Looper.getMainLooper())
    private var lastRun = 0L

    @androidx.annotation.OptIn(ExperimentalGetImage::class)
    override fun analyze(image: ImageProxy) {
        val now = SystemClock.elapsedRealtime()
        val media = image.image
        if (now - lastRun < MIN_INTERVAL_MS || media == null) {
            image.close()
            return
        }
        lastRun = now

        val rotation = image.imageInfo.rotationDegrees
        val sideways = rotation == 90 || rotation == 270
        val uprightW = if (sideways) image.height else image.width
        val uprightH = if (sideways) image.width else image.height
        val luma = centerLuma(image)

        // Very dark / very bright frame: no need to look for a face.
        evaluate(emptyList(), uprightW, uprightH, geometry(), luma)
            .takeIf { it == GuideState.TOO_DARK || it == GuideState.TOO_BRIGHT }
            ?.let {
                post(it)
                image.close()
                return
            }

        detector.process(InputImage.fromMediaImage(media, rotation))
            .addOnSuccessListener { found ->
                val faces = found.map {
                    val b = it.boundingBox
                    GuideFace(
                        b.left.toFloat(), b.top.toFloat(), b.right.toFloat(), b.bottom.toFloat(),
                        it.headEulerAngleY, it.headEulerAngleX, it.headEulerAngleZ
                    )
                }
                post(evaluate(faces, uprightW, uprightH, geometry(), luma))
            }
            .addOnFailureListener { post(GuideState.NO_FACE) }
            .addOnCompleteListener { image.close() }
    }

    private fun post(state: GuideState) = main.post { onState(state) }

    /** Average brightness (0-255) of the middle of the frame, from the Y (luma) plane. */
    private fun centerLuma(image: ImageProxy): Double {
        val plane = image.planes[0]
        val buffer = plane.buffer
        val rowStride = plane.rowStride
        val pixelStride = plane.pixelStride
        val x0 = (image.width * 0.3f).toInt()
        val x1 = (image.width * 0.7f).toInt()
        val y0 = (image.height * 0.3f).toInt()
        val y1 = (image.height * 0.7f).toInt()
        var sum = 0L
        var n = 0
        var y = y0
        while (y < y1) {
            var x = x0
            while (x < x1) {
                val index = y * rowStride + x * pixelStride
                if (index < buffer.limit()) {
                    sum += buffer.get(index).toInt() and 0xFF
                    n++
                }
                x += STEP
            }
            y += STEP
        }
        return if (n == 0) 128.0 else sum.toDouble() / n
    }

    fun close() = runCatching { detector.close() }

    companion object {
        private const val MIN_INTERVAL_MS = 150L
        private const val STEP = 6

        // Tuning knobs (kept a little stricter than the real photo checks in SkinAnalysisConfig)
        const val MIN_LUMA = 80.0
        const val MAX_LUMA = 205.0
        const val MIN_FACE_WIDTH_RATIO = 0.26f   // face width / photo width
        const val MIN_FACE_FILL = 0.55f          // face height / circle height
        const val MAX_FACE_FILL = 0.98f
        const val MAX_CENTER_OFFSET = 0.15f      // of the circle size
        const val MAX_TURN = 15f                 // left-right and up-down, degrees
        const val MAX_ROLL = 20f
        const val SECOND_FACE_RATIO = 0.35f

        /** The whole rule set in one pure function. */
        fun evaluate(
            faces: List<GuideFace>,
            imgW: Int,
            imgH: Int,
            geo: GuideGeometry,
            luma: Double
        ): GuideState {
            if (luma < MIN_LUMA) return GuideState.TOO_DARK
            if (luma > MAX_LUMA) return GuideState.TOO_BRIGHT
            if (faces.isEmpty() || imgW <= 0 || imgH <= 0 || geo.viewW <= 0 || geo.viewH <= 0) {
                return GuideState.NO_FACE
            }

            val sorted = faces.sortedByDescending { it.area }
            val face = sorted[0]
            if (sorted.size > 1 && sorted[1].area / face.area > SECOND_FACE_RATIO) return GuideState.MULTIPLE

            // The preview fills the view and crops the extra part (fillCenter). Convert the circle to photo pixels.
            val scale = maxOf(geo.viewW.toFloat() / imgW, geo.viewH.toFloat() / imgH)
            val guideW = geo.guideW / scale
            val guideH = geo.guideH / scale

            val fillH = face.height / guideH
            val fillW = face.width / guideW
            if (face.width / imgW < MIN_FACE_WIDTH_RATIO || fillH < MIN_FACE_FILL) return GuideState.TOO_FAR
            if (fillH > MAX_FACE_FILL || fillW > MAX_FACE_FILL) return GuideState.TOO_CLOSE

            val dx = Math.abs((face.left + face.right) / 2f - imgW / 2f)
            val dy = Math.abs((face.top + face.bottom) / 2f - imgH / 2f)
            if (dx > MAX_CENTER_OFFSET * guideW || dy > MAX_CENTER_OFFSET * guideH) return GuideState.OFF_CENTER

            if (Math.abs(face.yaw) > MAX_TURN || Math.abs(face.pitch) > MAX_TURN || Math.abs(face.roll) > MAX_ROLL) {
                return GuideState.TURNED
            }
            return GuideState.GOOD
        }
    }
}
