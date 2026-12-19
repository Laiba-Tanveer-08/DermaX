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
    val isSample: Boolean = false
)
