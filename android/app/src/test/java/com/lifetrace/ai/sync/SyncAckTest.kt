package com.lifetrace.ai.sync

import org.junit.Assert.assertEquals
import org.junit.Test

class SyncAckTest {
    @Test
    fun partialSuccess_marksOnlyAcceptedIds() {
        val r = SyncAck.process(listOf("a", "b", "c", "d"), listOf("a", "c"), listOf("b"))
        assertEquals(listOf("a", "c"), r.confirmedIds)
        assertEquals(listOf("b"), r.failedIds)
        assertEquals(listOf("d"), r.unconfirmedIds)
    }

    @Test
    fun missingAcceptedList_confirmsNothing() {
        val r = SyncAck.process(listOf("a", "b"), null, emptyList())
        assertEquals(emptyList<String>(), r.confirmedIds)
        assertEquals(listOf("a", "b"), r.unconfirmedIds)
    }

    @Test
    fun acceptedWinsOverErrorForSameId() {
        val r = SyncAck.process(listOf("a"), listOf("a"), listOf("a"))
        assertEquals(listOf("a"), r.confirmedIds)
        assertEquals(emptyList<String>(), r.failedIds)
    }

    @Test
    fun idsNotSentAreNeverConfirmed() {
        val r = SyncAck.process(listOf("a"), listOf("a", "zzz"), emptyList())
        assertEquals(listOf("a"), r.confirmedIds)
    }
}
