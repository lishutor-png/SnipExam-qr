package com.example.data.local

data class QrHistoryEntity(
  val id: Long = 0,
  val createdAtMillis: Long,
  val fileName: String,
  val subject: String = "",
  val className: String = "",
  val platformLabel: String,
  val saveStatus: String,
  val imageUri: String?,
  val localArchivePath: String? = null,
  val resolutionPx: Int,
  val usedLogo: Boolean,
)
