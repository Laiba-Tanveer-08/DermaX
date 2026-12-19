package com.example.dermax.data.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.example.dermax.data.entity.Reminder

@Dao
interface ReminderDao {
    @Insert
    suspend fun insert(item: Reminder): Long

    @Update
    suspend fun update(item: Reminder)

    @Delete
    suspend fun delete(item: Reminder)

    @Query("SELECT * FROM Reminders WHERE userId = :userId ORDER BY time, id")
    suspend fun getForUser(userId: Long): List<Reminder>

    @Query("SELECT * FROM Reminders WHERE userId = :userId AND enabled = 1 ORDER BY time, id")
    suspend fun getEnabled(userId: Long): List<Reminder>
}
