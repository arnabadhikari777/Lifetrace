# Offline tracking test guide

## Part 1 – Automated tests (what a computer can check)

| Suite | Command | Needs | Covers |
|---|---|---|---|
| Backend (pytest) | `cd backend && python -m pytest -q` | Python | secrets rules, migrations, device auth, dashboard login/CSRF/access control, GPS/place/visit/session upload, duplicates, partial failure, invalid coordinates/timestamps, history/day view, online/stale/offline honesty |
| Android JVM unit tests | `cd android && ./gradlew testDebugUnitTest` | JDK 17 + Android SDK | tracking engine: quality gate, jump handling, movement classification + hysteresis, visits, trips, gaps, restart recovery; polyline; record-id determinism; sync confirmation rules; URL normalisation |
| Android instrumented | `./gradlew connectedDebugAndroidTest` | emulator or phone | real Room: offline persistence, duplicate prevention, visit/trip persistence, restart recovery, **Room 1→2 migration**, sync with a fake server: partial success, outage + retry, confirmed-only marking, parked records, not-paired |

CI runs the first two on GitHub. The instrumented suite is not in CI.

## Part 2 – Real-phone checklist (cannot be automated)
Tick each box. Use a build with `BACKEND_BASE_URL` set and the phone paired.

1. [ ] Turn **mobile data and Wi-Fi off**. Open the app → **Start tracking** (grant permissions as in the Android guide). Home says *Tracking is ACTIVE*; the Cloud card says *No internet … this is fine*.
2. [ ] **Lock the phone** and put it in your pocket.
3. [ ] **Move** to a few different places (walk ~200 m+ between them).
4. [ ] **Stay still** ~10 minutes in one place.
5. [ ] **Walk** ~10 minutes continuously.
6. [ ] **Travel by vehicle** (bus/car) for at least a few km.
7. [ ] **Reopen the app.** The notification was there the whole time; Home shows a rising "points" count and a recent "Last location recorded".
8. [ ] **History tab**: today shows a stay (arrival → departure, duration), a walking trip, a vehicle trip with distance. Stays need ~5 min; trips need real movement. Places tab lists the places (coordinates only, no street names offline).
9. [ ] Settings → **Export data (JSON)** → share/open it: contains your points, places, visits and trips.
10. [ ] **Enable internet.** Within a minute or two Cloud card shows waiting points dropping to 0 and a new "Last successful sync" (tap **Sync now** to force).
11. [ ] Open the **website dashboard**, log in. Device card: online, last sync just now.
12. [ ] Pick today: the route, numbered visit markers, trip colours, timeline and tables match what the app showed.
13. [ ] **GPS disabled test:** switch Location off in quick settings. Home: *waiting for GPS*; notification text changes. Switch on: it resumes by itself and earlier data is intact.
14. [ ] **Permission revoked test:** Settings → Apps → LifeTrace AI → Permissions → Location → Don't allow. Within about a minute the app stops tracking, shows *location permission is missing* and posts a notification. Grant again and tap Start.
15. [ ] **Reboot test:** with tracking on and "Allow all the time" granted, restart the phone, unlock it. Either tracking resumes (notification returns) or you see *Tracking paused – tap to resume*. Both outcomes are acceptable behaviour; record which one your phone does. Repeat after turning *off* "Allow all the time" – you must see the paused prompt.
16. [ ] **Phone-off test:** switch the phone off. On the dashboard the card goes stale → offline and the location stays labelled *Last known synchronized location* with its old time.
17. [ ] **Kill test:** swipe the app away from recents while tracking. Tracking should continue (notification stays). If your phone kills it anyway, add the app to the "never sleeping/auto-start" list (see Android guide).

Report anything that differs; note phone model and Android version.
