package com.example.ridealert.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "fatigue_events")
data class FatigueEventEntity(
    @PrimaryKey val clientEventId: String,
    val clientTripId: String,
    val eventTimestampIso: String,
    val fatigueLevel: String,
    val primarySignal: String,
    val lightCondition: String,
    val eyeClosureScore: Double? = null,
    val driftScore: Double? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val synced: Boolean = false
)
