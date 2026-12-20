package com.example.dermax.data.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Screens: Profile setup, Skin type, Concerns, Budget, Settings, Home greeting, Assistant profile strip.
 */
@Entity(tableName = "Users")
data class User(

    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    // Profile setup screen
    val name: String,

    @ColumnInfo(defaultValue = "''")
    val email: String = "",

    @ColumnInfo(defaultValue = "0")
    val age: Int = 0,

    @ColumnInfo(defaultValue = "''")
    val location: String = "",

    // Skin information screens
    val ageGroup: String = "",
    val skinType: String = "",
    val concerns: String = "",
    val sensitivities: String = "",

    // Budget screen ("Rs 10,000/mo" text, amount in Rs, Local / International / Both)
    val budget: String = "",

    // The SQL default stays 45 (it must match old databases); real values are saved in Rs
    @ColumnInfo(defaultValue = "45")
    val budgetAmount: Float = 10000f,

    @ColumnInfo(defaultValue = "'BOTH'")
    val productPreference: String = "BOTH",

    // Home / Assistant: "Day 10" counter starts from this date (yyyy-MM-dd)
    @ColumnInfo(defaultValue = "''")
    val routineStartDate: String = "",

    // Home / Rescan: "Next rescan" = last scan date + this many days
    @ColumnInfo(defaultValue = "14")
    val rescanIntervalDays: Int = 14
)
