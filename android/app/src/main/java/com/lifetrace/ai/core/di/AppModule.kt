package com.lifetrace.ai.core.di

import android.content.Context
import android.content.SharedPreferences
import com.lifetrace.ai.core.constants.AppConstants
import com.lifetrace.ai.location.battery.BatteryInfoProvider
import com.lifetrace.ai.security.DeviceCredentialStore
import com.lifetrace.ai.security.KeystoreManager
import com.lifetrace.ai.sync.ConnectivityMonitor
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    @Provides
    @Singleton
    fun providePrefs(@ApplicationContext context: Context): SharedPreferences =
        context.getSharedPreferences(AppConstants.PREFS_NAME, Context.MODE_PRIVATE)

    @Provides
    @Singleton
    fun provideKeystoreManager(): KeystoreManager = KeystoreManager()

    @Provides
    @Singleton
    fun provideCredentialStore(
        prefs: SharedPreferences,
        keystore: KeystoreManager
    ): DeviceCredentialStore = DeviceCredentialStore(prefs, keystore)

    @Provides
    @Singleton
    fun provideBatteryInfo(@ApplicationContext context: Context): BatteryInfoProvider =
        BatteryInfoProvider(context)

    @Provides
    @Singleton
    fun provideConnectivityMonitor(@ApplicationContext context: Context): ConnectivityMonitor =
        ConnectivityMonitor(context)
}
