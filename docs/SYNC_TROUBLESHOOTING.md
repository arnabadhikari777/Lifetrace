# Sync troubleshooting

First look at the Home screen: **tracking** and **cloud backup** are separate cards. "No internet" is *not* a tracking problem; records wait on the phone.

| Symptom | Likely cause | What to do |
|---|---|---|
| "Not paired" | no pairing done / token revoked | dashboard → pairing code → app Settings → Pair |
| "Server rejected the device token" | you revoked the phone or changed `DEVICE_TOKEN_PEPPER` | pair again |
| "Server unreachable" | no internet, wrong `BACKEND_BASE_URL`, PythonAnywhere app disabled/expired | open the URL in the phone browser; on the Web tab press *Run until …*/Reload |
| "Server error 500" | server exception | PythonAnywhere → Web → error log |
| Waiting count never drops, online | server returns errors for some records (shown as "rejected") | tap **Retry rejected**; check the server error log; the records are never deleted |
| Dashboard shows an old location | phone offline/off/tracking stopped | check the card's *Last heard from*; nothing newer exists on the server |
| Dashboard empty for a day | not uploaded yet | open the app, tap **Sync now** |
| 429 "Too many requests" | rate limit | wait a minute; it retries automatically |
| Web app won't start | missing secret | error log says which; see ENVIRONMENT_AND_SECRETS |

How it works (so you can reason about it):
* Live updates: while tracking is on, the foreground service sends the latest good fix about every 90 s when online (and when the network returns).
* History: WorkManager uploads in batches of 200 whenever a network is available; scheduled when tracking starts, when the app opens, after reboot, on reconnect, and roughly hourly as a safety net.
* A record is marked synced **only if the server lists its id in `accepted_ids`**. Anything else stays pending and is retried; uploads are idempotent, so retries never duplicate history.
* A record the server rejects 5 times is "parked": kept on the phone, skipped so it cannot block newer data; **Retry rejected** resets it.
