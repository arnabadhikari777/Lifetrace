package com.lifetrace.ai.tracking

import org.junit.Assert.assertEquals
import org.junit.Test

class PolylineEncoderTest {
    @Test
    fun matchesGoogleReferenceExample() {
        val pts = listOf(38.5 to -120.2, 40.7 to -120.95, 43.252 to -126.453)
        assertEquals("_p~iF~ps|U_ulLnnqC_mqNvxq`@", PolylineEncoder.encode(pts))
    }

    @Test
    fun emptyListEncodesToEmptyString() {
        assertEquals("", PolylineEncoder.encode(emptyList()))
    }
}
