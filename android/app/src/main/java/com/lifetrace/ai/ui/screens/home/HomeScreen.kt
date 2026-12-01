package com.lifetrace.ai.ui.screens.home

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.lifetrace.ai.ui.screens.home.HomeViewModel

@Composable
fun HomeScreen(viewModel: HomeViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsState()
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("LifeTrace AI", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(16.dp))
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text("Tracking: ${if (state.trackingEnabled) "Active" else "Stopped"}")
                Text("GPS records: ${state.recordCount}")
                Text("Pending sync: ${state.pendingSync}")
                Text("Places: ${state.placeCount}")
                Spacer(Modifier.height(12.dp))
                Button(onClick = { viewModel.toggleTracking() }) {
                    Text(if (state.trackingEnabled) "Stop Tracking" else "Start Tracking")
                }
            }
        }
        if (state.message != null) {
            Spacer(Modifier.height(8.dp))
            Text(state.message!!, color = MaterialTheme.colorScheme.error)
        }
    }
}
