package com.example.dermax.data.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "Ingredients")
data class Ingredient(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val purpose: String,
    val precautions: String,
    val conflictsWith: String
)
