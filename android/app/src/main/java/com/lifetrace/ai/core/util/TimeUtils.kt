package com.lifetrace.ai.core.util

import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

object TimeUtils {
    private val isoFmt = DateTimeFormatter.ISO_INSTANT

    fun epochMillisToIso(ms: Long): String =
        isoFmt.format(Instant.ofEpochMilli(ms).atOffset(ZoneOffset.UTC))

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
