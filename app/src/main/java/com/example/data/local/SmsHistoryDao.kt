package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface SmsHistoryDao {
    @Query("SELECT * FROM sms_history ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<SmsHistoryEntity>>

    @Query("SELECT * FROM sms_history WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): SmsHistoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: SmsHistoryEntity): Long

    @Update
    suspend fun update(entry: SmsHistoryEntity)

    @Query("UPDATE sms_history SET status = :status WHERE id = :id")
    suspend fun updateStatus(id: Long, status: String)

    @Query("DELETE FROM sms_history WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM sms_history")
    suspend fun deleteAll()
}
