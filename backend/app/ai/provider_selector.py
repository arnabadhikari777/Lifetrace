"""Select AI provider by name."""
from app.ai.gemini_provider import GeminiProvider
from app.ai.openai_provider import OpenAiProvider
from app.ai.base_provider import BaseAiProvider


def get_provider(name: str) -> BaseAiProvider | None:
    name = (name or "").lower().strip()
    if name == "gemini":
        return GeminiProvider()
    if name in ("openai", "open_ai"):
        return OpenAiProvider()
    return None
