package com.example.dermax.data.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** Weekly plan screen: reminder card and on/off switch. */
@Entity(
    tableName = "Reminders",
    foreignKeys = [ForeignKey(
        entity = User::class,
        parentColumns = ["id"],
        childColumns = ["userId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("userId")]
)
data class Reminder(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userId: Long,
    val title: String,
    @ColumnInfo(defaultValue = "''")
    val message: String = "",
    @ColumnInfo(defaultValue = "''")
    val time: String = "",            // 08:00
    @ColumnInfo(defaultValue = "'DAILY'")
    val days: String = "DAILY",
    @ColumnInfo(defaultValue = "1")
    val enabled: Boolean = true
)
