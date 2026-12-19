package com.example.dermax.data.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.example.dermax.data.entity.Routine

@Dao
interface RoutineDao {
    @Insert
    suspend fun insert(item: Routine): Long

    @Update
    suspend fun update(item: Routine)

    @Delete
    suspend fun delete(item: Routine)

    @Query("SELECT * FROM Routines WHERE userId = :userId AND type = :type ORDER BY stepOrder")
    suspend fun getSteps(userId: Long, type: String): List<Routine>

    @Query("DELETE FROM Routines WHERE userId = :userId AND type = :type")
    suspend fun clear(userId: Long, type: String)

    // day = MON, TUE, WED, THU, FRI, SAT, SUN  (Home "Today's routine", Weekly plan)
    @Query(
        "SELECT * FROM Routines WHERE userId = :userId AND type = :type " +
        "AND (days = 'DAILY' OR ',' || days || ',' LIKE '%,' || :day || ',%') ORDER BY stepOrder"
    )
    suspend fun getStepsForDay(userId: Long, type: String, day: String): List<Routine>

    @Query("SELECT * FROM Routines WHERE userId = :userId ORDER BY type DESC, stepOrder")
    suspend fun getAllForUser(userId: Long): List<Routine>
}
