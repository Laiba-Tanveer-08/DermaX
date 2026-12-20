package com.example.dermax.data.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Screens: Product Scan ("3 ingredients with benefits", caution note) and Assistant.
 * purpose = the benefit shown next to the ingredient name.
 *
 * One row per DIFFERENT ingredient. Products point to these rows through the
 * ProductIngredients table, so "Glycerin" is stored once and reused by every product.
 * normalizedName is the lower-case key (see IngredientNames.key) and is UNIQUE.
 */
@Entity(
    tableName = "Ingredients",
    indices = [Index(value = ["normalizedName"], unique = true)]
)
data class Ingredient(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val purpose: String,
    val precautions: String,
    val conflictsWith: String,        // comma separated names

    // 1 = can irritate, the screen shows a caution
    @ColumnInfo(defaultValue = "0")
    val isIrritant: Boolean = false,

    // Added in database version 4. Always set it through ProductRepository.
    @ColumnInfo(defaultValue = "''")
    val normalizedName: String = ""
)
