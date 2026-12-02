package com.lifetrace.ai.core.util

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

object TimeUtils {
    /** Always UTC, always millisecond precision ("2026-12-02T10:15:30.123Z"). */
    fun epochMillisToIso(ms: Long): String = Instant.ofEpochMilli(ms).toString()

    fun isoToEpochMillis(iso: String): Long? = try {
        Instant.parse(iso).toEpochMilli()
    } catch (_: Exception) {
        null
    }

    fun formatLocal(ms: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        val fmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(zone)
        return fmt.format(Instant.ofEpochMilli(ms))
    }
}
