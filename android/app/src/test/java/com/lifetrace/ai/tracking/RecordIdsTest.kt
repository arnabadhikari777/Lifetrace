package com.lifetrace.ai.tracking

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RecordIdsTest {
    private val fix = RawFix(22.5726, 88.3639, 1_700_000_000_000, provider = "fused")

    @Test fun sameFix_sameId() {
        assertEquals(RecordIds.forFix("dev", fix), RecordIds.forFix("dev", fix.copy()))
    }

    @Test fun differentTime_differentId() {
        assertTrue(RecordIds.forFix("dev", fix) != RecordIds.forFix("dev", fix.copy(timeMs = fix.timeMs + 1)))
    }

    @Test fun differentDevice_differentId() {
        assertTrue(RecordIds.forFix("a", fix) != RecordIds.forFix("b", fix))
    }

    @Test fun accuracyChangeDoesNotChangeId_soRedeliveryIsADuplicate() {
        assertEquals(RecordIds.forFix("dev", fix), RecordIds.forFix("dev", fix.copy(accuracy = 5f, speed = 1f)))
    }
}
