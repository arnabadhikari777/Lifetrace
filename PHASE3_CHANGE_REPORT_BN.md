# LifeTrace AI — Phase 3 পরিবর্তন রিপোর্ট

ভিত্তি: `lifetrace-ai-phase2-fixed.zip`। ফোল্ডার কাঠামো, প্যাকেজ নাম ও কাজ-করা অংশ অক্ষুণ্ণ রাখা হয়েছে; নতুন ফাইল ও দরকারি পরিবর্তনই করা হয়েছে।

## ⚠️ সবার আগে: কী যাচাই হয়নি
এই পরিবেশে Android SDK / Gradle Maven রিপোজিটরি / GitHub / PythonAnywhere / আসল ফোন নেই। তাই:

* **Android অ্যাপ কখনও Gradle দিয়ে build হয়নি।** Service, Room, Hilt, Compose, WorkManager, UI কোড লেখা হয়েছে কিন্তু কম্পাইল করে দেখা যায়নি। প্রথম GitHub Actions রান-ই আসল পরীক্ষা; compile error আসতে পারে (আমি নিশ্চিত নই কোথায়)।
* **GitHub Actions workflow কখনও চলেনি।**
* **Instrumented (androidTest) টেস্ট — Room, migration, offline recording, sync — একটিও চালানো হয়নি।**
* **আসল ফোনে কিছুই পরীক্ষা হয়নি** (background tracking, screen lock, reboot, GPS off, permission revoke)।
* Google Maps রেন্ডারিং, PythonAnywhere ডিপ্লয় — চালানো হয়নি।
* ডিটেকশনের থ্রেশহোল্ড (৪০ মি, ৫ মিনিট, ২.৫/৪ m/s ইত্যাদি) সিন্থেটিক ডেটায় পরীক্ষিত; আসল চলাচলে টিউন করা হয়নি।

## যা সত্যি চালানো হয়েছে এবং পাস করেছে
| টেস্ট | ফলাফল |
|---|---|
| Backend `python -m pytest -q` (Python 3.12, Flask 3.1, SQLAlchemy 2.1) | **72 passed** |
| Android pure-Kotlin logic (TrackingEngine, PolylineEncoder, RecordIds, SyncAck, BackendUrl) — স্থানীয় Kotlin 2.0.21 কম্পাইলার + একটি নিজস্ব ছোট JUnit-রানার দিয়ে, repo-র আসল টেস্ট সোর্স দিয়ে | **43 passed** (Gradle/JUnit দিয়ে নয়) |
| CLI: `flask db upgrade`, `create-admin`, secret ছাড়া চালু না হওয়া | হাতে চালিয়ে দেখা হয়েছে |

যে কমান্ডগুলো চালানো হয়েছে: `python -m pytest -q`; `flask --app wsgi db upgrade`; `flask --app wsgi create-admin`; `kotlinc` (লোকাল স্ক্রিপ্ট `compile.sh`) + রানার।

## আগের অডিটের ১২টি ফাঁক — কীভাবে বন্ধ হয়েছে (কোডে)
1. **Live sync lifecycle-এ যুক্ত:** `LocationTrackingService` → `LiveSyncController` (service scope, ~৯০ সেকেন্ড, অনলাইনে) ।
2. **Historical sync schedule:** tracking শুরু, অ্যাপ খোলা, boot, নেটওয়ার্ক ফিরলে `enqueueHistoricalNow` + ঘণ্টাভিত্তিক periodic; `LifeTraceApplication` থেকেও।
3. **`pushLiveIfOnline()`-এর caller আছে** (`LiveSyncController`, `LiveSyncWorker`)।
4. **`LiveSyncWorker`:** এখন deferred catch-up (network-constrained one-time); precise live আপডেট WorkManager-এ নয়, foreground service-এ।
5. **Session sync যুক্ত** (`SyncRepository` → `/sync/sessions`, upsert)।
6. **Place sync যুক্ত** (`/sync/places`) + নতুন **visit sync** (`/sync/visits`)।
7. **Dashboard history:** দিন-বাছাই, route, marker, visit, trip, timeline, pagination, text fallback।
8. **Dashboard নিরাপদ অনুমোদন:** আলাদা `/dashboard/api/*` (session login + CSRF); device API দুর্বল করা হয়নি।
9. **Reboot / Android 12+:** `BootReceiver` চেষ্টা করে; না পারলে `NEEDS_MANUAL_RESUME` + "tap to resume" নোটিফিকেশন; `startForeground` ব্যর্থ হলে ক্র্যাশ নয়। **Reboot-পরে tracking-এর নিশ্চয়তা দেওয়া হয়নি।**
10. **Actions এখন `./gradlew` ব্যবহার করে**, JDK 17, Android SDK setup, টেস্ট + APK artifact।
11. **Production secret-এর insecure fallback নেই:** secret না থাকলে/placeholder/৩২ অক্ষরের কম হলে অ্যাপ চালুই হয় না।
12. **ডকুমেন্টেশন** বাস্তবের সাথে মিলিয়ে লেখা (নিচে)।

## আরও যে বাস্তব বাগ পাওয়া ও ঠিক করা হয়েছে (বেসলাইনে ছিল)
* `migrations/alembic.ini`-তে logging সেকশন ছিল না ⇒ `flask db upgrade` ভেঙে যেত। (এখন চালিয়ে যাচাই হয়েছে।)
* `create_app()` শুরুতেই DB টেবিল query করত ⇒ প্রথম deploy-এ migration চালানোই যেত না।
* Migration 001-এ মডেলের অনেক index ছিল না (002-তে যোগ, drift নেই বলে টেস্ট করা)।
* `/api/v1/dashboard/*` ও pairing-code route CSRF-মুক্ত ছিল ⇒ এখন CSRF-সুরক্ষিত; logout আর GET নয়; পাবলিক `/setup` পেজ সরানো (CLI `create-admin`)।
* Rate-limit storage config উপেক্ষিত হতো; proxy-র পেছনে সবার IP এক দেখাত (ProxyFix যোগ)।
* Server `accepted_ids` দিত না; client "error নেই মানেই synced" ধরত ⇒ এখন **শুধু server যে id কনফার্ম করে**।
* Server batch চুপচাপ ছেঁটে ফেলত ⇒ এখন 413।
* Android: WorkManager default initializer সরানো হয়নি (Hilt worker ভাঙত); `material-icons-extended` ডিপেন্ডেন্সি ছিল না; কোথাও runtime permission চাওয়া হতো না; `ConnectivityMonitor`-এ ভুল Context injection; distance filter ছিল (স্থির থাকলে fix আসত না ⇒ visit-এর সময় মাপা অসম্ভব)।

## নতুন/সম্পূর্ণ করা Android কাজ
* **`TrackingEngine`** (pure Kotlin): quality gate (LOW_ACCURACY/JUMP/OUT_OF_ORDER flag — ফেলে দেওয়া হয় না), hysteresis সহ STATIONARY/WALKING/VEHICLE/UNKNOWN, visit (≥৫ মিনিট), travel session (≥৮০ মি বাস্তব সরণ), GPS gap হ্যান্ডলিং (গ্যাপের দূরত্ব জোড়া হয় না), process death-এর পর restore, নির্ধারিত (deterministic) id।
* **`TrackingRepository`:** প্রতি fix একটি Room transaction-এ (duplicate check → engine → GPS/visit/place/session/route লেখা)। নেটওয়ার্ক নির্ভরতা শূন্য।
* **Room v2:** `MIGRATION_1_2` (শুধু যোগ, কিছু মোছে না), নতুন `place_visits` টেবিল, index, per-record `synced`; destructive fallback নেই।
* **Service:** ordered channel, partial wake lock, provider/permission নজরদারি, stop-এ visit/trip বন্ধ, sticky restart কেবল ব্যবহারকারী চালু রাখলে।
* **UI:** Home-এ *tracking* ও *cloud sync* আলাদা কার্ড, permission নির্দেশনা (location / all-the-time / notification / battery), Sync now / Retry; History (দিনভিত্তিক) ও Places Room থেকে; JSON export (stream, FileProvider শেয়ার)।
* স্থির অবস্থায় একই রিডিং ৬০ সেকেন্ড/১০ মি-র মধ্যে আবার লেখা হয় না (visit-এর last-seen বাড়ে) — এটি একটি সচেতন নীতি; বাকি সব রেকর্ড রাখা হয়।

## Backend
Config ও secret যাচাই, ProxyFix, নিরাপত্তা header/CSP, CSRF, login rate-limit, timing-safe login, open-redirect ব্লক, কঠোর validation (coordinate/timestamp/id), idempotent upsert (GPS, place, visit, session), stale-partial regress রোধ, device-reported tracking status, online/stale/offline হিসাব সত্যিকারের server-contact সময় থেকে, "Live" বনাম "Last known synchronized location", দিন-দৃশ্য ও pagination, `flask create-admin` / `hash-password`, PythonAnywhere WSGI টেমপ্লেট, migration 002।

## গুরুত্বপূর্ণ ফাইল
Android: `tracking/TrackingEngine.kt`, `data/repository/TrackingRepository.kt`, `SyncRepository.kt`, `location/service/LocationTrackingService.kt`, `location/receiver/BootReceiver.kt`, `sync/*`, `data/local/**` (entity, dao, `Migrations.kt`), `ui/screens/home|history|places|settings`, `AndroidManifest.xml`, `build.gradle.kts`, `libs.versions.toml`।
Backend: `app/__init__.py`, `config.py`, `services/sync_service.py`, `history_service.py`, `dashboard/*`, `api/v1/*`, `migrations/*`, `cli.py`, `tests/*`।
CI/Docs: `.github/workflows/android-build.yml`, `README.md`, `docs/*` (ডিপ্লয়, secret, migration, APK, Actions, test guide, troubleshooting, dashboard, architecture)।

## বাকি সীমাবদ্ধতা / আপনাকে যা করতে হবে
1. GitHub-এ push করে Actions চালান; compile error এলে লগ আমাকে দিন।
2. প্রথম সফল build-এর পর `room-schemas` artifact-এর ফাইল `android/app/schemas/`-এ commit করুন।
3. `docs/OFFLINE_TRACKING_TEST_GUIDE.md`-এর ১৫টি ধাপ আসল ফোনে চালান; আপনার ফোন reboot-পরে tracking আপনাআপনি চালু করে কি না নিজে দেখুন।
4. Android নিজেই background app মেরে ফেলতে বা reboot-পরে restart আটকাতে পারে — অ্যাপ তা জানায়, জোর করতে পারে না।
5. Debug-signed APK মাত্র; release signing নেই। ভিন্ন key-র build ইনস্টল করার আগে JSON export করুন (uninstall করলে ফোনের ডেটা যায়)।
6. থ্রেশহোল্ড `AppConstants.kt`-এ; আসল ব্যবহারের পর টিউন করুন।
7. অ্যাপ-ভেতরে route মানচিত্র নেই (ওয়েবসাইটে আছে); reverse geocoding নেই (offline-first)।
