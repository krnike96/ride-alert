package com.example.ridealert.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface FatigueEventDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertEvent(event: FatigueEventEntity): Long

    @Query("SELECT * FROM fatigue_events WHERE synced = 0 ORDER BY eventTimestampIso ASC")
    suspend fun getPendingEvents(): List<FatigueEventEntity>

    @Query("SELECT COUNT(*) FROM fatigue_events WHERE synced = 0")
    suspend fun countPending(): Int

    @Query("SELECT * FROM fatigue_events ORDER BY eventTimestampIso DESC LIMIT 50")
    suspend fun getRecentEvents(): List<FatigueEventEntity>

    @Query("UPDATE fatigue_events SET synced = 1 WHERE clientEventId IN (:ids)")
    suspend fun markSynced(ids: List<String>): Int

    @Query("DELETE FROM fatigue_events WHERE synced = 1 AND eventTimestampIso < :cutoffIso")
    suspend fun deleteSyncedOlderThan(cutoffIso: String): Int
}
