package com.lifetrace.ai.ui.screens.settings

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel

@Composable
fun SettingsScreen(viewModel: SettingsViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsState()
    var code by remember { mutableStateOf("") }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("Settings", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(16.dp))

        Text("Device ID: ${state.deviceId}")
        Text("Paired: ${if (state.hasToken) "Yes" else "No"}")

        Spacer(Modifier.height(16.dp))
        OutlinedTextField(
            value = code,
            onValueChange = { code = it },
            label = { Text("Pairing code") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = { viewModel.pair(code.trim()) },
            enabled = code.isNotBlank() && !state.pairing
        ) {
            Text(if (state.pairing) "Pairing…" else "Pair device")
        }
        if (state.message != null) {
            Spacer(Modifier.height(8.dp))
            Text(state.message!!)
        }

        Spacer(Modifier.height(24.dp))
        Button(onClick = { viewModel.exportData() }) {
            Text("Export data (JSON)")
        }
        if (state.exportPath != null) {
            Text("Exported to: ${state.exportPath}")
        }
        val shareUri = state.exportShareUri
        val context = androidx.compose.ui.platform.LocalContext.current
        if (shareUri != null) {
            LaunchedEffect(shareUri) {
                val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                    type = "application/json"
                    putExtra(android.content.Intent.EXTRA_STREAM, shareUri)
                    addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(android.content.Intent.createChooser(send, "Share export").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                viewModel.clearShare()
            }
        }
    }
}
