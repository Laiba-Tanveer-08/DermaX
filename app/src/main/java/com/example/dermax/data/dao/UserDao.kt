package com.example.dermax.data.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.example.dermax.data.entity.User

@Dao
interface UserDao {
    @Insert
    suspend fun insert(item: User): Long

    @Update
    suspend fun update(item: User)

    @Delete
    suspend fun delete(item: User)

    @Query("SELECT * FROM Users WHERE id = :id")
    suspend fun getById(id: Long): User?

    @Query("SELECT * FROM Users ORDER BY id LIMIT 1")
    suspend fun getCurrent(): User?
}
