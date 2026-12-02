# Build the APK, install it, grant permissions

## A. Build with GitHub Actions (no Android Studio)
1. Push the project to a GitHub repository (the `android/` folder must be in the repo).
2. Repo → **Settings → Secrets and variables → Actions** → add `BACKEND_BASE_URL`
   (`https://YOURUSERNAME.pythonanywhere.com`) and optionally `MAPS_API_KEY`.
3. Repo → **Actions → Android Build → Run workflow** (it also runs on every push to `main`).
4. When the run is green, open it → **Artifacts → lifetrace-ai-debug-apk** → download the ZIP → unzip → `app-debug.apk`.
   Red run? Open the failed step; the unit-test report is in the `android-unit-test-reports` artifact.
5. First successful run: download the `room-schemas` artifact and commit its files to `android/app/schemas/`.

Details: [GITHUB_ACTIONS.md](GITHUB_ACTIONS.md).

## B. Build locally (optional)
JDK 17 + Android SDK (Android Studio installs both).
```bash
cd android
cp local.properties.example local.properties    # set sdk.dir, BACKEND_BASE_URL, MAPS_API_KEY
./gradlew testDebugUnitTest assembleDebug
# APK: android/app/build/outputs/apk/debug/app-debug.apk
```

## C. Install on the phone
1. Copy `app-debug.apk` to the phone (USB, Drive, messaging).
2. Open it → Android asks to allow "Install unknown apps" for the app you opened it from → allow → Install.
   It is a *debug-signed* APK for your own phone; updates must be signed with the same key (installing a build from a different GitHub run/runner may require uninstalling first – **export your data first**, uninstalling deletes the phone database).
3. Optional: `adb install -r app-debug.apk`.

## D. Permissions (do this once, in this order)
1. Open the app → **Start tracking** → allow **Precise location** (and Notifications on Android 13+).
2. Home screen will say *Background location is not allowed* until you set it: Settings → Apps → LifeTrace AI → Permissions → Location → **Allow all the time**. (Android 11+ cannot show this as a pop-up; the button opens the right page.)
3. Battery: Settings → Apps → LifeTrace AI → Battery → **Unrestricted** (wording differs per phone). Some makers (Xiaomi, Oppo, Vivo, Samsung "sleeping apps", OnePlus…) also have an "autostart"/"never sleeping apps" list – add the app there. Without this the phone may kill tracking.
4. Keep **Location** switched on in quick settings. If you switch it off the app waits and resumes by itself.

What each permission is for: location (recording), background location (recording with the screen off / app closed and restarting after reboot), notifications (the "tracking" notification and "tap to resume" prompts), foreground service (keeps tracking alive), boot completed (tries to restart tracking after reboot).

## E. Pair with your server
Dashboard → **Generate pairing code** → app → **Settings → Pairing code → Pair device**. Home → *Cloud backup* then shows Online/Offline and the last successful sync.

## F. Android restrictions you cannot get around
* After a reboot, Android 12+ and some phone makers may block the restart. The app then shows *Tracking paused – tap to resume* (and a notification). Never assume it restarted; check the Home screen.
* Force-stopping the app from Settings stops everything until you open it again.
* Android only lets an app start location tracking from the background after reboot/app-update if "Allow all the time" is granted.
