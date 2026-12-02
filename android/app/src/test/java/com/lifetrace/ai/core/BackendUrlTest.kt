package com.lifetrace.ai.core

import com.lifetrace.ai.core.util.BackendUrl
import org.junit.Assert.assertEquals
import org.junit.Test

class BackendUrlTest {
    @Test fun addsApiPathAndSlash() = assertEquals("https://a.example/api/v1/", BackendUrl.normalize("https://a.example"))
    @Test fun keepsExistingApiPath() = assertEquals("https://a.example/api/v1/", BackendUrl.normalize("https://a.example/api/v1/"))
    @Test fun trimsWhitespaceAndExtraSlashes() = assertEquals("https://a.example/api/v1/", BackendUrl.normalize("  https://a.example// "))
}
