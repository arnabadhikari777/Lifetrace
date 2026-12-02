package com.lifetrace.ai.data.local.database

import androidx.room.Database
import androidx.room.RoomDatabase
import com.lifetrace.ai.data.local.dao.GpsRecordDao
import com.lifetrace.ai.data.local.dao.PlaceVisitDao
import com.lifetrace.ai.data.local.dao.RouteDao
import com.lifetrace.ai.data.local.dao.SyncStateDao
import com.lifetrace.ai.data.local.dao.TravelSessionDao
import com.lifetrace.ai.data.local.dao.VisitedPlaceDao
import com.lifetrace.ai.data.local.entity.GpsRecordEntity
import com.lifetrace.ai.data.local.entity.PlaceVisitEntity
import com.lifetrace.ai.data.local.entity.RouteEntity
import com.lifetrace.ai.data.local.entity.SyncStateEntity
import com.lifetrace.ai.data.local.entity.TravelSessionEntity
import com.lifetrace.ai.data.local.entity.VisitedPlaceEntity

@Database(
    entities = [
        GpsRecordEntity::class,
        VisitedPlaceEntity::class,
        TravelSessionEntity::class,
        SyncStateEntity::class,
        RouteEntity::class,
        PlaceVisitEntity::class
    ],
    version = 2,
    exportSchema = true
)
abstract class LifeTraceDatabase : RoomDatabase() {
    abstract fun gpsRecordDao(): GpsRecordDao
    abstract fun visitedPlaceDao(): VisitedPlaceDao
    abstract fun placeVisitDao(): PlaceVisitDao
    abstract fun travelSessionDao(): TravelSessionDao
    abstract fun syncStateDao(): SyncStateDao
    abstract fun routeDao(): RouteDao
}
