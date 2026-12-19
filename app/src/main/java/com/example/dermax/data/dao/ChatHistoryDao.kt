package com.example.dermax.data.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.example.dermax.data.entity.ChatHistory

@Dao
interface ChatHistoryDao {
    @Insert
    suspend fun insert(item: ChatHistory): Long

    @Update
    suspend fun update(item: ChatHistory)

    @Delete
    suspend fun delete(item: ChatHistory)

    @Query("SELECT * FROM ChatHistory WHERE userId = :userId ORDER BY timestamp, id")
    suspend fun getForUser(userId: Long): List<ChatHistory>

    @Query("DELETE FROM ChatHistory WHERE userId = :userId")
    suspend fun deleteAll(userId: Long)
}
