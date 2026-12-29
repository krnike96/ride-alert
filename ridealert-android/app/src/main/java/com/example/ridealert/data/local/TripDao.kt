package com.example.ridealert.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface TripDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(trip: TripEntity)

    @Query("SELECT * FROM trips WHERE clientTripId = :clientTripId LIMIT 1")
    suspend fun findById(clientTripId: String): TripEntity?

    @Query("SELECT * FROM trips WHERE driverId = :driverId AND syncStatus = 'PENDING_CREATE'")
    suspend fun getPendingCreatesForDriver(driverId: String): List<TripEntity>

    @Query("SELECT * FROM trips WHERE driverId = :driverId AND syncStatus = 'PENDING_END'")
    suspend fun getPendingEndsForDriver(driverId: String): List<TripEntity>

    @Query("SELECT * FROM trips WHERE driverId = :driverId ORDER BY startTimestampIso DESC LIMIT 50")
    suspend fun getRecentTripsForDriver(driverId: String): List<TripEntity>

    @Query("SELECT * FROM trips WHERE driverId = :driverId ORDER BY startTimestampIso DESC LIMIT 50")
    fun observeRecentTripsForDriver(driverId: String): Flow<List<TripEntity>>

    @Query("SELECT COUNT(*) FROM trips WHERE driverId = :driverId")
    fun observeTripCountForDriver(driverId: String): Flow<Int>

    // Atomic transition preserves PENDING_END if the driver stopped the trip while startTrip was in flight.
    @Query(
        """
        UPDATE trips
           SET serverTripId = :serverTripId,
               syncStatus = CASE WHEN status = 'COMPLETED' THEN 'PENDING_END' ELSE 'SYNCED' END
         WHERE clientTripId = :clientTripId
        """
    )
    suspend fun markCreatedAtomic(clientTripId: String, serverTripId: String)

    @Query("UPDATE trips SET endTimestampIso = :endIso, status = 'COMPLETED', syncStatus = :syncStatus WHERE clientTripId = :clientTripId")
    suspend fun markEnded(clientTripId: String, endIso: String, syncStatus: String = TripEntity.SYNC_PENDING_END)

    @Query("UPDATE trips SET syncStatus = 'SYNCED' WHERE clientTripId = :clientTripId")
    suspend fun markSynced(clientTripId: String)

    @Query(
        """
        DELETE FROM trips
         WHERE status = 'COMPLETED'
           AND syncStatus = 'SYNCED'
           AND endTimestampIso IS NOT NULL
           AND endTimestampIso < :cutoffIso
           AND NOT EXISTS (SELECT 1 FROM fatigue_events fe WHERE fe.clientTripId = trips.clientTripId AND fe.synced = 0)
        """
    )
    suspend fun deleteSyncedOlderThan(cutoffIso: String): Int
}
