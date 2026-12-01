"""AI Assistant endpoint."""
from flask import request, jsonify, g

from app.api.v1 import api_v1_bp
from app.security.device_auth import require_device_auth
from app.services.ai_service import answer_travel_question
from app.extensions import limiter


@api_v1_bp.route("/ai/chat", methods=["POST"])
@require_device_auth
@limiter.limit("30 per hour")
def ai_chat():
    data = request.get_json(silent=True) or {}
    question = (data.get("question") or "").strip()
    if not question:
        return jsonify({"error": "missing_question"}), 400
    if len(question) > 2000:
        return jsonify({"error": "question_too_long"}), 400

    result = answer_travel_question(g.device, question, date_hint=data.get("date_hint"))
    return jsonify(result)
