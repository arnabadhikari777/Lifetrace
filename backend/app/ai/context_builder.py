"""Build a concise structured context string from travel records for the AI."""
from datetime import datetime
from app.utils.time_utils import to_iso


def build_travel_context(question, gps_records, places, sessions, start, end) -> str:
    lines = []
    lines.append(f"Query window: {to_iso(start)} → {to_iso(end)}")
    lines.append(f"GPS points available: {len(gps_records)}")
    lines.append("")

    if places:
        lines.append("=== FREQUENT / NAMED PLACES ===")
        for p in places[:20]:
            lines.append(
                f"- {p.name}: lat={p.latitude:.5f}, lon={p.longitude:.5f}, "
                f"visits={p.visit_count}, total_seconds={p.total_duration_seconds}"
            )
        lines.append("")

    if sessions:
        lines.append("=== TRAVEL SESSIONS ===")
        for s in sessions[:30]:
            lines.append(
                f"- {s.session_id}: {to_iso(s.start_time)} → {to_iso(s.end_time)}, "
                f"type={s.movement_type}, distance_m={s.distance_meters}, "
                f"start=({s.start_latitude},{s.start_longitude}) end=({s.end_latitude},{s.end_longitude})"
            )
        lines.append("")

    if gps_records:
        lines.append("=== SAMPLE GPS POINTS (chronological, up to 80) ===")
        step = max(1, len(gps_records) // 80)
        for i, r in enumerate(gps_records[::step][:80]):
            lines.append(
                f"{to_iso(r.gps_timestamp)} | {r.latitude:.5f},{r.longitude:.5f} | "
                f"acc={r.accuracy} spd={r.speed}"
            )

    return "\n".join(lines)
