package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "bundle_history")
data class BundleHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val fileName: String,
    val sourceUri: String?,
    val fileSizeBytes: Long,
    val engineVersion: String,
    val formatVersion: Int,
    val compressionLabel: String,
    val nodeCount: Int,
    val isValidUnityFs: Boolean,
    val cipherSummary: String,
    val sha256Prefix: String,
    val isPinned: Boolean = false,
    val isSample: Boolean = false,
    val sampleEncrypted: Boolean = false,
    val lastOpenedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "key_profiles")
data class KeyProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileName: String,
    val cipherModeName: String,
    val keyValue: String,
    val ivHex: String = "",
    val headerSkipBytes: Int = 0,
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis()
)
