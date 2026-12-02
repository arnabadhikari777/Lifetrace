# Deploy the backend on PythonAnywhere (free "Beginner" account)

Everything here works on the **free** plan: SQLite, one web app, no always-on tasks, no Redis/Celery,
no paid add-ons. Sync is just normal HTTPS requests from the phone.

> Free-plan facts to keep in mind: the web app must be re-confirmed ("Run until …" button on the
> Web tab) about every 3 months; outgoing internet from the server is limited to an allow-list (not
> needed for sync; only the optional AI assistant calls out); disk space is limited (512 MB) –
> GPS rows are small but check the Files tab occasionally.

## 1. Get the code onto PythonAnywhere
* Easiest: **Files** tab → upload the project ZIP → open a **Bash console** → `unzip lifetrace-ai.zip`.
* Or `git clone https://github.com/YOU/lifetrace-ai.git` in a Bash console.

You need the folder that contains `wsgi.py` and `app/`; below it is `~/lifetrace-ai/backend`.

## 2. Virtualenv + dependencies (Bash console)
```bash
cd ~/lifetrace-ai/backend
python3 -m venv ~/.virtualenvs/lifetrace            # use a Python version your account offers (3.10+)
source ~/.virtualenvs/lifetrace/bin/activate
pip install -r requirements.txt
```

## 3. Create the secrets file
```bash
mkdir -p ~/lifetrace-data                            # database lives OUTSIDE the code folder
cp .env.example .env
python -c "import secrets; print(secrets.token_hex(32))"   # run twice: one value per secret
nano .env
```
Fill at least (see [ENVIRONMENT_AND_SECRETS.md](ENVIRONMENT_AND_SECRETS.md)):
```
FLASK_SECRET_KEY=<64 hex chars>
DEVICE_TOKEN_PEPPER=<a different 64 hex chars>
DATABASE_URL=sqlite:////home/YOURUSERNAME/lifetrace-data/lifetrace.db
DASHBOARD_TIMEZONE=Asia/Kolkata
GOOGLE_MAPS_API_KEY=<optional>
```
The app **refuses to start** (error log shows why) if a secret is empty, `change-me`, shorter than 32 characters, or the two secrets are identical. This is intentional.

## 4. Create the database (migrations, not create_all)
```bash
cd ~/lifetrace-ai/backend
source ~/.virtualenvs/lifetrace/bin/activate
export LIFETRACE_ENV_FILE=$PWD/.env
flask --app wsgi db upgrade
flask --app wsgi create-admin --username admin      # asks for the dashboard password (12+ chars)
```
Running `db upgrade` again is always safe.

## 5. Create the web app
* **Web** tab → **Add a new web app** → *Manual configuration* → same Python version as the virtualenv.
* **Virtualenv:** `/home/YOURUSERNAME/.virtualenvs/lifetrace`
* **WSGI configuration file:** click it, delete everything, paste the contents of
  `backend/deploy/pythonanywhere_wsgi.py`, and replace `YOURUSERNAME` in the two paths.
* **Static files:** URL `/static/` → directory `/home/YOURUSERNAME/lifetrace-ai/backend/app/dashboard/static`
* Press **Reload**.

Open `https://YOURUSERNAME.pythonanywhere.com/login`. If you see an error page, read the **error log** link on the Web tab (a missing secret is reported there).

## 6. Google Maps key (optional)
Create a *Maps JavaScript API* key in Google Cloud, restrict it by **HTTP referrer**
`https://YOURUSERNAME.pythonanywhere.com/*`, put it in `.env` as `GOOGLE_MAPS_API_KEY`, reload.
(The key is visible in the page by design for browser maps; the referrer restriction is what protects it.)
Without a key the dashboard still lists all visits, trips and points as text.

## 7. Point the phone at the server
The Android build needs `BACKEND_BASE_URL=https://YOURUSERNAME.pythonanywhere.com` (GitHub secret or `local.properties`). `/api/v1/` is added automatically.

## Updating later
```bash
cd ~/lifetrace-ai/backend && source ~/.virtualenvs/lifetrace/bin/activate
git pull    # or upload the new files
pip install -r requirements.txt
export LIFETRACE_ENV_FILE=$PWD/.env
flask --app wsgi db upgrade
```
then **Reload** on the Web tab.

## Backups
Your phone holds the primary copy. To also back up the server database: Files tab → download `~/lifetrace-data/lifetrace.db`.

## Notes on limits
* Rate limits are held in memory per process (`RATE_LIMIT_STORAGE_URI=memory://`) – fine for one owner.
* SQLite handles one phone easily. If you ever see "database is locked", retry; the phone retries automatically.
