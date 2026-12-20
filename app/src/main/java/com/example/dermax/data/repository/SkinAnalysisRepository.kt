package com.example.dermax.data.repository

import android.content.Context
import android.graphics.Bitmap
import com.example.dermax.ai.skin.MetricKeys
import com.example.dermax.ai.skin.SkinAdvice
import com.example.dermax.ai.skin.SkinAnalysisResult
import com.example.dermax.data.AppDatabase
import com.example.dermax.data.entity.SkinScan
import com.example.dermax.data.entity.User
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The ONE place that saves and reads real face scans.
 * Routine generator, Progress and the Assistant should call this instead of keeping their own copies.
 *
 *   saveScan()            after a successful analysis
 *   getScan(id)           the result screen
 *   latestReal(userId)    newest real scan (never a demo row)
 *   history(userId)       all real scans, newest first, nothing is overwritten
 *   parse(scan)           the full measurements of a scan (null for demo / damaged rows)
 */
class SkinAnalysisRepository(context: Context) {

    private val appContext = context.applicationContext
    private val db = AppDatabase.getInstance(appContext)

    /** The same "current user" the rest of the app uses (Settings, Budget, Products). */
    suspend fun currentUser(): User? = withContext(Dispatchers.IO) { db.userDao().getCurrent() }

    suspend fun saveScan(user: User, bitmap: Bitmap, source: String, result: SkinAnalysisResult): Long =
        withContext(Dispatchers.IO) {
            val imagePath = ScanImageStore.save(appContext, bitmap)
            val advice = SkinAdvice.build(result, splitList(user.concerns), splitList(user.sensitivities), user.skinType)
            val scan = toEntity(user.id, imagePath, source, result, advice)
            try {
                db.skinScanDao().insert(scan) // always a NEW row: earlier scans are never overwritten
            } catch (e: Exception) {
                ScanImageStore.deleteIfOwned(appContext, imagePath)
                throw e
            }
        }

    suspend fun getScan(id: Long): SkinScan? = withContext(Dispatchers.IO) { db.skinScanDao().getById(id) }

    suspend fun latestReal(userId: Long): SkinScan? = withContext(Dispatchers.IO) { db.skinScanDao().getLatestReal(userId) }

    suspend fun history(userId: Long): List<SkinScan> = withContext(Dispatchers.IO) { db.skinScanDao().getRealForUser(userId) }

    suspend fun deleteScan(scan: SkinScan) = withContext(Dispatchers.IO) {
        db.skinScanDao().deleteById(scan.id)
        ScanImageStore.deleteIfOwned(appContext, scan.imagePath)
    }

    fun parse(scan: SkinScan): SkinAnalysisResult? = SkinResultJson.fromJson(scan.metricsJson)

    /** Saves the concern chips of the result screen into the user's profile (Users.concerns). */
    suspend fun saveConcerns(concerns: List<String>) = withContext(Dispatchers.IO) {
        val user = db.userDao().getCurrent() ?: return@withContext
        db.userDao().update(user.copy(concerns = concerns.joinToString(",")))
    }

    // ------------------------------------------------------------------

    private fun toEntity(
        userId: Long, imagePath: String?, source: String,
        r: SkinAnalysisResult, advice: SkinAdvice.AdviceText
    ): SkinScan {
        fun index(key: String) = r.metric(key)?.takeIf { it.analyzed }?.index ?: 0
        val textureIndex = r.metric(MetricKeys.TEXTURE)?.takeIf { it.analyzed }?.index
        val now = System.currentTimeMillis()
        return SkinScan(
            userId = userId,
            date = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(now)),
            imagePath = imagePath,
            acne = index(MetricKeys.ACNE_LIKE),
            redness = index(MetricKeys.REDNESS),
            pigmentation = index(MetricKeys.DARK_SPOTS),
            pores = index(MetricKeys.PORES),                              // 0 = not analyzed (see metricsJson)
            darkSpotCount = r.metric(MetricKeys.DARK_SPOTS)?.takeIf { it.analyzed }?.count ?: 0,
            texture = if (textureIndex != null) 100 - textureIndex else 0, // "% even"
            summary = advice.summary,
            advice = advice.steps.joinToString("\n"),
            isSample = false,
            createdAt = now,
            status = r.status,
            analysisVersion = r.engineVersion,
            imageSource = source,
            metricsJson = SkinResultJson.toJson(r)
            // healthScore, hydration, blackheads, comedones, whiteheads, skinTypeDetected stay 0 / "":
            // a normal photo cannot measure them, so we do not invent them.
        )
    }

    companion object {
        const val SOURCE_CAMERA = "CAMERA"
        const val SOURCE_GALLERY = "GALLERY"

        fun splitList(text: String): List<String> = text.split(",").map { it.trim() }.filter { it.isNotEmpty() }
    }
}
