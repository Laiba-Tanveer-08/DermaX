package com.example.dermax.data.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Tick boxes. One row = one routine step on one day.
 * Screens: Home ("Completed at 8:05 AM"), Weekly plan checklist, Assistant "Adherence", Progress adherence.
 */
@Entity(
    tableName = "RoutineLogs",
    foreignKeys = [
        ForeignKey(
            entity = User::class,
            parentColumns = ["id"],
            childColumns = ["userId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = Routine::class,
            parentColumns = ["id"],
            childColumns = ["routineId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index("userId"),
        Index(value = ["routineId", "date"], unique = true)
    ]
)
data class RoutineLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userId: Long,
    val routineId: Long,
    val date: String,                 // yyyy-MM-dd
    @ColumnInfo(defaultValue = "0")
    val completed: Boolean = false,
    @ColumnInfo(defaultValue = "''")
    val completedAt: String = ""      // "8:05 AM"
)
