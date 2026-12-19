package com.example.dermax.data.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Screens: Product Scan ("3 ingredients with benefits", caution note) and Assistant.
 * purpose = the benefit shown next to the ingredient name.
 */
@Entity(tableName = "Ingredients")
data class Ingredient(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val purpose: String,
    val precautions: String,
    val conflictsWith: String,        // comma separated names

    // 1 = can irritate, the screen shows a caution
    @ColumnInfo(defaultValue = "0")
    val isIrritant: Boolean = false
)
