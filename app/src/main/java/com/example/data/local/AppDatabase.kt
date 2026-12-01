package com.example.data.local

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

data class SnxScanRecord(
  val payloadHash: String,
  val encryptedExitCode: String,
  val exitCodeIv: String,
  val createdAtMillis: Long,
  val fileName: String,
)

class AppDatabase private constructor(context: Context) :
  SQLiteOpenHelper(context.applicationContext, DATABASE_NAME, null, DATABASE_VERSION) {

  private val historyFlow = MutableStateFlow<List<QrHistoryEntity>>(emptyList())

  override fun onCreate(db: SQLiteDatabase) {
    db.execSQL(
      """
      CREATE TABLE IF NOT EXISTS $TABLE_HISTORY (
        $COL_ID INTEGER PRIMARY KEY AUTOINCREMENT,
        $COL_CREATED_AT INTEGER NOT NULL,
        $COL_FILE_NAME TEXT NOT NULL,
        $COL_SUBJECT TEXT NOT NULL DEFAULT '',
        $COL_CLASS_NAME TEXT NOT NULL DEFAULT '',
        $COL_PLATFORM_LABEL TEXT NOT NULL,
        $COL_SAVE_STATUS TEXT NOT NULL,
        $COL_IMAGE_URI TEXT,
        $COL_LOCAL_ARCHIVE_PATH TEXT,
        $COL_RESOLUTION_PX INTEGER NOT NULL,
        $COL_USED_LOGO INTEGER NOT NULL
      )
      """
        .trimIndent()
    )
    createSnxScanTable(db)
  }

  private fun createSnxScanTable(db: SQLiteDatabase) {
    db.execSQL(
      """
      CREATE TABLE IF NOT EXISTS $TABLE_SNX_LOOKUP (
        $COL_PAYLOAD_HASH TEXT PRIMARY KEY,
        $COL_ENC_EXIT_CODE TEXT NOT NULL,
        $COL_EXIT_CODE_IV TEXT NOT NULL,
        $COL_CREATED_AT INTEGER NOT NULL,
        $COL_FILE_NAME TEXT NOT NULL
      )
      """
        .trimIndent()
    )
  }

  override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
    if (oldVersion < 2) {
      createSnxScanTable(db)
    }
    if (oldVersion < 3) {
      db.execSQL("ALTER TABLE $TABLE_HISTORY ADD COLUMN $COL_SUBJECT TEXT NOT NULL DEFAULT ''")
      db.execSQL("ALTER TABLE $TABLE_HISTORY ADD COLUMN $COL_CLASS_NAME TEXT NOT NULL DEFAULT ''")
    }
    if (oldVersion < 4) {
      db.execSQL("ALTER TABLE $TABLE_HISTORY ADD COLUMN $COL_LOCAL_ARCHIVE_PATH TEXT")
    }
  }

  override fun onDowngrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
    db.execSQL("DROP TABLE IF EXISTS $TABLE_HISTORY")
    db.execSQL("DROP TABLE IF EXISTS $TABLE_SNX_LOOKUP")
    onCreate(db)
  }

  fun observeAllHistory(): Flow<List<QrHistoryEntity>> = historyFlow.asStateFlow()

  fun observeCount(): Flow<Int> = historyFlow.map { it.size }

  suspend fun refreshHistory() {
    withContext(Dispatchers.IO) {
      historyFlow.value = queryAllSync()
    }
  }

  suspend fun insertHistory(item: QrHistoryEntity): Long =
    withContext(Dispatchers.IO) {
      val values =
        ContentValues().apply {
          put(COL_CREATED_AT, item.createdAtMillis)
          put(COL_FILE_NAME, item.fileName)
          put(COL_SUBJECT, item.subject)
          put(COL_CLASS_NAME, item.className)
          put(COL_PLATFORM_LABEL, item.platformLabel)
          put(COL_SAVE_STATUS, item.saveStatus)
          put(COL_IMAGE_URI, item.imageUri)
          put(COL_LOCAL_ARCHIVE_PATH, item.localArchivePath)
          put(COL_RESOLUTION_PX, item.resolutionPx)
          put(COL_USED_LOGO, if (item.usedLogo) 1 else 0)
        }
      val rowId = writableDatabase.insert(TABLE_HISTORY, null, values)
      historyFlow.value = queryAllSync()
      rowId
    }

  suspend fun updateHistoryEntry(
    id: Long,
    fileName: String,
    saveStatus: String,
    imageUri: String?,
    resolutionPx: Int,
    usedLogo: Boolean,
    localArchivePath: String? = null,
    updateArchivePath: Boolean = false,
  ) {
    withContext(Dispatchers.IO) {
      val values =
        ContentValues().apply {
          put(COL_FILE_NAME, fileName)
          put(COL_SAVE_STATUS, saveStatus)
          put(COL_IMAGE_URI, imageUri)
          put(COL_RESOLUTION_PX, resolutionPx)
          put(COL_USED_LOGO, if (usedLogo) 1 else 0)
          if (updateArchivePath) {
            put(COL_LOCAL_ARCHIVE_PATH, localArchivePath)
          }
        }
      writableDatabase.update(TABLE_HISTORY, values, "$COL_ID = ?", arrayOf(id.toString()))
      historyFlow.value = queryAllSync()
    }
  }

  suspend fun deleteById(id: Long) {
    withContext(Dispatchers.IO) {
      writableDatabase.delete(TABLE_HISTORY, "$COL_ID = ?", arrayOf(id.toString()))
      historyFlow.value = queryAllSync()
    }
  }

  suspend fun clearAll() {
    withContext(Dispatchers.IO) {
      writableDatabase.delete(TABLE_HISTORY, null, null)
      historyFlow.value = emptyList()
    }
  }

  // --- Local SHA-256 Lookup Storage (encrypted via Android Keystore, never shown in History UI) ---

  suspend fun saveSnxScanRecord(record: SnxScanRecord) {
    withContext(Dispatchers.IO) {
      val values =
        ContentValues().apply {
          put(COL_PAYLOAD_HASH, record.payloadHash)
          put(COL_ENC_EXIT_CODE, record.encryptedExitCode)
          put(COL_EXIT_CODE_IV, record.exitCodeIv)
          put(COL_CREATED_AT, record.createdAtMillis)
          put(COL_FILE_NAME, record.fileName)
        }
      writableDatabase.insertWithOnConflict(
        TABLE_SNX_LOOKUP,
        null,
        values,
        SQLiteDatabase.CONFLICT_REPLACE,
      )
    }
  }

  suspend fun findSnxScanRecordByHash(payloadHash: String): SnxScanRecord? =
    withContext(Dispatchers.IO) {
      val cursor =
        readableDatabase.query(
          TABLE_SNX_LOOKUP,
          null,
          "$COL_PAYLOAD_HASH = ?",
          arrayOf(payloadHash),
          null,
          null,
          null,
          "1",
        )
      cursor.use { c ->
        if (!c.moveToFirst()) return@withContext null
        SnxScanRecord(
          payloadHash = c.getString(c.getColumnIndexOrThrow(COL_PAYLOAD_HASH)),
          encryptedExitCode = c.getString(c.getColumnIndexOrThrow(COL_ENC_EXIT_CODE)),
          exitCodeIv = c.getString(c.getColumnIndexOrThrow(COL_EXIT_CODE_IV)),
          createdAtMillis = c.getLong(c.getColumnIndexOrThrow(COL_CREATED_AT)),
          fileName = c.getString(c.getColumnIndexOrThrow(COL_FILE_NAME)),
        )
      }
    }

  private fun queryAllSync(): List<QrHistoryEntity> {
    val result = mutableListOf<QrHistoryEntity>()
    val cursor =
      readableDatabase.query(
        TABLE_HISTORY,
        null,
        null,
        null,
        null,
        null,
        "$COL_CREATED_AT DESC",
      )
    cursor.use { c ->
      val idxId = c.getColumnIndexOrThrow(COL_ID)
      val idxCreatedAt = c.getColumnIndexOrThrow(COL_CREATED_AT)
      val idxFileName = c.getColumnIndexOrThrow(COL_FILE_NAME)
      val idxSubject = c.getColumnIndexOrThrow(COL_SUBJECT)
      val idxClassName = c.getColumnIndexOrThrow(COL_CLASS_NAME)
      val idxPlatform = c.getColumnIndexOrThrow(COL_PLATFORM_LABEL)
      val idxStatus = c.getColumnIndexOrThrow(COL_SAVE_STATUS)
      val idxUri = c.getColumnIndexOrThrow(COL_IMAGE_URI)
      val idxArchivePath = c.getColumnIndexOrThrow(COL_LOCAL_ARCHIVE_PATH)
      val idxRes = c.getColumnIndexOrThrow(COL_RESOLUTION_PX)
      val idxLogo = c.getColumnIndexOrThrow(COL_USED_LOGO)

      while (c.moveToNext()) {
        result.add(
          QrHistoryEntity(
            id = c.getLong(idxId),
            createdAtMillis = c.getLong(idxCreatedAt),
            fileName = c.getString(idxFileName),
            subject = c.getString(idxSubject),
            className = c.getString(idxClassName),
            platformLabel = c.getString(idxPlatform),
            saveStatus = c.getString(idxStatus),
            imageUri = if (c.isNull(idxUri)) null else c.getString(idxUri),
            localArchivePath =
              if (c.isNull(idxArchivePath)) null else c.getString(idxArchivePath),
            resolutionPx = c.getInt(idxRes),
            usedLogo = c.getInt(idxLogo) != 0,
          )
        )
      }
    }
    return result
  }

  companion object {
    private const val DATABASE_NAME = "snipexam_qr_history.db"
    private const val DATABASE_VERSION = 4
    private const val TABLE_HISTORY = "qr_history"
    private const val TABLE_SNX_LOOKUP = "snx_scan_records"

    private const val COL_ID = "id"
    private const val COL_CREATED_AT = "created_at_millis"
    private const val COL_FILE_NAME = "file_name"
    private const val COL_SUBJECT = "subject"
    private const val COL_CLASS_NAME = "class_name"
    private const val COL_PLATFORM_LABEL = "platform_label"
    private const val COL_SAVE_STATUS = "save_status"
    private const val COL_IMAGE_URI = "image_uri"
    private const val COL_LOCAL_ARCHIVE_PATH = "local_archive_path"
    private const val COL_RESOLUTION_PX = "resolution_px"
    private const val COL_USED_LOGO = "used_logo"

    private const val COL_PAYLOAD_HASH = "payload_hash"
    private const val COL_ENC_EXIT_CODE = "encrypted_exit_code"
    private const val COL_EXIT_CODE_IV = "exit_code_iv"

    @Volatile private var INSTANCE: AppDatabase? = null

    fun getInstance(context: Context): AppDatabase {
      return INSTANCE
        ?: synchronized(this) {
          INSTANCE ?: AppDatabase(context.applicationContext).also { INSTANCE = it }
        }
    }
  }
}
