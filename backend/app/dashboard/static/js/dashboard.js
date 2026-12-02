/* LifeTrace AI dashboard. All text is inserted with textContent (never innerHTML). */
(function () {
  "use strict";
  var app = document.getElementById("app");
  if (!app) return;
  var csrf = document.querySelector('meta[name="csrf-token"]').content;
  var mapsKey = app.dataset.mapsKey || "";
  var state = { devices: [], deviceId: null, map: null, overlays: [], mapsReady: false, lastDay: null, rawOffset: 0 };

  function $(id) { return document.getElementById(id); }
  function el(tag, text, cls) {
    var e = document.createElement(tag);
    if (text !== undefined && text !== null) e.textContent = text;
    if (cls) e.className = cls;
    return e;
  }
  function api(path, opts) {
    opts = opts || {};
    opts.credentials = "same-origin";
    opts.headers = Object.assign({ "Accept": "application/json" }, opts.headers || {});
    if (opts.method && opts.method !== "GET") opts.headers["X-CSRFToken"] = csrf;
    return fetch("/dashboard/api" + path, opts).then(function (r) {
      if (r.status === 401) { window.location = "/login"; throw new Error("login required"); }
      return r.json().then(function (j) { if (!r.ok) throw new Error(j.message || j.error || r.status); return j; });
    });
  }
  var tz = $("tz-input"); tz.value = app.dataset.defaultTz || "UTC";

  function fmtTime(iso) {
    if (!iso) return "–";
    try { return new Date(iso).toLocaleString([], { timeZone: tz.value || "UTC", dateStyle: "medium", timeStyle: "short" }); }
    catch (e) { return new Date(iso).toLocaleString(); }
  }
  function fmtClock(iso) {
    if (!iso) return "?";
    try { return new Date(iso).toLocaleTimeString([], { timeZone: tz.value || "UTC", hour: "2-digit", minute: "2-digit" }); }
    catch (e) { return new Date(iso).toLocaleTimeString(); }
  }
  function fmtDur(s) {
    if (s === null || s === undefined) return "–";
    var h = Math.floor(s / 3600), m = Math.floor((s % 3600) / 60);
    return h > 0 ? h + "h " + m + "m" : m > 0 ? m + "m" : s + "s";
  }
  function fmtDist(m) { return m == null ? "–" : m >= 1000 ? (m / 1000).toFixed(1) + " km" : Math.round(m) + " m"; }
  function ago(sec) {
    if (sec == null) return "";
    if (sec < 90) return "just now";
    if (sec < 5400) return Math.round(sec / 60) + " min ago";
    if (sec < 172800) return Math.round(sec / 3600) + " h ago";
    return Math.round(sec / 86400) + " days ago";
  }

  /* ---------------------------------------------------------- devices */
  function renderDevices() {
    var box = $("devices"); box.textContent = "";
    var sel = $("device-select"); sel.textContent = "";
    if (!state.devices.length) {
      box.appendChild(el("p", "No phone is paired yet. Generate a pairing code and enter it in the app (Settings).", "muted"));
    }
    state.devices.forEach(function (d) {
      var o = el("option", d.device_name || d.device_id); o.value = d.device_id; sel.appendChild(o);
      var card = el("div", null, "card");
      var title = el("h3"); title.appendChild(document.createTextNode(d.device_name || "Phone "));
      var badge = el("span", d.contact_state, "badge " + d.contact_state); title.appendChild(badge);
      if (d.status !== "active") title.appendChild(el("span", d.status, "badge offline"));
      card.appendChild(title);
      var contact = d.last_contact_at ? fmtTime(d.last_contact_at) : "never";
      card.appendChild(el("p", "Last heard from: " + contact, "small"));
      card.appendChild(el("p", "Last successful sync: " + (d.last_sync_at ? fmtTime(d.last_sync_at) : "never"), "small"));
      var ts = d.tracking_status
        ? "Tracking (reported by phone" + (d.tracking_status_fresh ? "" : ", may be outdated") + "): " + d.tracking_status
        : "Tracking status: unknown";
      card.appendChild(el("p", ts, "small"));
      if (d.pending_records != null) card.appendChild(el("p", "Records still waiting on the phone: " + d.pending_records, "small"));
      var loc = d.location;
      if (loc) {
        card.appendChild(el("p", loc.label, loc.is_live ? "ok strong" : "warn strong"));
        card.appendChild(el("p", loc.latitude.toFixed(5) + ", " + loc.longitude.toFixed(5) +
          (loc.accuracy != null ? "  (±" + Math.round(loc.accuracy) + " m)" : ""), "small"));
        card.appendChild(el("p", "Fix time: " + fmtTime(loc.gps_timestamp) + " · received " + ago(loc.age_seconds), "small"));
        if (loc.battery_percent != null) card.appendChild(el("p", "Battery: " + loc.battery_percent + "%", "small"));
      } else {
        card.appendChild(el("p", "No location received yet.", "small muted"));
      }
      card.appendChild(el("p", d.point_count + " GPS points synchronized", "small muted"));
      if (d.status === "active") {
        var rv = el("button", "Revoke access", "danger small-btn"); rv.type = "button";
        rv.addEventListener("click", function () {
          if (!confirm("Revoke this phone? It will stop syncing until you pair it again.")) return;
          api("/devices/" + encodeURIComponent(d.device_id) + "/revoke", { method: "POST" }).then(loadStatus).catch(function (e) { alert(e.message); });
        });
        card.appendChild(rv);
      }
      box.appendChild(card);
    });
    if (!state.deviceId && state.devices.length) {
      var wanted = new URLSearchParams(location.search).get("device");
      state.deviceId = state.devices.some(function (x) { return x.device_id === wanted; }) ? wanted : state.devices[0].device_id;
    }
    if (state.deviceId) sel.value = state.deviceId;
  }

  function loadStatus() {
    return api("/status").then(function (j) { state.devices = j.devices; renderDevices(); });
  }

  /* ---------------------------------------------------------- history */
  function table(headers, rows) {
    var t = el("table"); var hr = el("tr");
    headers.forEach(function (h) { hr.appendChild(el("th", h)); });
    t.appendChild(el("thead")).appendChild(hr);
    var tb = el("tbody");
    rows.forEach(function (r) { var tr = el("tr"); r.forEach(function (c) { tr.appendChild(el("td", c)); }); tb.appendChild(tr); });
    t.appendChild(tb);
    return t;
  }
  function setTable(id, headers, rows, emptyText) {
    var box = $(id); box.textContent = "";
    if (!rows.length) { box.appendChild(el("p", emptyText, "muted")); return; }
    box.appendChild(table(headers, rows));
  }
  var TYPE_LABEL = { walking: "Walking", vehicle: "Vehicle", mixed: "Walking + vehicle", unknown: "Unknown", stationary: "Stationary" };

  function loadDay() {
    if (!state.deviceId) return;
    var date = $("day-input").value;
    var q = "?tz=" + encodeURIComponent(tz.value || "UTC") + (date ? "&date=" + encodeURIComponent(date) : "");
    $("day-summary").textContent = "Loading…";
    api("/devices/" + encodeURIComponent(state.deviceId) + "/day" + q).then(function (d) {
      state.lastDay = d; state.rawOffset = 0;
      if (!date) $("day-input").value = d.date;
      renderDay(d);
    }).catch(function (e) { $("day-summary").textContent = "Could not load: " + e.message; });
  }

  function renderDay(d) {
    var s = d.summary, sec = s.seconds_by_type;
    $("day-summary").textContent = d.date + " (" + d.timezone + "): " + d.total_points + " GPS points · " +
      s.visit_count + " visits · " + s.session_count + " trips · " + fmtDist(s.distance_meters) +
      " · stationary " + fmtDur(sec.stationary) + ", walking " + fmtDur(sec.walking) + ", vehicle " + fmtDur(sec.vehicle);
    setTable("timeline", ["From", "To", "What", "Duration", "Distance"],
      d.timeline.map(function (t) {
        return [fmtClock(t.start), t.ongoing ? "ongoing" : fmtClock(t.end), t.label, fmtDur(t.duration_seconds), t.distance_meters != null ? fmtDist(t.distance_meters) : "–"];
      }), "Nothing synchronized for this day. If the phone was offline, it will appear after the next sync.");
    setTable("visits", ["Place", "Arrived", "Left", "Stayed", "Position"],
      d.visits.map(function (v) {
        return [v.place_name, fmtClock(v.arrival_time), v.ongoing ? "ongoing" : fmtClock(v.departure_time), fmtDur(v.duration_seconds), v.latitude.toFixed(5) + ", " + v.longitude.toFixed(5)];
      }), "No visits.");
    setTable("sessions", ["Type", "Start", "End", "Duration", "Distance", "Points"],
      d.sessions.map(function (x) {
        return [TYPE_LABEL[x.movement_type] || x.movement_type, fmtClock(x.start_time), x.is_complete ? fmtClock(x.end_time) : "ongoing", fmtDur(x.duration_seconds), fmtDist(x.distance_meters), String(x.point_count)];
      }), "No trips.");
    $("points-note").textContent = d.downsampled
      ? "The map shows " + d.points_returned + " of " + d.total_points + " points (evenly thinned). Use \"Load raw GPS points\" for the exact records."
      : d.note;
    $("points").textContent = ""; $("points-more").hidden = d.total_points === 0;
    drawMap(d);
  }

  function loadRaw() {
    var date = $("day-input").value;
    var q = "?limit=500&offset=" + state.rawOffset + "&tz=" + encodeURIComponent(tz.value || "UTC") + (date ? "&date=" + encodeURIComponent(date) : "");
    api("/devices/" + encodeURIComponent(state.deviceId) + "/points" + q).then(function (p) {
      var box = $("points");
      if (state.rawOffset === 0) box.textContent = "";
      var rows = p.points.map(function (r) { return [fmtTime(r.t), r.lat.toFixed(6) + ", " + r.lon.toFixed(6), r.acc != null ? Math.round(r.acc) + " m" : "–", r.spd != null ? (r.spd * 3.6).toFixed(0) + " km/h" : "–"]; });
      var t = table(["Time", "Position", "Accuracy", "Speed"], rows);
      box.appendChild(t);
      state.rawOffset += p.returned;
      $("points-more").hidden = !p.has_more;
      $("points-more").textContent = "Load more (" + state.rawOffset + " of " + p.total + ")";
    }).catch(function (e) { alert(e.message); });
  }

  /* ---------------------------------------------------------- map (optional, needs internet + key) */
  var COLORS = { walking: "#16a34a", vehicle: "#2563eb", mixed: "#f59e0b", unknown: "#6b7280" };

  function mapFallback(msg) {
    $("map").hidden = true; var f = $("map-fallback"); f.hidden = false; f.textContent = msg;
  }

  function loadMaps() {
    if (!mapsKey) { mapFallback("Map disabled: no Google Maps key is configured on the server. The lists below still show everything."); return; }
    window.gm_authFailure = function () { state.mapsReady = false; mapFallback("Google Maps rejected the API key (check key restrictions). The lists below still show everything."); };
    window.__lifetraceMapsReady = function () { state.mapsReady = true; if (state.lastDay) drawMap(state.lastDay); };
    var s = document.createElement("script");
    s.src = "https://maps.googleapis.com/maps/api/js?key=" + encodeURIComponent(mapsKey) + "&callback=__lifetraceMapsReady&loading=async";
    s.async = true; s.onerror = function () { mapFallback("Google Maps could not be loaded (no internet or blocked). The lists below still show everything."); };
    document.head.appendChild(s);
  }

  function drawMap(d) {
    if (!state.mapsReady || !window.google || !google.maps) return;
    $("map").hidden = false; $("map-fallback").hidden = true;
    if (!state.map) state.map = new google.maps.Map($("map"), { zoom: 13, center: { lat: 20.5, lng: 78.9 }, mapTypeControl: false });
    state.overlays.forEach(function (o) { o.setMap(null); }); state.overlays = [];
    var bounds = new google.maps.LatLngBounds();
    var path = d.points.map(function (p) { return { lat: p.lat, lng: p.lon }; });
    path.forEach(function (p) { bounds.extend(p); });
    if (path.length > 1) {
      state.overlays.push(new google.maps.Polyline({ map: state.map, path: path, strokeColor: "#94a3b8", strokeOpacity: 0.6, strokeWeight: 3 }));
    }
    d.sessions.forEach(function (s) {
      var a = new Date(s.start_time).getTime(), b = s.end_time ? new Date(s.end_time).getTime() : Infinity;
      var seg = d.points.filter(function (p) { var t = new Date(p.t).getTime(); return t >= a && t <= b; }).map(function (p) { return { lat: p.lat, lng: p.lon }; });
      if (seg.length > 1) state.overlays.push(new google.maps.Polyline({ map: state.map, path: seg, strokeColor: COLORS[s.movement_type] || COLORS.unknown, strokeWeight: 5 }));
    });
    d.visits.forEach(function (v, i) {
      var pos = { lat: v.latitude, lng: v.longitude }; bounds.extend(pos);
      var m = new google.maps.Marker({ map: state.map, position: pos, label: String(i + 1),
        title: v.place_name + " · " + fmtClock(v.arrival_time) + " → " + (v.ongoing ? "ongoing" : fmtClock(v.departure_time)) + " · " + fmtDur(v.duration_seconds) });
      state.overlays.push(m);
    });
    if (path.length) {
      state.overlays.push(new google.maps.Marker({ map: state.map, position: path[0], title: "First point of the day", icon: { path: google.maps.SymbolPath.CIRCLE, scale: 6, fillColor: "#22c55e", fillOpacity: 1, strokeWeight: 1 } }));
      state.overlays.push(new google.maps.Marker({ map: state.map, position: path[path.length - 1], title: "Last point of the day", icon: { path: google.maps.SymbolPath.CIRCLE, scale: 6, fillColor: "#ef4444", fillOpacity: 1, strokeWeight: 1 } }));
      state.map.fitBounds(bounds);
    }
  }

  /* ---------------------------------------------------------- wiring */
  $("btn-refresh").addEventListener("click", loadStatus);
  $("btn-pair").addEventListener("click", function () {
    api("/pairing-codes", { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ minutes: 15 }) })
      .then(function (j) { $("pair-result").textContent = "Code: " + j.code + " (valid 15 minutes, single use). Enter it in the app: Settings → Pairing code."; })
      .catch(function (e) { $("pair-result").textContent = "Failed: " + e.message; });
  });
  $("device-select").addEventListener("change", function (e) { state.deviceId = e.target.value; loadDay(); });
  $("day-input").addEventListener("change", loadDay);
  tz.addEventListener("change", loadDay);
  function shift(n) {
    var v = $("day-input").value; if (!v) return;
    var dt = new Date(v + "T12:00:00Z"); dt.setUTCDate(dt.getUTCDate() + n);
    $("day-input").value = dt.toISOString().slice(0, 10); loadDay();
  }
  $("day-prev").addEventListener("click", function () { shift(-1); });
  $("day-next").addEventListener("click", function () { shift(1); });
  $("day-today").addEventListener("click", function () { $("day-input").value = ""; loadDay(); });
  $("points-more").addEventListener("click", loadRaw);

  loadMaps();
  loadStatus().then(loadDay).catch(function () {});
  setInterval(function () { loadStatus().catch(function () {}); }, 60000);
})();
