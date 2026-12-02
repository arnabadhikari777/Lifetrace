package com.lifetrace.ai.data

import android.content.Context
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.lifetrace.ai.data.local.database.LifeTraceDatabase
import com.lifetrace.ai.data.repository.TrackingRepository
import com.lifetrace.ai.security.DeviceCredentialStore
import com.lifetrace.ai.security.KeystoreManager
import com.lifetrace.ai.tracking.RawFix

object TestSupport {
    val context: Context get() = InstrumentationRegistry.getInstrumentation().targetContext

    fun inMemoryDb(): LifeTraceDatabase =
        Room.inMemoryDatabaseBuilder(context, LifeTraceDatabase::class.java).allowMainThreadQueries().build()

    fun credentials(paired: Boolean = false): DeviceCredentialStore {
        val prefs = context.getSharedPreferences("test_prefs_${System.nanoTime()}", Context.MODE_PRIVATE)
        return DeviceCredentialStore(prefs, KeystoreManager()).also { if (paired) it.saveToken("test-token") }
    }

    fun trackingRepo(db: LifeTraceDatabase, creds: DeviceCredentialStore) = TrackingRepository(
        db, db.gpsRecordDao(), db.visitedPlaceDao(), db.placeVisitDao(), db.travelSessionDao(), db.routeDao(), creds
    )

    const val T0 = 1_700_000_000_000L
    fun fix(tSec: Long, dNorthM: Double = 0.0, speed: Float? = 0f, acc: Float = 8f) = RawFix(
        latitude = 22.5726 + dNorthM / 111_000.0, longitude = 88.3639,
        timeMs = T0 + tSec * 1000, accuracy = acc, speed = speed, provider = "fused"
    )
}
