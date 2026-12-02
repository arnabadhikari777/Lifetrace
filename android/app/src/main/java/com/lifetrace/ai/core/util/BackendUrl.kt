package com.lifetrace.ai.core.util

object BackendUrl {
    /**
     * BACKEND_BASE_URL may be given as "https://you.pythonanywhere.com" or with "/api/v1";
     * Retrofit needs a trailing slash and our endpoints are relative to /api/v1/.
     */
    fun normalize(raw: String): String {
        var u = raw.trim().trimEnd('/')
        if (!u.endsWith("/api/v1")) u += "/api/v1"
        return "$u/"
    }
}
