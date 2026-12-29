package com.example.ridealert.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "trips")
data class TripEntity(
    @PrimaryKey val clientTripId: String,
    val serverTripId: String? = null,
    val driverId: String,
    val deviceIdentifier: String,
    val vehicleId: String? = null,
    val startTimestampIso: String,
    val endTimestampIso: String? = null,
    val status: String = STATUS_ACTIVE,
    val syncStatus: String = SYNC_PENDING_CREATE
) {
    companion object {
        const val STATUS_ACTIVE = "ACTIVE"
        const val STATUS_COMPLETED = "COMPLETED"
        const val SYNC_PENDING_CREATE = "PENDING_CREATE"
        const val SYNC_SYNCED = "SYNCED"
        const val SYNC_PENDING_END = "PENDING_END"
    }
}
