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
```bash
cd backend
python -m venv .venv && source .venv/bin/activate
pip install -r requirements.txt
cp .env.example .env   # fill secrets
flask --app wsgi db init && flask --app wsgi db migrate -m "init" && flask --app wsgi db upgrade
# or simply rely on create_all for SQLite
python -c "from app import create_app; create_app().run(debug=True)"
```

### Android
1. Open `android/` in Android Studio.
2. Copy `local.properties.example` → `local.properties` and set `MAPS_API_KEY` and `BACKEND_BASE_URL`.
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
