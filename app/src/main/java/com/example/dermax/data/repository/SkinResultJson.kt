package com.example.dermax.data.repository

import com.example.dermax.ai.skin.Level
import com.example.dermax.ai.skin.MetricResult
import com.example.dermax.ai.skin.QualityStats
import com.example.dermax.ai.skin.SkinAnalysisResult
import org.json.JSONArray
import org.json.JSONObject

/** Converts a [SkinAnalysisResult] to / from the text stored in SkinScans.metricsJson. (org.json is built into Android.) */
object SkinResultJson {

    fun toJson(r: SkinAnalysisResult): String {
        val metrics = JSONArray()
        for (m in r.metrics) {
            metrics.put(
                JSONObject()
                    .put("key", m.key)
                    .put("label", m.label)
                    .put("analyzed", m.analyzed)
                    .put("level", m.level?.name ?: JSONObject.NULL)
                    .put("index", m.index)
                    .put("value", m.value)
                    .put("count", m.count)
                    .put("detail", m.detail)
                    .put("note", m.note)
            )
        }
        return JSONObject()
            .put("engineVersion", r.engineVersion)
            .put("faceWidthPx", r.faceWidthPx)
            .put(
                "quality", JSONObject()
                    .put("meanLuma", r.quality.meanLuma)
                    .put("clippedFraction", r.quality.clippedFraction)
                    .put("sharpness", r.quality.sharpness)
                    .put("skinPixels", r.quality.skinPixels)
            )
            .put("metrics", metrics)
            .toString()
    }

    /** Returns null when the text is empty or damaged (for example old demo rows). */
    fun fromJson(text: String): SkinAnalysisResult? {
        if (text.isBlank()) return null
        return try {
            val o = JSONObject(text)
            val q = o.getJSONObject("quality")
            val arr = o.getJSONArray("metrics")
            val metrics = (0 until arr.length()).map { i ->
                val m = arr.getJSONObject(i)
                MetricResult(
                    key = m.getString("key"),
                    label = m.getString("label"),
                    analyzed = m.getBoolean("analyzed"),
                    level = if (m.isNull("level")) null else Level.valueOf(m.getString("level")),
                    index = m.getInt("index"),
                    value = m.getDouble("value"),
                    count = m.getInt("count"),
                    detail = m.getString("detail"),
                    note = m.getString("note")
                )
            }
            SkinAnalysisResult(
                metrics = metrics,
                quality = QualityStats(
                    q.getDouble("meanLuma"), q.getDouble("clippedFraction"),
                    q.getDouble("sharpness"), q.getInt("skinPixels")
                ),
                faceWidthPx = o.getInt("faceWidthPx"),
                engineVersion = o.getString("engineVersion")
            )
        } catch (e: Exception) {
            null
        }
    }
}
