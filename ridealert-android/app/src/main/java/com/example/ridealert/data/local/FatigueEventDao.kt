package com.example.ridealert.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface FatigueEventDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertEvent(event: FatigueEventEntity): Long

    @Query(
        """
        SELECT fe.*
          FROM fatigue_events fe
          INNER JOIN trips t ON t.clientTripId = fe.clientTripId
         WHERE t.driverId = :driverId
           AND fe.synced = 0
         ORDER BY fe.eventTimestampIso ASC
        """
    )
    suspend fun getPendingEventsForDriver(driverId: String): List<FatigueEventEntity>

    @Query(
        """
        SELECT COUNT(*)
          FROM fatigue_events fe
          INNER JOIN trips t ON t.clientTripId = fe.clientTripId
         WHERE t.driverId = :driverId
           AND fe.synced = 0
        """
    )
    suspend fun countPendingForDriver(driverId: String): Int

    @Query(
        """
        SELECT COUNT(*)
          FROM fatigue_events fe
          INNER JOIN trips t ON t.clientTripId = fe.clientTripId
         WHERE t.driverId = :driverId
           AND fe.synced = 0
        """
    )
    fun observePendingCountForDriver(driverId: String): Flow<Int>

    @Query("SELECT COUNT(*) FROM fatigue_events WHERE clientTripId = :clientTripId AND synced = 0")
    suspend fun countPendingForTrip(clientTripId: String): Int

    @Query("SELECT * FROM fatigue_events WHERE clientTripId = :clientTripId ORDER BY eventTimestampIso ASC")
    suspend fun getEventsForTrip(clientTripId: String): List<FatigueEventEntity>

    @Query(
        """
        SELECT fe.*
          FROM fatigue_events fe
          INNER JOIN trips t ON t.clientTripId = fe.clientTripId
         WHERE t.driverId = :driverId
         ORDER BY fe.eventTimestampIso DESC
         LIMIT 50
        """
    )
    fun observeRecentEventsForDriver(driverId: String): Flow<List<FatigueEventEntity>>

    @Query(
        """
        SELECT COUNT(*)
          FROM fatigue_events fe
          INNER JOIN trips t ON t.clientTripId = fe.clientTripId
         WHERE t.driverId = :driverId
        """
    )
    fun observeEventCountForDriver(driverId: String): Flow<Int>

    @Query("UPDATE fatigue_events SET synced = 1 WHERE clientEventId IN (:ids)")
    suspend fun markSynced(ids: List<String>): Int

    @Query("DELETE FROM fatigue_events WHERE synced = 1 AND eventTimestampIso < :cutoffIso")
    suspend fun deleteSyncedOlderThan(cutoffIso: String): Int
}
