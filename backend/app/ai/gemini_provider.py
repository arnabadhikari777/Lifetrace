"""Google Gemini AI provider."""
import requests
from flask import current_app

from app.ai.base_provider import BaseAiProvider


class GeminiProvider(BaseAiProvider):
    API_URL = "https://generativelanguage.googleapis.com/v1beta/models/gemini-1.5-flash:generateContent"

    def generate(self, question: str, context: str) -> str:
        api_key = current_app.config.get("GEMINI_API_KEY") or ""
        if not api_key:
            raise RuntimeError("GEMINI_API_KEY is not configured")

        system = (
            "You are LifeTrace AI Travel Assistant. Answer ONLY using the provided "
            "personal travel history context. If the data is insufficient, say so clearly. "
            "Do not invent locations, times, or distances. Be concise and factual. "
            "Use local time descriptions when possible."
        )
        prompt = f"{system}\n\n=== TRAVEL CONTEXT ===\n{context}\n\n=== USER QUESTION ===\n{question}"

        resp = requests.post(
            f"{self.API_URL}?key={api_key}",
            json={
                "contents": [{"parts": [{"text": prompt}]}],
                "generationConfig": {"temperature": 0.2, "maxOutputTokens": 1024},
            },
            timeout=30,
        )
        resp.raise_for_status()
        data = resp.json()
        candidates = data.get("candidates") or []
        if not candidates:
            raise RuntimeError("Gemini returned no candidates")
        parts = candidates[0].get("content", {}).get("parts") or []
        if not parts:
            raise RuntimeError("Gemini returned empty content")
        return parts[0].get("text", "").strip()
