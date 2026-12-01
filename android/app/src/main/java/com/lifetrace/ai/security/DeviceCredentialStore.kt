package com.lifetrace.ai.security

import android.content.SharedPreferences
import com.lifetrace.ai.core.constants.AppConstants
import java.util.UUID

class DeviceCredentialStore(
    private val prefs: SharedPreferences,
    private val keystore: KeystoreManager
) {
    fun getOrCreateDeviceId(): String {
        val existing = prefs.getString(AppConstants.KEY_DEVICE_ID, null)
        if (!existing.isNullOrBlank()) return existing
        val id = UUID.randomUUID().toString()
        prefs.edit().putString(AppConstants.KEY_DEVICE_ID, id).apply()
        return id
    }

    fun saveToken(token: String) {
        val encrypted = keystore.encrypt(token)
        prefs.edit().putString("device_token_enc", encrypted).apply()
    }

    fun getToken(): String? {
        val enc = prefs.getString("device_token_enc", null) ?: return null
        return keystore.decrypt(enc)
    }

    fun clearToken() {
        prefs.edit().remove("device_token_enc").apply()
    }

    fun isTrackingEnabled(): Boolean =
        prefs.getBoolean(AppConstants.KEY_TRACKING_ENABLED, false)

    fun setTrackingEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(AppConstants.KEY_TRACKING_ENABLED, enabled).apply()
    }

    fun isOnboardingDone(): Boolean =
        prefs.getBoolean(AppConstants.KEY_ONBOARDING_DONE, false)

    fun setOnboardingDone(done: Boolean) {
        prefs.edit().putBoolean(AppConstants.KEY_ONBOARDING_DONE, done).apply()
    }
}
