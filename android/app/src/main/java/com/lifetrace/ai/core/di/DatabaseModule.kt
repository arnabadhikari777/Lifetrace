package com.lifetrace.ai.core.di

import android.content.Context
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.lifetrace.ai.data.local.dao.GpsRecordDao
import com.lifetrace.ai.data.local.dao.RouteDao
import com.lifetrace.ai.data.local.dao.SyncStateDao
import com.lifetrace.ai.data.local.dao.TravelSessionDao
import com.lifetrace.ai.data.local.dao.VisitedPlaceDao
import com.lifetrace.ai.data.local.database.LifeTraceDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Room database provider.
 * No fallbackToDestructiveMigration — data retention is permanent.
 * Schema version is 1; future versions must add explicit Migration objects.
 */
@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    // Example future migration template (kept for reference; version 1 needs none):
    // private val MIGRATION_1_2 = object : Migration(1, 2) {
    //     override fun migrate(db: SupportSQLiteDatabase) {
    //         // ALTER TABLE ... carefully; never DROP user history tables
    //     }
    // }

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): LifeTraceDatabase =
        Room.databaseBuilder(context, LifeTraceDatabase::class.java, "lifetrace.db")
            // Explicitly do NOT use fallbackToDestructiveMigration().
            // If a migration is missing, Room will throw and the app must handle it —
            // never silently wipe GPS history.
            .build()

    @Provides fun provideGpsRecordDao(db: LifeTraceDatabase): GpsRecordDao = db.gpsRecordDao()
    @Provides fun provideVisitedPlaceDao(db: LifeTraceDatabase): VisitedPlaceDao = db.visitedPlaceDao()
    @Provides fun provideTravelSessionDao(db: LifeTraceDatabase): TravelSessionDao = db.travelSessionDao()
    @Provides fun provideSyncStateDao(db: LifeTraceDatabase): SyncStateDao = db.syncStateDao()
    @Provides fun provideRouteDao(db: LifeTraceDatabase): RouteDao = db.routeDao()
}
