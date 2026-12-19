package com.example.dermax.data.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * One row = one step. Screens: Routine (AM / PM), Home "Today's routine", Weekly plan.
 */
@Entity(
    tableName = "Routines",
    foreignKeys = [
        ForeignKey(
            entity = User::class,
            parentColumns = ["id"],
            childColumns = ["userId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = Product::class,
            parentColumns = ["id"],
            childColumns = ["productId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [Index("userId"), Index("productId")]
)
data class Routine(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userId: Long,
    val type: String,                 // MORNING / NIGHT
    val stepOrder: Int,
    val productName: String,
    val reason: String,

    // Link to the product in My Products (empty if the step has no saved product)
    val productId: Long? = null,
    @ColumnInfo(defaultValue = "''")
    val category: String = "",        // "Cleanser" in "Cleanser • Daily"
    @ColumnInfo(defaultValue = "'Daily'")
    val frequency: String = "Daily",
    @ColumnInfo(defaultValue = "''")
    val instructions: String = "",    // how-to text
    @ColumnInfo(defaultValue = "''")
    val time: String = "",            // Weekly plan, e.g. 08:00
    @ColumnInfo(defaultValue = "'DAILY'")
    val days: String = "DAILY"        // DAILY or "MON,WED,FRI"
)
