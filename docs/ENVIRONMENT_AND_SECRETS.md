# Environment variables & secrets checklist

Never commit real values. `.env` is git-ignored. No secret has a default in the code.

## Backend (`backend/.env` or PythonAnywhere env)
| Variable | Required | Notes |
|---|---|---|
| `APP_ENV` | no (default `production`) | `production` is strict. `development` generates random per-run secrets. |
| `FLASK_SECRET_KEY` | **yes** | ≥32 chars, not a placeholder (`change-me`, …). Signs login cookies. |
| `DEVICE_TOKEN_PEPPER` | **yes** | ≥32 chars, different from the above. Phone tokens are stored only as HMAC hashes with this pepper. **Changing it invalidates all paired phones** (re-pair). |
| `DATABASE_URL` | no | default `sqlite:///lifetrace.db` (in `backend/instance/`). Recommended: absolute path outside the code. |
| `DASHBOARD_ADMIN_USERNAME` | no | default `admin` |
| `DASHBOARD_ADMIN_PASSWORD_HASH` | no | argon2 hash (`flask --app wsgi hash-password`). If set, it is the source of truth for that user. Otherwise use `flask create-admin`. |
| `SETUP_TOKEN` | no | Enables the one-time `/setup` page in production (16+ chars; entered on the form). Without it `/setup` answers 404 in production. The page also 404s once any owner exists or when `DASHBOARD_ADMIN_PASSWORD_HASH` is set. Remove the token after setup. |
| `DASHBOARD_TIMEZONE` | no | IANA name; decides where a "day" begins on the dashboard. |
| `SESSION_COOKIE_SECURE` | no (default true) | keep true on https. |
| `GOOGLE_MAPS_API_KEY` | no | map only; restrict by referrer. |
| `GEMINI_API_KEY`, `OPENAI_API_KEY` | no | AI assistant only. |
| `LIVE_LOCATION_STALE_SECONDS` (300), `DEVICE_OFFLINE_SECONDS` (3600) | no | online / stale / offline thresholds. |
| `MAX_GPS_BATCH_SIZE` (500), `MAX_MAP_POINTS` (3000) | no | |
| `TRUSTED_PROXY_COUNT` (1 in production) | no | for real client IPs behind PythonAnywhere's proxy. |
| `LIFETRACE_ENV_FILE` | no | path of the `.env` to load (used by the PythonAnywhere WSGI file). |

## Android build (GitHub **Actions secrets** or `android/local.properties`)
| Name | Required | Notes |
|---|---|---|
| `BACKEND_BASE_URL` | for sync | e.g. `https://YOURUSERNAME.pythonanywhere.com` |
| `MAPS_API_KEY` | no | the app itself does not need it for tracking |

GitHub: repo → Settings → Secrets and variables → Actions → *New repository secret*.
The debug APK builds even if both are empty (the app then cannot sync until built with a URL).
No signing secrets are used for the debug APK.

## Generate a secret
`python -c "import secrets; print(secrets.token_hex(32))"`
