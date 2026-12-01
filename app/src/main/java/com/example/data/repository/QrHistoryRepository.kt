package com.example.data.repository

import com.example.data.local.AppDatabase
import com.example.data.local.QrHistoryEntity
import com.example.data.local.SnxScanRecord
import kotlinx.coroutines.flow.Flow

class QrHistoryRepository(private val database: AppDatabase) {

  val allHistory: Flow<List<QrHistoryEntity>> = database.observeAllHistory()
  val historyCount: Flow<Int> = database.observeCount()

  suspend fun refresh() = database.refreshHistory()

  suspend fun insert(item: QrHistoryEntity): Long = database.insertHistory(item)

  suspend fun updateEntry(
    id: Long,
    fileName: String,
    saveStatus: String,
    imageUri: String?,
    resolutionPx: Int,
    usedLogo: Boolean,
    localArchivePath: String? = null,
    updateArchivePath: Boolean = false,
  ) =
    database.updateHistoryEntry(
      id = id,
      fileName = fileName,
      saveStatus = saveStatus,
      imageUri = imageUri,
      resolutionPx = resolutionPx,
      usedLogo = usedLogo,
      localArchivePath = localArchivePath,
      updateArchivePath = updateArchivePath,
    )

  suspend fun deleteById(id: Long) = database.deleteById(id)

  suspend fun clearAll() = database.clearAll()

  suspend fun saveSnxScanRecord(record: SnxScanRecord) = database.saveSnxScanRecord(record)

  suspend fun findSnxScanRecordByHash(payloadHash: String): SnxScanRecord? =
    database.findSnxScanRecordByHash(payloadHash)
}
