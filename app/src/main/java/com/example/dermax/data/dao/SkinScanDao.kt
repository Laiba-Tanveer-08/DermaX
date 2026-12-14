package com.example.dermax.data.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.example.dermax.data.entity.SkinScan

@Dao
interface SkinScanDao {
    @Insert
    suspend fun insert(item: SkinScan): Long

    @Update
    suspend fun update(item: SkinScan)

    @Delete
    suspend fun delete(item: SkinScan)

    @Query("SELECT * FROM SkinScans WHERE userId = :userId ORDER BY date DESC")
    suspend fun getForUser(userId: Long): List<SkinScan>
}
