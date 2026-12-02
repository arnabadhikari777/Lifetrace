# Dashboard: login and use

URL: `https://YOURUSERNAME.pythonanywhere.com/` (redirects to `/login`). Single owner, no registration.

## Log in
Create the owner once on the server: `flask --app wsgi create-admin` (see deployment guide). Alternatively set `SETUP_TOKEN` in `.env` and open `/setup` once (CSRF-protected, rate-limited, 12+ character password; it 404s as soon as an owner exists). Sessions last 12 h; **Logout** is a button (POST, CSRF-protected).
10 wrong passwords in 15 minutes from one address are blocked temporarily.

## Device cards
* **Online / stale / offline / never** = how long ago the *server last heard from the phone* (online ≤ 5 min, stale ≤ 60 min, then offline). It is **not** derived from an old location.
* **Last successful sync** = when the server last accepted data.
* **Tracking (reported by phone)** = what the phone said last time it contacted the server; marked "may be outdated" when old.
* **Live location** is only shown when the phone is online *and* the location arrived within 5 minutes. Otherwise it is labelled **Last known synchronized location** with the time of the fix and how long ago the server received it. The server never invents a position.
* Battery % and GPS accuracy are shown when the phone reported them.

## Pair a phone / revoke
*Generate pairing code* → code valid 15 min, single use → enter in the app. *Revoke access* disables the phone's token immediately (pair again to re-enable).

## History
Pick the phone, a date (◀ ▶ buttons) and, if needed, a time zone (IANA name, default from `DASHBOARD_TIMEZONE`). You get:
* Map: grey line = day route, coloured lines = trips (green walking, blue vehicle, orange mixed, grey unknown), numbered markers = visits, green/red dots = first/last point.
* Timeline (stationary / walking / vehicle in time order), visited places (arrived, left, stayed), travel sessions (type, duration, distance).
* Large days: the map shows an evenly thinned subset (max 3000 points, says so); **Load raw GPS points** pages through exact records 500 at a time.
* If the map cannot load (no key, no internet, key rejected) you get a text notice and all the lists still work.

## Honest limits
The website shows **only what the phone uploaded**. If the phone was offline, switched off or lost, newer data does not exist on the server; the gap fills in after the phone next syncs. Times are stored in UTC; the dashboard only converts them for display, so changing the phone's time zone never corrupts history.
