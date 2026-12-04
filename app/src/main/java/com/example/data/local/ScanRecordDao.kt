package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ScanRecordDao {

    @Query("SELECT * FROM scan_records ORDER BY isPinned DESC, updatedAt DESC")
    fun observeAll(): Flow<List<ScanRecordEntity>>

    @Query("SELECT * FROM scan_records WHERE isMyCard = 1 ORDER BY updatedAt DESC")
    fun observeMyCards(): Flow<List<ScanRecordEntity>>

    @Query("SELECT * FROM scan_records ORDER BY updatedAt DESC")
    suspend fun getAllOnce(): List<ScanRecordEntity>

    @Query("SELECT * FROM scan_records WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): ScanRecordEntity?

    @Query("SELECT * FROM scan_records WHERE rawValue = :rawValue LIMIT 1")
    suspend fun findByRawValue(rawValue: String): ScanRecordEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: ScanRecordEntity): Long

    @Update
    suspend fun update(entity: ScanRecordEntity)

    @Query("UPDATE scan_records SET isPinned = :pinned, updatedAt = :updatedAt WHERE id = :id")
    suspend fun setPinned(id: Long, pinned: Boolean, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE scan_records SET isMyCard = :isCard, isPinned = CASE WHEN :isCard = 1 THEN 1 ELSE isPinned END, updatedAt = :updatedAt WHERE id = :id")
    suspend fun setMyCard(id: Long, isCard: Boolean, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE scan_records SET note = :note, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateNote(id: Long, note: String, updatedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM scan_records WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM scan_records WHERE isPinned = 0 AND isMyCard = 0")
    suspend fun clearUnpinned()
}
