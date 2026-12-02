# Backend CI fix: `create_app(TestConfig)` + guarded `/setup`

## Root cause
`tests/test_setup_csrf.py` calls `create_app(TestConfig)` with a Flask-style config **class**.
`create_app()` did `cfg.update(config_overrides or {})`, and `dict.update(<class>)` raises
`TypeError: 'type' object is not iterable` (backend/app/__init__.py:32). Fixing that exposed a second
failure: the test also needs `/setup`, which Phase 3 had removed on purpose.

## Changes (backend only; no Android files touched)
| File | Change |
|---|---|
| `backend/app/config.py` | `load_overrides()` accepts dict / None / config class / instance / module (UPPER_CASE attributes only; other types raise `TypeError`). `resolve_env()` gets an optional `overrides` argument. New `SETUP_TOKEN` setting. |
| `backend/app/__init__.py` | `create_app()` normalises overrides through `load_overrides()`; otherwise unchanged (no `create_all`, CSRF still global). |
| `backend/app/dashboard/auth_routes.py` | New guarded `GET/POST /setup`. |
| `backend/app/dashboard/templates/setup.html` | New form with `csrf_token` hidden field. |
| `backend/tests/test_config_overrides.py`, `test_setup_security.py` | 36 new regression tests. `test_setup_csrf.py` is untouched. |
| `.env.example`, `docs/*` | `SETUP_TOKEN` documented. |

## Production safety
* A caller that sets `TESTING = True` in its overrides (and passes no `env=`) is treated as the testing
  environment, because the supplied test passes a 11-character `SECRET_KEY` and no pepper. This is only
  possible from code calling `create_app()`; it is ignored when `env=` is given or `APP_ENV`/`FLASK_ENV`
  says production (or anything unrecognised). `wsgi.py` calls `create_app()` with no arguments, so
  production keeps full secret validation.
* `/setup` was removed in Phase 3 because a public first-visitor-wins page could hand the owner's GPS
  dashboard to a stranger. It is restored with these guards: 404 when any dashboard user exists or
  `DASHBOARD_ADMIN_PASSWORD_HASH` is set; in production it also needs `SETUP_TOKEN` (16+ chars,
  constant-time compare), otherwise 404; CSRF (global, not disabled); 5 POSTs / 15 min; 12-256 character
  password; argon2 hash only; session cleared after setup. `test_no_public_setup_or_registration` still passes.
* Decision for you: if you do NOT want the mandatory production token, remove the
  `APP_ENV not in ("testing", "development")` check in `_setup_available()`. I would not.
