# LifeTrace AI — Phase 2 Complete Implementation

Personal Android GPS tracking and travel-intelligence system.

## Architecture

| Component | Tech |
|-----------|------|
| Android app | Kotlin, Jetpack Compose, Room, Hilt, WorkManager, Fused Location, Google Maps |
| Backend | Python Flask, SQLAlchemy, Flask-Migrate, Argon2, Gemini / OpenAI |
| Dashboard | Flask templates + Google Maps JS |
| CI | GitHub Actions (debug APK) |

## Quick start

### Backend
```powershell
cd backend
py -m venv .venv
.\.venv\Scripts\Activate.ps1
python -m pip install -r requirements.txt
if (-not (Test-Path .env)) { Copy-Item .env.example .env }  # then edit values
flask --app wsgi db upgrade
flask --app wsgi run --debug
```

The checked-in Alembic migration is already present, so a fresh database needs
`db upgrade`, not `db init` or `db migrate`. Run `db migrate` only after changing
models. For local HTTP development, keep `SESSION_COOKIE_SECURE=false`; enable it
when serving the dashboard over HTTPS.

### Android
1. Open `android/` in Android Studio and let it configure the Android SDK path in `local.properties`.
2. Set `MAPS_API_KEY` and `BACKEND_BASE_URL` in `android/local.properties`. For an Android emulator connecting to the backend on your development computer, use `http://10.0.2.2:5000/`; a physical device needs the computer's reachable LAN address, or use your deployed HTTPS URL.
3. Build / run on device (location permissions required).

### External values you must supply
- `FLASK_SECRET_KEY`
- `DEVICE_TOKEN_PEPPER`
- `DASHBOARD_ADMIN_PASSWORD_HASH` (or use `/setup` once)
- `GEMINI_API_KEY` / `OPENAI_API_KEY`
- `GOOGLE_MAPS_API_KEY` / `MAPS_API_KEY`
- `DATABASE_URL` (SQLite default works; MySQL if your PythonAnywhere plan supports it)
- `BACKEND_BASE_URL` on the Android side

Never commit real secrets.

## Phase status
Phase 2 – full implementation of tracking, Room storage, smart detection, sync, AI assistant, dashboard, and build configuration.
Phase 3 will focus on comprehensive testing; Phase 4 on production deployment.
