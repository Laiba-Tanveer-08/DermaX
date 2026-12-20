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

    @Query("SELECT * FROM SkinScans WHERE userId = :userId ORDER BY date DESC, id DESC")
    suspend fun getForUser(userId: Long): List<SkinScan>

    @Query("SELECT * FROM SkinScans WHERE id = :id")
    suspend fun getById(id: Long): SkinScan?

    @Query("DELETE FROM SkinScans WHERE id = :id")
    suspend fun deleteById(id: Long)

    // How many OTHER scans point to the same photo file (0 = the file is safe to delete with its scan)
    @Query("SELECT COUNT(*) FROM SkinScans WHERE imagePath = :path AND id != :exceptId")
    suspend fun countOtherScansUsingImage(path: String, exceptId: Long): Int

    // ---- Real scans only (isSample = 0). Use these in Routine, Progress and Assistant. ----
    // Newest first. Scans from the same day are ordered by id, so a second scan never hides the first one.
    @Query("SELECT * FROM SkinScans WHERE userId = :userId AND isSample = 0 ORDER BY date DESC, id DESC")
    suspend fun getRealForUser(userId: Long): List<SkinScan>

    @Query("SELECT * FROM SkinScans WHERE userId = :userId AND isSample = 0 ORDER BY date DESC, id DESC LIMIT 1")
    suspend fun getLatestReal(userId: Long): SkinScan?

    @Query("SELECT * FROM SkinScans WHERE userId = :userId AND isSample = 0 ORDER BY date DESC, id DESC LIMIT 1 OFFSET 1")
    suspend fun getPreviousReal(userId: Long): SkinScan?

    @Query("SELECT COUNT(*) FROM SkinScans WHERE userId = :userId AND isSample = 0")
    suspend fun countReal(userId: Long): Int

    // Newest scan (Home overview, Scan result, Progress "latest")
    @Query("SELECT * FROM SkinScans WHERE userId = :userId ORDER BY date DESC, id DESC LIMIT 1")
    suspend fun getLatest(userId: Long): SkinScan?

    // The scan before the newest one (Progress / Rescan "before vs now")
    @Query("SELECT * FROM SkinScans WHERE userId = :userId ORDER BY date DESC, id DESC LIMIT 1 OFFSET 1")
    suspend fun getPrevious(userId: Long): SkinScan?

    // Oldest scan first, for trend lines on the Progress screen
    @Query("SELECT * FROM SkinScans WHERE userId = :userId AND date >= :fromDate ORDER BY date, id")
    suspend fun getSince(userId: Long, fromDate: String): List<SkinScan>
}
