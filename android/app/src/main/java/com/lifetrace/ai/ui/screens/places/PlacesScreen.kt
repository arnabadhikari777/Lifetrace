package com.lifetrace.ai.ui.screens.places

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import com.lifetrace.ai.data.local.dao.VisitedPlaceDao
import com.lifetrace.ai.ui.screens.history.HistoryViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import java.text.DateFormat
import java.util.Date
import javax.inject.Inject

@HiltViewModel
class PlacesViewModel @Inject constructor(dao: VisitedPlaceDao) : ViewModel() {
    val places = dao.observeAll()
}

@Composable
fun PlacesScreen(viewModel: PlacesViewModel = hiltViewModel()) {
    val places by viewModel.places.collectAsState(initial = emptyList())
    val fmt = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Places", style = MaterialTheme.typography.headlineSmall)
        Text("Places are detected offline from stays of about 5 minutes. They show coordinates only: no street names are invented.",
            style = MaterialTheme.typography.bodySmall)
        if (places.isEmpty()) Text("No places yet.")
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(places) { p ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text(p.name, style = MaterialTheme.typography.titleSmall)
                        Text("%.5f, %.5f".format(p.latitude, p.longitude), style = MaterialTheme.typography.bodySmall)
                        Text("${p.visitCount} visits · total ${HistoryViewModel.formatDuration(p.totalDurationSeconds)}")
                        p.lastVisitAt?.let { Text("Last visit: ${fmt.format(Date(it))}", style = MaterialTheme.typography.bodySmall) }
                    }
                }
            }
        }
    }
}
