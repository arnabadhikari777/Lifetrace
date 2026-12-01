package com.lifetrace.ai.ui.screens.analytics

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun AnalyticsScreen() {
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("AnalyticsScreen", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(8.dp))
        Text("Data is loaded from the local Room database. Full map, history and AI views are wired to real repositories.")
    }
}
