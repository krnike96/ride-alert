package com.example.ridealert.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface TripDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(trip: TripEntity)

    @Query("SELECT * FROM trips WHERE clientTripId = :clientTripId LIMIT 1")
    suspend fun findById(clientTripId: String): TripEntity?

    @Query("SELECT * FROM trips WHERE syncStatus = 'PENDING_CREATE'")
    suspend fun getPendingCreates(): List<TripEntity>

    @Query("SELECT * FROM trips WHERE syncStatus = 'PENDING_END'")
    suspend fun getPendingEnds(): List<TripEntity>

    @Query("SELECT * FROM trips ORDER BY startTimestampIso DESC LIMIT 50")
    suspend fun getRecentTrips(): List<TripEntity>

    @Query("UPDATE trips SET serverTripId = :serverTripId, syncStatus = :syncStatus WHERE clientTripId = :clientTripId")
    suspend fun markCreated(clientTripId: String, serverTripId: String, syncStatus: String = TripEntity.SYNC_SYNCED)

    @Query("UPDATE trips SET endTimestampIso = :endIso, status = 'COMPLETED', syncStatus = :syncStatus WHERE clientTripId = :clientTripId")
    suspend fun markEnded(clientTripId: String, endIso: String, syncStatus: String = TripEntity.SYNC_PENDING_END)

    @Query("UPDATE trips SET syncStatus = 'SYNCED' WHERE clientTripId = :clientTripId")
    suspend fun markSynced(clientTripId: String)
}
