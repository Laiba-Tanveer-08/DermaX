package com.example.dermax.data.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * One table, three uses (see "status"):
 *  OWNED       -> My Products screen
 *  SCANNED     -> Product Scan screen result
 *  RECOMMENDED -> "Recommended additions" on the Routine screen
 *  PLANNED     -> chosen on the Recommend screen, not bought yet (used in the routine)
 */
@Entity(
    tableName = "Products",
    foreignKeys = [ForeignKey(
        entity = User::class,
        parentColumns = ["id"],
        childColumns = ["userId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("userId")]
)
data class Product(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userId: Long,
    val name: String,
    val brand: String,
    val category: String,             // Moisturizer, Cleanser, Serum, Sunscreen, Toner
    val ingredients: String,          // comma separated, first one is the "key ingredient"

    // My Products card
    @ColumnInfo(defaultValue = "''")
    val tag: String = "",             // Barrier-safe / Caution / Essential
    @ColumnInfo(defaultValue = "''")
    val usage: String = "",           // "AM / PM", "3x per week" ...
    val imagePath: String? = null,    // product photo
    @ColumnInfo(defaultValue = "'MANUAL'")
    val source: String = "MANUAL",    // CAMERA / GALLERY / MANUAL / SCAN
    @ColumnInfo(defaultValue = "'OWNED'")
    val status: String = "OWNED",     // OWNED / RECOMMENDED / SCANNED

    // Product Scan screen
    @ColumnInfo(defaultValue = "0")
    val compatibilityScore: Int = 0,  // "92% compatible"
    @ColumnInfo(defaultValue = "''")
    val compatibilitySummary: String = "",
    @ColumnInfo(defaultValue = "''")
    val cautionNote: String = "",

    // Routine screen: Keep / Reconsider
    @ColumnInfo(defaultValue = "''")
    val verdict: String = "",         // KEEP / CAUTION / REPLACE
    @ColumnInfo(defaultValue = "''")
    val verdictReason: String = "",

    // Routine screen: recommended additions
    @ColumnInfo(defaultValue = "0")
    val price: Float = 0f,
    @ColumnInfo(defaultValue = "''")
    val origin: String = "",          // LOCAL / INTERNATIONAL
    @ColumnInfo(defaultValue = "''")
    val whyRecommended: String = ""
)
