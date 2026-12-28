package com.example.ridealert.ui.main

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ridealert.data.local.AppDatabase
import com.example.ridealert.data.local.FatigueEventEntity
import com.example.ridealert.theme.GlassBorder
import com.example.ridealert.theme.GlassSurfaceDark

@Composable
fun ActivityScreen() {
    val context = LocalContext.current
    var tripCount by remember { mutableIntStateOf(0) }
    var pendingCount by remember { mutableIntStateOf(0) }
    var recentEvents by remember { mutableStateOf<List<FatigueEventEntity>>(emptyList()) }

    LaunchedEffect(Unit) {
        val db = AppDatabase.getDatabase(context)
        tripCount = db.tripDao().getRecentTrips().size
        pendingCount = db.fatigueEventDao().countPending()
        recentEvents = db.fatigueEventDao().getRecentEvents()
    }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text(
            text = "Driver Activity",
            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
            modifier = Modifier.padding(bottom = 16.dp, top = 8.dp),
            color = MaterialTheme.colorScheme.onBackground
        )

        Card(
            modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp).border(1.dp, GlassBorder, RoundedCornerShape(16.dp)),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = GlassSurfaceDark)
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                StatItem("Recent Trips", tripCount.toString())
                StatItem("Events Recorded", recentEvents.size.toString())
                StatItem("Pending Sync", pendingCount.toString())
            }
        }

        if (recentEvents.isEmpty()) {
            Text("No fatigue events recorded yet.", color = MaterialTheme.colorScheme.secondary)
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(recentEvents, key = { it.clientEventId }) { ev ->
                    Card(
                        modifier = Modifier.fillMaxWidth().border(1.dp, GlassBorder, RoundedCornerShape(12.dp)),
                        colors = CardDefaults.cardColors(containerColor = GlassSurfaceDark)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text("${ev.fatigueLevel} • ${ev.primarySignal} (${ev.lightCondition})", fontWeight = FontWeight.Bold)
                            Text(
                                "${ev.eventTimestampIso} • ${if (ev.synced) "Synced" else "Queued"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun StatItem(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.secondary)
        Text(text = value, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
    }
}
