package com.example.dermax.ai.skin

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetector
import com.google.mlkit.vision.face.FaceDetectorOptions
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * Wraps ML Kit Face Detection.
 *
 * ML Kit only finds faces and their outline. It does NOT analyse skin.
 * Two detectors are used because ML Kit's contour mode only reports ONE face:
 *  1. [findFaces]            : counts every face and gives head angles (to reject group photos / turned heads)
 *  2. [findLargestWithContours] : gives the outline points we use to cut out the skin region
 */
class FaceDetectionManager {

    private val countingDetector: FaceDetector by lazy {
        FaceDetection.getClient(
            FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
                .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_NONE)
                .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_NONE)
                .setMinFaceSize(0.1f)
                .build()
        )
    }

    private val contourDetector: FaceDetector by lazy {
        FaceDetection.getClient(
            FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
                .setContourMode(FaceDetectorOptions.CONTOUR_MODE_ALL)
                .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_NONE)
                .build()
        )
    }

    suspend fun findFaces(bitmap: Bitmap): List<Face> = run(countingDetector, bitmap)

    suspend fun findLargestWithContours(bitmap: Bitmap): Face? =
        run(contourDetector, bitmap).maxByOrNull { it.boundingBox.width() * it.boundingBox.height() }

    private suspend fun run(detector: FaceDetector, bitmap: Bitmap): List<Face> =
        suspendCancellableCoroutine { cont ->
            detector.process(InputImage.fromBitmap(bitmap, 0))
                .addOnSuccessListener { cont.resume(it) }
                .addOnFailureListener { cont.resumeWithException(it) }
        }

    fun close() {
        runCatching { countingDetector.close() }
        runCatching { contourDetector.close() }
    }
}
