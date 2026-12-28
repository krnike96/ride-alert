package com.example.ridealert.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudQueue
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ridealert.data.local.AppDatabase
import com.example.ridealert.data.local.FatigueEventEntity
import com.example.ridealert.data.local.TripEntity
import com.example.ridealert.theme.RideAlertMonoStyle
import com.example.ridealert.theme.RideAlertSpacing
import com.example.ridealert.ui.components.EmptyStateView
import com.example.ridealert.ui.components.SectionCard
import com.example.ridealert.ui.components.StatusPill
import com.example.ridealert.ui.components.StatusTone
import com.example.ridealert.ui.components.SyncBadge
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

private fun parseIsoMillis(iso: String?): Long? {
    if (iso.isNullOrBlank()) return null
    val patterns = listOf(
        "yyyy-MM-dd'T'HH:mm:ss.SSSX",
        "yyyy-MM-dd'T'HH:mm:ssX",
        "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
        "yyyy-MM-dd'T'HH:mm:ss'Z'"
    )
    for (pattern in patterns) {
        try {
            val parser = SimpleDateFormat(pattern, Locale.US)
            parser.timeZone = TimeZone.getTimeZone("UTC")
            val parsed = parser.parse(iso)
            if (parsed != null) return parsed.time
        } catch (_: Exception) {
            // Try next pattern
        }
    }
    return null
}

private fun formatIsoTimestamp(iso: String?): String {
    if (iso.isNullOrBlank()) return "In progress"
    val millis = parseIsoMillis(iso) ?: return iso
    val formatter = SimpleDateFormat("MMM d, HH:mm", Locale.getDefault())
    formatter.timeZone = TimeZone.getDefault()
    return formatter.format(millis)
}

private fun formatTripDuration(startIso: String, endIso: String?): String {
    if (endIso.isNullOrBlank()) return "Active"
    val startMs = parseIsoMillis(startIso) ?: return "Unavailable"
    val endMs = parseIsoMillis(endIso) ?: return "Unavailable"
    val mins = ((endMs - startMs) / 60_000L).coerceAtLeast(0L)
    return if (mins < 60L) "$mins min" else "${mins / 60L}h ${mins % 60L}m"
}

@Composable
fun ActivityScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selectedTab by remember { mutableIntStateOf(0) }
    var trips by remember { mutableStateOf<List<TripEntity>>(emptyList()) }
    var recentEvents by remember { mutableStateOf<List<FatigueEventEntity>>(emptyList()) }
    var pendingCount by remember { mutableIntStateOf(0) }

    fun loadLocalHistory() {
        scope.launch {
            val db = AppDatabase.getDatabase(context)
            trips = db.tripDao().getRecentTrips()
            recentEvents = db.fatigueEventDao().getRecentEvents()
            pendingCount = db.fatigueEventDao().countPending()
        }
    }

    LaunchedEffect(Unit) {
        loadLocalHistory()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = RideAlertSpacing.lg,
                    end = RideAlertSpacing.lg,
                    top = RideAlertSpacing.lg,
                    bottom = RideAlertSpacing.md
                ),
            verticalArrangement = Arrangement.spacedBy(RideAlertSpacing.md)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Activity",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Local trips and safety events stored on this device",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = { loadLocalHistory() }) {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = "Refresh local activity",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(RideAlertSpacing.sm)
            ) {
                SummaryChip(label = "Trips", value = trips.size.toString(), modifier = Modifier.weight(1f))
                SummaryChip(label = "Events", value = recentEvents.size.toString(), modifier = Modifier.weight(1f))
                SummaryChip(label = "Pending", value = pendingCount.toString(), modifier = Modifier.weight(1f))
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                SyncBadge(pendingCount = pendingCount)
            }
        }

        SecondaryTabRow(
            selectedTabIndex = selectedTab,
            containerColor = MaterialTheme.colorScheme.background
        ) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("Trips (${trips.size})") }
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("Safety Events (${recentEvents.size})") }
            )
        }

        if (selectedTab == 0) {
            if (trips.isEmpty()) {
                EmptyStateView(
                    title = "No trips yet",
                    message = "Start monitoring from the Drive tab to record your first trip.",
                    icon = Icons.Outlined.DirectionsCar
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(RideAlertSpacing.lg),
                    verticalArrangement = Arrangement.spacedBy(RideAlertSpacing.md)
                ) {
                    items(trips, key = { it.clientTripId }) { trip ->
                        TripHistoryCard(trip = trip)
                    }
                }
            }
        } else {
            if (recentEvents.isEmpty()) {
                EmptyStateView(
                    title = "No safety events",
                    message = "No warning or critical fatigue events are stored on this device.",
                    icon = Icons.Outlined.WarningAmber
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(RideAlertSpacing.lg),
                    verticalArrangement = Arrangement.spacedBy(RideAlertSpacing.md)
                ) {
                    items(recentEvents, key = { it.clientEventId }) { ev ->
                        EventHistoryCard(event = ev)
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryChip(label: String, value: String, modifier: Modifier = Modifier) {
    SectionCard(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = RideAlertSpacing.md, vertical = RideAlertSpacing.md)
    ) {
        Text(
            text = label.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.copy(fontFamily = RideAlertMonoStyle.fontFamily),
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun TripHistoryCard(trip: TripEntity) {
    val isSynced = trip.syncStatus == TripEntity.SYNC_SYNCED
    SectionCard(contentPadding = PaddingValues(RideAlertSpacing.lg)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            StatusPill(
                text = if (trip.status == TripEntity.STATUS_ACTIVE) "Active" else "Completed",
                tone = if (trip.status == TripEntity.STATUS_ACTIVE) StatusTone.AMBER else StatusTone.NEUTRAL
            )
            StatusPill(
                text = if (isSynced) "Synced" else "Sync pending",
                tone = if (isSynced) StatusTone.HEALTHY else StatusTone.AMBER,
                icon = if (isSynced) Icons.Outlined.CloudDone else Icons.Outlined.CloudQueue
            )
        }
        Spacer(modifier = Modifier.height(RideAlertSpacing.sm))
        Text(
            text = formatIsoTimestamp(trip.startTimestampIso),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(2.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (trip.endTimestampIso != null) "Ended ${formatIsoTimestamp(trip.endTimestampIso)}" else "Trip currently active",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = formatTripDuration(trip.startTimestampIso, trip.endTimestampIso),
                style = RideAlertMonoStyle,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun EventHistoryCard(event: FatigueEventEntity) {
    val tone = when (event.fatigueLevel) {
        "CRITICAL" -> StatusTone.CRITICAL
        "WARNING" -> StatusTone.AMBER
        else -> StatusTone.HEALTHY
    }
    SectionCard(contentPadding = PaddingValues(RideAlertSpacing.lg)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            StatusPill(
                text = event.fatigueLevel.lowercase().replaceFirstChar { it.uppercase() },
                tone = tone
            )
            StatusPill(
                text = if (event.synced) "Synced" else "Queued",
                tone = if (event.synced) StatusTone.HEALTHY else StatusTone.AMBER,
                icon = if (event.synced) Icons.Outlined.CloudDone else Icons.Outlined.CloudQueue
            )
        }
        Spacer(modifier = Modifier.height(RideAlertSpacing.sm))
        Text(
            text = "${event.primarySignal} signal (${event.lightCondition.lowercase()} light)",
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = formatIsoTimestamp(event.eventTimestampIso),
            style = RideAlertMonoStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
