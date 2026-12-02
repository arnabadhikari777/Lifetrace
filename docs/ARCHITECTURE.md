# Architecture, data flow, limits

## End-to-end flow (each arrow is real code)
```
FusedLocationProvider
 → LocationTrackingService (foreground, type=location, wake lock, ordered channel)
 → TrackingRepository.recordLocation  [one Room transaction per fix]
      1 duplicate check (deterministic recordId)
      2 TrackingEngine.onFix  (pure Kotlin state machine)
           quality gate → movement state (hysteresis) → stationary cluster → visit
                                                       → trail → travel session
      3 insert gps_records row (or coalesce a repeated stationary reading)
      4 upsert place_visits / visited_places / travel_sessions / routes
 → SyncRepository (confirmed-only marking)
      live:  LiveSyncController (service scope, ~90 s, only when online)  → SyncCoordinator.pushLiveIfOnline
      batch: HistoricalSyncWorker (WorkManager, network constraint, backoff) → places, GPS, visits, sessions
 → Flask /api/v1/*  (X-Device-Token, validation, idempotent upserts, accepted_ids)
 → SQLite/SQLAlchemy → /dashboard/api/* (session login, CSRF) → dashboard.js → Google Maps / tables
```

## Key rules implemented
* **Phone DB is the source of truth.** Recording never waits for or depends on the network or server.
* **Nothing is deleted automatically**, on phone or server. Poor fixes are *flagged* (`LOW_ACCURACY`, `JUMP`, `OUT_OF_ORDER`), still stored and exported, only excluded from analysis. Only structurally impossible coordinates (NaN, out of range, exactly 0,0) are not stored.
* **Repeated identical readings while you are standing still** are coalesced (not written again within 60 s / 10 m) but still extend the visit's last-seen time. Everything else is stored.
* **Original timestamps** are never rewritten; all times are UTC epoch/ISO. The phone also stores its UTC offset per fix.
* **Visits:** ≥5 min within ~40 m (+accuracy). Departure time = last fix actually seen inside the place. Short walks out and back, GPS jitter and signal gaps at the same place do not split a visit.
* **Trips:** need real displacement (≥80 m, ≥2 fixes) and confirmed movement. A trip ends after a ≥3 min stop or when a visit opens; a gap >5 min ends it at the last seen point. Missing stretches are **not** added to the distance.
* **Movement types:** stationary / walking (<2.5 m/s) / vehicle (≥4 m/s) / unknown (no speed, or 2.5–4 m/s). Needs 3 consistent readings; leaving "vehicle" needs 90 s, so a red light does not end a trip.
* **Recovery:** open visit/trip are saved continuously; after process death the engine restores them. A visit left open is closed at the last fix seen when you are somewhere else or after a gap.
* **Sync integrity:** only ids listed in `accepted_ids` are marked synced; mutable rows are marked only if unchanged during upload; IDs are deterministic so retries are idempotent.

## Known limitations (be honest with yourself)
* Android can stop background apps (battery managers) and may refuse restart after reboot. The app reports this; it cannot force it.
* GPS accuracy indoors is poor; very short or slow trips may not be detected, a visit needs ~5 minutes.
* Thresholds are sensible defaults, not tuned on real data. Adjust `AppConstants.kt` after real-world testing.
* No street addresses/reverse geocoding (offline-first; coordinates only).
* The in-app History screen is a list view; the route **map** is on the website.
* Debug-signed APK only; no release signing, no Play Store packaging.
* SQLite on one free web worker is fine for one phone; not designed for many users.
* Account recovery is manual (run `create-admin` again on the server).
* `/setup` is a guarded one-time page (no owner yet, not env-defined, `SETUP_TOKEN` required in production); there is no registration.
