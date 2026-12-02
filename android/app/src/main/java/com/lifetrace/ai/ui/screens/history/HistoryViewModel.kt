package com.lifetrace.ai.ui.screens.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lifetrace.ai.data.local.dao.GpsRecordDao
import com.lifetrace.ai.data.local.dao.PlaceVisitDao
import com.lifetrace.ai.data.local.dao.TravelSessionDao
import com.lifetrace.ai.data.local.dao.VisitedPlaceDao
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

enum class TimelineKind { VISIT, TRAVEL }

data class TimelineItem(
    val kind: TimelineKind,
    val startMs: Long,
    val endMs: Long?,
    val title: String,
    val detail: String,
    val ongoing: Boolean
)

data class HistoryUiState(
    val date: LocalDate = LocalDate.now(),
    val pointCount: Long = 0,
    val items: List<TimelineItem> = emptyList(),
    val loading: Boolean = true
)

/** Day view built only from the local Room database (works fully offline). */
@HiltViewModel
class HistoryViewModel @Inject constructor(
    private val gpsDao: GpsRecordDao,
    private val visitDao: PlaceVisitDao,
    private val sessionDao: TravelSessionDao,
    private val placeDao: VisitedPlaceDao
) : ViewModel() {
    private val _state = MutableStateFlow(HistoryUiState())
    val state: StateFlow<HistoryUiState> = _state.asStateFlow()

    init { load(LocalDate.now()) }

    fun previousDay() = load(_state.value.date.minusDays(1))
    fun nextDay() { if (_state.value.date < LocalDate.now()) load(_state.value.date.plusDays(1)) }
    fun today() = load(LocalDate.now())
    fun reload() = load(_state.value.date)

    private fun load(date: LocalDate) {
        _state.update { it.copy(date = date, loading = true) }
        viewModelScope.launch {
            val zone = ZoneId.systemDefault()
            val start = date.atStartOfDay(zone).toInstant().toEpochMilli()
            val end = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1

            val names = placeDao.getAll().associate { it.placeId to it.name }
            val visits = visitDao.getOverlapping(start, end).map { v ->
                val endMs = v.departureTime
                TimelineItem(
                    TimelineKind.VISIT, v.arrivalTime, endMs,
                    "Stayed at ${names[v.placeId] ?: "a place"}",
                    "%.5f, %.5f · %s".format(v.latitude, v.longitude, formatDuration(v.durationSeconds)),
                    ongoing = !v.isComplete
                )
            }
            val trips = sessionDao.getOverlapping(start, end).map { s ->
                TimelineItem(
                    TimelineKind.TRAVEL, s.startTime, s.endTime,
                    when (s.movementType) {
                        "walking" -> "Walked"
                        "vehicle" -> "Travelled by vehicle"
                        "mixed" -> "Travelled (walking + vehicle)"
                        else -> "Moved (type unknown)"
                    },
                    "${formatDistance(s.distanceMeters)} · ${formatDuration(s.durationSeconds ?: 0)} · ${s.pointCount} points",
                    ongoing = !s.isComplete
                )
            }
            _state.update {
                it.copy(
                    pointCount = gpsDao.countBetween(start, end),
                    items = (visits + trips).sortedBy { i -> i.startMs },
                    loading = false
                )
            }
        }
    }

    companion object {
        fun formatDuration(sec: Long): String {
            val h = sec / 3600; val m = (sec % 3600) / 60
            return if (h > 0) "${h}h ${m}m" else if (m > 0) "${m}m" else "${sec}s"
        }
        fun formatDistance(m: Double?): String = when {
            m == null -> "distance unknown"
            m >= 1000 -> "%.1f km".format(m / 1000)
            else -> "%.0f m".format(m)
        }
    }
}
