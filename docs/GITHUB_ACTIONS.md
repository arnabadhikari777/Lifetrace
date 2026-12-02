# GitHub Actions

File: `.github/workflows/android-build.yml` (free-tier friendly, no secrets needed for the debug APK).

| Job | What it does | Fails the run when |
|---|---|---|
| `build-debug-apk` | JDK 17 (Temurin) → Android SDK (`android-actions/setup-android`) → Gradle cache → `chmod +x gradlew` → wrapper validation → **`./gradlew testDebugUnitTest`** → **`./gradlew assembleDebug`** → uploads APK, test reports, Room schemas | compilation or any unit test fails |
| `backend-tests` | Python 3.12 → `pip install -r requirements.txt pytest` → `python -m pytest -q` | any backend test fails |

* Uses the **project's Gradle wrapper** (`./gradlew`, version from `gradle/wrapper/gradle-wrapper.properties`), never a globally installed Gradle.
* Triggers: manual (*Run workflow*), pushes to `main` touching `android/**`, and pull requests.
* Optional secrets: `BACKEND_BASE_URL`, `MAPS_API_KEY` (embedded into the build). Not needed to get an APK.
* Instrumented tests (`androidTest`: Room, migration, offline recording, sync) need an emulator and are **not** run in CI. Run them in Android Studio or with a connected phone: `./gradlew connectedDebugAndroidTest`.
* Release signing is intentionally absent. If you add it later, read `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD` from GitHub Secrets in a *separate* job.
* The workflow had never been executed by the author of this phase (no GitHub access): the first run on GitHub is the real verification.
