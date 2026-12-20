package com.example.dermax.data.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * One row = one face scan.
 * Screens: Scan, Scan result, Home skin overview, Progress, Rescan.
 * All numbers are percentages (0-100) except the counts.
 *
 * REAL scans (isSample = false) come from the image-analysis engine. For them:
 *   acne / redness / pigmentation / pores = 0-100 comparison index of that feature (0 when "not analyzed")
 *   darkSpotCount = number of dark spots found      texture = 100 - roughness index ("% even")
 *   healthScore, hydration, blackheads, comedones, whiteheads, skinTypeDetected = NOT measured, so 0 / ''
 *   metricsJson = full result (every feature, its level, and which ones were "not analyzed")
 */
@Entity(
    tableName = "SkinScans",
    foreignKeys = [ForeignKey(
        entity = User::class,
        parentColumns = ["id"],
        childColumns = ["userId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("userId")]
)
data class SkinScan(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userId: Long,
    val date: String,                 // yyyy-MM-dd
    val imagePath: String? = null,    // photo from camera / gallery
    val acne: Int,
    val redness: Int,
    val pigmentation: Int,
    val pores: Int,

    // Scan result + Home: "Skin health 86%", "Hydration 78%"
    @ColumnInfo(defaultValue = "0")
    val healthScore: Int = 0,
    @ColumnInfo(defaultValue = "0")
    val hydration: Int = 0,

    // Scan result breakdown
    @ColumnInfo(defaultValue = "0")
    val blackheads: Int = 0,
    @ColumnInfo(defaultValue = "0")
    val comedones: Int = 0,
    @ColumnInfo(defaultValue = "0")
    val whiteheads: Int = 0,
    @ColumnInfo(defaultValue = "0")
    val darkSpotCount: Int = 0,
    @ColumnInfo(defaultValue = "0")
    val texture: Int = 0,             // "Texture % even"

    // Scan result text
    @ColumnInfo(defaultValue = "''")
    val skinTypeDetected: String = "",
    @ColumnInfo(defaultValue = "''")
    val summary: String = "",
    @ColumnInfo(defaultValue = "''")
    val advice: String = "",          // Rescan screen: "Adjustment advice"

    // 1 = demo data, so the app can tell it from a real scan
    @ColumnInfo(defaultValue = "0")
    val isSample: Boolean = false,

    // ---- added in database version 5 (real analysis) ----
    // Exact time of the scan (epoch milliseconds). 0 for old rows.
    @ColumnInfo(defaultValue = "0")
    val createdAt: Long = 0,

    // COMPLETED = every supported feature measured, PARTIAL = some "not analyzed", LEGACY = rows from before version 5
    @ColumnInfo(defaultValue = "'LEGACY'")
    val status: String = "LEGACY",

    // Which analysis engine made the numbers, e.g. "dermax-heuristic-1.0"
    @ColumnInfo(defaultValue = "''")
    val analysisVersion: String = "",

    // CAMERA or GALLERY
    @ColumnInfo(defaultValue = "''")
    val imageSource: String = "",

    // Full result as JSON (see SkinResultJson)
    @ColumnInfo(defaultValue = "''")
    val metricsJson: String = ""
)
