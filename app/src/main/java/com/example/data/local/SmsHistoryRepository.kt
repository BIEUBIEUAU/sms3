package com.example.data.local

import kotlinx.coroutines.flow.Flow

class SmsHistoryRepository(private val dao: SmsHistoryDao) {
    val allHistory: Flow<List<SmsHistoryEntity>> = dao.observeAll()

    suspend fun getById(id: Long): SmsHistoryEntity? = dao.getById(id)

    suspend fun insert(entry: SmsHistoryEntity): Long = dao.insert(entry)

    suspend fun update(entry: SmsHistoryEntity) = dao.update(entry)

    suspend fun updateStatus(id: Long, status: SmsHistoryStatus) =
        dao.updateStatus(id, status.name)

    suspend fun deleteById(id: Long) = dao.deleteById(id)

    suspend fun clearAll() = dao.deleteAll()
}
