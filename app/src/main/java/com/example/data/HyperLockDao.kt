package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface HyperLockDao {

    @Query("SELECT * FROM bundle_history ORDER BY isPinned DESC, lastOpenedAt DESC LIMIT 50")
    fun observeHistory(): Flow<List<BundleHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHistory(entry: BundleHistoryEntity): Long

    @Query("UPDATE bundle_history SET isPinned = :pinned WHERE id = :id")
    suspend fun setPinned(id: Long, pinned: Boolean)

    @Query("DELETE FROM bundle_history WHERE id = :id")
    suspend fun deleteHistory(id: Long)

    @Query("DELETE FROM bundle_history")
    suspend fun clearHistory()

    @Query("DELETE FROM bundle_history WHERE fileName = :fileName AND sha256Prefix = :shaPrefix")
    suspend fun deleteDuplicateHistory(fileName: String, shaPrefix: String)

    @Query("SELECT * FROM key_profiles ORDER BY createdAt DESC")
    fun observeKeyProfiles(): Flow<List<KeyProfileEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertKeyProfile(profile: KeyProfileEntity): Long

    @Query("DELETE FROM key_profiles WHERE id = :id")
    suspend fun deleteKeyProfile(id: Long)
}
