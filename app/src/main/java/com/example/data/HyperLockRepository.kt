package com.example.data

import com.example.engine.CipherConfig
import com.example.engine.CipherMode
import com.example.engine.ParsedBundle
import kotlinx.coroutines.flow.Flow

class HyperLockRepository(private val dao: HyperLockDao) {

    val history: Flow<List<BundleHistoryEntity>> = dao.observeHistory()
    val keyProfiles: Flow<List<KeyProfileEntity>> = dao.observeKeyProfiles()

    suspend fun recordBundle(
        bundle: ParsedBundle,
        isSample: Boolean = false,
        sampleEncrypted: Boolean = false
    ) {
        val shaPrefix = bundle.sha256.take(12)
        dao.deleteDuplicateHistory(bundle.fileName, shaPrefix)
        dao.insertHistory(
            BundleHistoryEntity(
                fileName = bundle.fileName,
                sourceUri = bundle.sourceUri,
                fileSizeBytes = bundle.rawBytes.size.toLong(),
                engineVersion = bundle.header?.engineVersion ?: "Chưa xác định",
                formatVersion = bundle.header?.formatVersion ?: 0,
                compressionLabel = bundle.header?.compressionType?.label ?: "Raw",
                nodeCount = bundle.nodes.size,
                isValidUnityFs = bundle.isValidUnityFs,
                cipherSummary = bundle.cipherApplied.summary(),
                sha256Prefix = shaPrefix,
                isPinned = false,
                isSample = isSample,
                sampleEncrypted = sampleEncrypted,
                lastOpenedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun togglePin(id: Long, pinned: Boolean) = dao.setPinned(id, pinned)
    suspend fun deleteHistory(id: Long) = dao.deleteHistory(id)
    suspend fun clearHistory() = dao.clearHistory()

    suspend fun saveKeyProfile(
        name: String,
        config: CipherConfig,
        note: String = ""
    ) {
        dao.insertKeyProfile(
            KeyProfileEntity(
                profileName = name.trim(),
                cipherModeName = config.mode.name,
                keyValue = config.key.trim(),
                ivHex = config.ivHex.trim(),
                headerSkipBytes = config.headerSkipBytes,
                note = note.trim()
            )
        )
    }

    suspend fun deleteKeyProfile(id: Long) = dao.deleteKeyProfile(id)

    fun toCipherConfig(profile: KeyProfileEntity): CipherConfig {
        val mode = CipherMode.entries.find { it.name == profile.cipherModeName } ?: CipherMode.NONE
        return CipherConfig(
            mode = mode,
            key = profile.keyValue,
            ivHex = profile.ivHex,
            headerSkipBytes = profile.headerSkipBytes
        )
    }
}
