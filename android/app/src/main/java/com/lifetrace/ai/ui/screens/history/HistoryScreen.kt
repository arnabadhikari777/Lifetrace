package com.lifetrace.ai.ui.screens.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import java.text.DateFormat
import java.util.Date

@Composable
fun HistoryScreen(viewModel: HistoryViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsState()
    val timeFmt = DateFormat.getTimeInstance(DateFormat.SHORT)

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("History", style = MaterialTheme.typography.headlineSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = viewModel::previousDay) { Text("◀") }
            OutlinedButton(onClick = viewModel::today) { Text(state.date.toString()) }
            OutlinedButton(onClick = viewModel::nextDay) { Text("▶") }
            OutlinedButton(onClick = viewModel::reload) { Text("↻") }
        }
        Text("${state.pointCount} GPS points recorded on this day (stored on this phone)", style = MaterialTheme.typography.bodySmall)
        if (!state.loading && state.items.isEmpty()) {
            Text("No visits or trips for this day yet. Visits need about 5 minutes in one place; trips need real movement.")
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(state.items) { item ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text(item.title, style = MaterialTheme.typography.titleSmall)
                        val end = item.endMs?.let { timeFmt.format(Date(it)) } ?: if (item.ongoing) "now" else "?"
                        Text("${timeFmt.format(Date(item.startMs))} → $end" + if (item.ongoing) " (ongoing)" else "")
                        Text(item.detail, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        Text("The route map is on the website dashboard (needs internet and a Google Maps key).", style = MaterialTheme.typography.bodySmall)
    }
}
