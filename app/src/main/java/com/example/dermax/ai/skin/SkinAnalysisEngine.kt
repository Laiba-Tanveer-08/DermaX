package com.example.dermax.ai.skin

import android.graphics.Bitmap
import android.util.Log
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceContour
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The whole pipeline for ONE photo:
 *
 *  image size check -> face detection (ML Kit) -> face checks -> skin cut-out (mask) ->
 *  photo quality checks -> measurements (SkinPixelAnalyzer)
 *
 * It returns either [Outcome.Success] with real measurements or [Outcome.Rejected] with the reason.
 * It never makes up a result for a photo that is not suitable.
 */
class SkinAnalysisEngine(private val faces: FaceDetectionManager = FaceDetectionManager()) {

    sealed class Outcome {
        data class Success(val result: SkinAnalysisResult) : Outcome()
        data class Rejected(val reason: RejectReason) : Outcome()
    }

    suspend fun analyze(input: Bitmap?): Outcome {
        if (input == null) return Outcome.Rejected(RejectReason.NO_IMAGE)

        // ML Kit and getPixels need a normal (software) bitmap
        val bitmap = if (input.config == Bitmap.Config.HARDWARE) {
            input.copy(Bitmap.Config.ARGB_8888, false) ?: return Outcome.Rejected(RejectReason.DETECTOR_ERROR)
        } else input

        SkinImageQualityChecker.checkImageSize(bitmap.width, bitmap.height)?.let { return Outcome.Rejected(it) }

        // ---- 1. how many faces, and how is the head turned?
        val found = try {
            faces.findFaces(bitmap)
        } catch (e: Exception) {
            Log.w(TAG, "Face detection failed", e)
            return Outcome.Rejected(RejectReason.DETECTOR_ERROR)
        }
        val sorted = found.sortedByDescending { area(it) }
        val main = sorted.firstOrNull()
        val geometry = FaceGeometry(
            imageWidth = bitmap.width,
            imageHeight = bitmap.height,
            faceCount = found.size,
            left = main?.boundingBox?.left?.toFloat() ?: 0f,
            top = main?.boundingBox?.top?.toFloat() ?: 0f,
            right = main?.boundingBox?.right?.toFloat() ?: 0f,
            bottom = main?.boundingBox?.bottom?.toFloat() ?: 0f,
            yaw = main?.headEulerAngleY ?: 0f,
            pitch = main?.headEulerAngleX ?: 0f,
            roll = main?.headEulerAngleZ ?: 0f,
            secondFaceAreaRatio = if (sorted.size > 1 && main != null) area(sorted[1]) / area(main) else 0f
        )
        Log.d(TAG, "faces=${found.size} box=${main?.boundingBox} yaw=${geometry.yaw} pitch=${geometry.pitch} roll=${geometry.roll}")
        SkinImageQualityChecker.checkFace(geometry)?.let { return Outcome.Rejected(it) }

        // ---- 2. face outline (for the skin mask)
        val contourFace = try {
            faces.findLargestWithContours(bitmap)
        } catch (e: Exception) {
            Log.w(TAG, "Contour detection failed", e)
            return Outcome.Rejected(RejectReason.DETECTOR_ERROR)
        }
        val outline = contourFace?.getContour(FaceContour.FACE)?.points
        if (contourFace == null || outline == null || outline.size < 8) return Outcome.Rejected(RejectReason.DETECTOR_ERROR)

        // ---- 3 + 4 + 5. heavy pixel work off the main thread
        return withContext(Dispatchers.Default) { measure(bitmap, contourFace, outline.map { it.x to it.y }) }
    }

    private fun measure(bitmap: Bitmap, face: Face, outline: List<Pair<Float, Float>>): Outcome {
        var minX = Float.MAX_VALUE; var minY = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE; var maxY = -Float.MAX_VALUE
        for ((x, y) in outline) {
            minX = minOf(minX, x); maxX = maxOf(maxX, x)
            minY = minOf(minY, y); maxY = maxOf(maxY, y)
        }
        val faceWidthPx = Math.round(maxX - minX)
        val padX = (maxX - minX) * 0.04f
        val padY = (maxY - minY) * 0.04f
        val cropX = maxOf(0, Math.floor((minX - padX).toDouble()).toInt())
        val cropY = maxOf(0, Math.floor((minY - padY).toDouble()).toInt())
        val cropR = minOf(bitmap.width, Math.ceil((maxX + padX).toDouble()).toInt())
        val cropB = minOf(bitmap.height, Math.ceil((maxY + padY).toDouble()).toInt())
        val cropW = cropR - cropX
        val cropH = cropB - cropY
        if (cropW < 32 || cropH < 32) return Outcome.Rejected(RejectReason.FACE_TOO_SMALL)

        // Resize the face to a fixed width so the thresholds do not depend on the camera resolution
        val scale = SkinAnalysisConfig.WORK_WIDTH.toFloat() / cropW
        val workW = SkinAnalysisConfig.WORK_WIDTH
        val workH = maxOf(1, Math.round(cropH * scale))
        val crop = Bitmap.createBitmap(bitmap, cropX, cropY, cropW, cropH)
        val work = Bitmap.createScaledBitmap(crop, workW, workH, true)
        val pixels = IntArray(workW * workH)
        work.getPixels(pixels, 0, workW, 0, 0, workW, workH)
        if (work !== crop) work.recycle()
        crop.recycle()

        fun toWork(points: List<Pair<Float, Float>>): FloatArray {
            val out = FloatArray(points.size * 2)
            for ((i, p) in points.withIndex()) {
                out[2 * i] = (p.first - cropX) * scale
                out[2 * i + 1] = (p.second - cropY) * scale
            }
            return out
        }

        fun contours(vararg types: Int): FloatArray {
            val pts = ArrayList<Pair<Float, Float>>()
            for (t in types) face.getContour(t)?.points?.forEach { pts += it.x to it.y }
            return FaceMask.convexHull(toWork(pts))
        }

        // Remove eyes, eyebrows and lips: they are not skin and would look like "spots"
        val holes = listOf(
            contours(FaceContour.LEFT_EYE),
            contours(FaceContour.RIGHT_EYE),
            contours(FaceContour.LEFT_EYEBROW_TOP, FaceContour.LEFT_EYEBROW_BOTTOM),
            contours(FaceContour.RIGHT_EYEBROW_TOP, FaceContour.RIGHT_EYEBROW_BOTTOM),
            contours(
                FaceContour.UPPER_LIP_TOP, FaceContour.UPPER_LIP_BOTTOM,
                FaceContour.LOWER_LIP_TOP, FaceContour.LOWER_LIP_BOTTOM
            )
        )
        val mask = FaceMask.build(workW, workH, toWork(outline), holes)

        val analyzer = SkinPixelAnalyzer(pixels, workW, workH, mask)
        val quality = analyzer.quality()
        Log.d(
            TAG, "QUALITY meanLuma=${"%.1f".format(quality.meanLuma)} clipped=${"%.3f".format(quality.clippedFraction)} " +
                    "sharpness=${"%.1f".format(quality.sharpness)} skinPixels=${quality.skinPixels} faceWidthPx=$faceWidthPx"
        )
        SkinImageQualityChecker.checkPixels(quality)?.let { return Outcome.Rejected(it) }

        val metrics = analyzer.metrics(faceWidthPx, quality.sharpness)
        if (metrics.isEmpty()) return Outcome.Rejected(RejectReason.SKIN_AREA_TOO_SMALL)
        // Raw numbers in Logcat: use them to calibrate SkinAnalysisConfig with your own test photos
        for (m in metrics) {
            Log.d(TAG, "METRIC ${m.key}: analyzed=${m.analyzed} level=${m.level} value=${"%.2f".format(m.value)} count=${m.count} index=${m.index}")
        }
        return Outcome.Success(SkinAnalysisResult(metrics, quality, faceWidthPx, SkinAnalysisConfig.ENGINE_VERSION))
    }

    private fun area(face: Face): Float = (face.boundingBox.width() * face.boundingBox.height()).toFloat()

    fun close() = faces.close()

    companion object {
        const val TAG = "DermaXSkin"
    }
}
