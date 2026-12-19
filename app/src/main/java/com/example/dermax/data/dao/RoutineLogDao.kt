package com.example.dermax.data.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.dermax.data.entity.RoutineLog

@Dao
interface RoutineLogDao {
    // Same step + same date is replaced, so ticking twice never makes two rows
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: RoutineLog): Long

    @Update
    suspend fun update(item: RoutineLog)

    @Delete
    suspend fun delete(item: RoutineLog)

    // Home / Weekly plan: what is ticked on one day
    @Query("SELECT * FROM RoutineLogs WHERE userId = :userId AND date = :date")
    suspend fun getForDate(userId: Long, date: String): List<RoutineLog>

    // Weekly plan: a date range (yyyy-MM-dd text sorts correctly)
    @Query("SELECT * FROM RoutineLogs WHERE userId = :userId AND date BETWEEN :from AND :to ORDER BY date, id")
    suspend fun getBetween(userId: Long, from: String, to: String): List<RoutineLog>

    // Assistant / Progress adherence: number of ticked steps in a range
    @Query("SELECT COUNT(*) FROM RoutineLogs WHERE userId = :userId AND completed = 1 AND date BETWEEN :from AND :to")
    suspend fun countCompleted(userId: Long, from: String, to: String): Int
}
