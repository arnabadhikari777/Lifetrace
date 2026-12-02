# LifeTrace AI

A **personal** Android location tracker with a private website dashboard.
The phone records your location history **on the phone itself** (works with no internet) and
backs it up to your own PythonAnywhere website whenever a connection is available.
Not a public product: one owner, one password, no registration.

```
GPS (Fused Location) → Foreground service → Room database (source of truth)
      → movement / visit / trip detection → Sync (live push + WorkManager batches)
      → Flask API (device token) → Database → Private dashboard → Google Map
```

| Part | Tech |
|------|------|
| Android app | Kotlin, Jetpack Compose, Room, Hilt, WorkManager, Fused Location |
| Backend | Flask, SQLAlchemy, Flask-Migrate (SQLite by default), Argon2 |
| Dashboard | Flask templates + Google Maps JavaScript API (map is optional) |
| CI | GitHub Actions: JVM unit tests, backend tests, debug APK artifact |

## What works where (read this once)

| | No internet | Internet |
|---|---|---|
| Record GPS points, visits, trips | ✅ always | ✅ |
| See today's visits/trips in the app | ✅ | ✅ |
| Export everything as JSON | ✅ | ✅ |
| Upload to your website | ⏳ waits on the phone | ✅ automatic |
| Website dashboard & map | n/a | ✅ shows **only what was already uploaded** |

* **Phone offline:** tracking continues; records wait in the phone database and upload later.
* **Phone switched off / battery dead / lost:** nothing new is recorded and the website cannot ask the phone for anything. The website shows the **last location the phone managed to upload**, labelled "Last known synchronized location", with its time.
* **After a reboot:** the app *tries* to restart tracking, but Android (and some phone makers) may refuse. If so the app shows "Tracking paused – tap to resume". Tracking after a reboot is **not guaranteed**.

## Quick start

1. **Backend** → [docs/PYTHONANYWHERE_DEPLOYMENT.md](docs/PYTHONANYWHERE_DEPLOYMENT.md)
2. **Secrets checklist** → [docs/ENVIRONMENT_AND_SECRETS.md](docs/ENVIRONMENT_AND_SECRETS.md)
3. **Build the APK on GitHub (no Android Studio needed)** → [docs/ANDROID_BUILD_AND_INSTALL.md](docs/ANDROID_BUILD_AND_INSTALL.md), [docs/GITHUB_ACTIONS.md](docs/GITHUB_ACTIONS.md)
4. **Install + permissions** → same Android guide
5. **Pair the phone** (dashboard → "Generate pairing code" → app → Settings → Pairing code)
6. **Check it works** → [docs/OFFLINE_TRACKING_TEST_GUIDE.md](docs/OFFLINE_TRACKING_TEST_GUIDE.md)

More: [dashboard guide](docs/DASHBOARD_GUIDE.md) · [database migrations](docs/DATABASE_MIGRATIONS.md) ·
[sync troubleshooting](docs/SYNC_TROUBLESHOOTING.md) · [architecture & limits](docs/ARCHITECTURE.md)

## Local development

```bash
# backend
cd backend
python -m venv .venv && source .venv/bin/activate
pip install -r requirements.txt pytest
export APP_ENV=development            # random per-run secrets; production mode is the default
flask --app wsgi db upgrade           # schema comes from migrations (never create_all)
flask --app wsgi create-admin         # prompts for the dashboard password
SESSION_COOKIE_SECURE=false flask --app wsgi run
python -m pytest -q                   # backend tests

# android: open android/ in Android Studio, or
cd android && ./gradlew testDebugUnitTest assembleDebug
```

## History
`PHASE2_BUGFIX_REPORT.md`, `PHASE2_IMPLEMENTATION_REPORT_BN.md` – earlier phases (kept).
`PHASE3_CHANGE_REPORT_BN.md` – this phase: what changed, what was verified, what was **not**.
