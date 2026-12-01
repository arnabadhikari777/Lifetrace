"""AI Travel Assistant orchestration with provider failover."""
from flask import current_app

from app.models.device import Device
from app.services.history_service import get_gps_records, get_visited_places, get_travel_sessions
from app.ai.context_builder import build_travel_context
from app.ai.provider_selector import get_provider
from app.utils.time_utils import utc_now, parse_iso_datetime
from datetime import timedelta


def answer_travel_question(device: Device, question: str, date_hint: str | None = None) -> dict:
    """Retrieve relevant history, build context, call AI provider with failover."""
    start = None
    end = None
    if date_hint:
        dt = parse_iso_datetime(date_hint)
        if dt:
            start = dt.replace(hour=0, minute=0, second=0, microsecond=0)
            end = start + timedelta(days=1)

    # Default window: last 7 days if no hint
    if start is None:
        end = utc_now()
        start = end - timedelta(days=7)

    records = get_gps_records(device, start=start, end=end, limit=800)
    places = get_visited_places(device)
    sessions = get_travel_sessions(device, start=start, end=end, limit=50)

    context = build_travel_context(question, records, places, sessions, start, end)

    primary = current_app.config.get("AI_PRIMARY_PROVIDER", "gemini")
    failover = current_app.config.get("AI_FAILOVER_PROVIDER", "openai")

    providers = [primary]
    if failover and failover != primary:
        providers.append(failover)

    last_error = None
    for name in providers:
        try:
            provider = get_provider(name)
            if provider is None:
                continue
            answer = provider.generate(question, context)
            return {
                "answer": answer,
                "provider": name,
                "context_records_used": len(records),
                "context_window_start": start.isoformat() if start else None,
                "context_window_end": end.isoformat() if end else None,
            }
        except Exception as exc:
            last_error = str(exc)
            current_app.logger.warning("AI provider %s failed: %s", name, exc)
            continue

    return {
        "answer": "Unable to reach any AI provider at the moment. Please try again later.",
        "provider": None,
        "error": last_error,
        "context_records_used": len(records),
    }
