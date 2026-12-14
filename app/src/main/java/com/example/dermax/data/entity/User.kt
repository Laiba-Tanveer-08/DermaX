package com.example.dermax.data.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "Users")
data class User(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val ageGroup: String,
    val skinType: String,
    val concerns: String,
    val budget: String,
    val sensitivities: String
)
