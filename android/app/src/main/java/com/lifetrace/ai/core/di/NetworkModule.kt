package com.lifetrace.ai.core.di

import com.lifetrace.ai.BuildConfig
import com.lifetrace.ai.core.util.BackendUrl
import com.lifetrace.ai.data.remote.api.LifeTraceApiService
import com.lifetrace.ai.security.DeviceCredentialStore
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {
    @Provides
    @Singleton
    fun provideOkHttp(credentialStore: DeviceCredentialStore): OkHttpClient {
        val authInterceptor = Interceptor { chain ->
            val token = credentialStore.getToken()
            val req = if (!token.isNullOrBlank()) {
                chain.request().newBuilder()
                    .header("X-Device-Token", token)
                    .build()
            } else chain.request()
            chain.proceed(req)
        }
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
        }
        return OkHttpClient.Builder()
            .addInterceptor(authInterceptor)
            .addInterceptor(logging)
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .build()
    }

    @Provides
    @Singleton
    fun provideRetrofit(client: OkHttpClient): Retrofit =
        Retrofit.Builder()
            .baseUrl(BackendUrl.normalize(BuildConfig.BACKEND_BASE_URL))
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()

    @Provides
    @Singleton
    fun provideApi(retrofit: Retrofit): LifeTraceApiService =
        retrofit.create(LifeTraceApiService::class.java)
}
