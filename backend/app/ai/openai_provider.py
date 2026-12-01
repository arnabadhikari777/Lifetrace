"""OpenAI provider (secondary / failover)."""
import requests
from flask import current_app

from app.ai.base_provider import BaseAiProvider


class OpenAiProvider(BaseAiProvider):
    API_URL = "https://api.openai.com/v1/chat/completions"

    def generate(self, question: str, context: str) -> str:
        api_key = current_app.config.get("OPENAI_API_KEY") or ""
        if not api_key:
            raise RuntimeError("OPENAI_API_KEY is not configured")

        system = (
            "You are LifeTrace AI Travel Assistant. Answer ONLY using the provided "
            "personal travel history context. If the data is insufficient, say so clearly. "
            "Do not invent locations, times, or distances. Be concise and factual."
        )
        resp = requests.post(
            self.API_URL,
            headers={
                "Authorization": f"Bearer {api_key}",
                "Content-Type": "application/json",
            },
            json={
                "model": "gpt-4o-mini",
                "messages": [
                    {"role": "system", "content": system},
                    {"role": "user", "content": f"TRAVEL CONTEXT:\n{context}\n\nQUESTION:\n{question}"},
                ],
                "temperature": 0.2,
                "max_tokens": 1024,
            },
            timeout=30,
        )
        resp.raise_for_status()
        data = resp.json()
        choices = data.get("choices") or []
        if not choices:
            raise RuntimeError("OpenAI returned no choices")
        return choices[0]["message"]["content"].strip()
