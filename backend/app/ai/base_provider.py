"""Abstract AI provider interface."""
from abc import ABC, abstractmethod


class BaseAiProvider(ABC):
    @abstractmethod
    def generate(self, question: str, context: str) -> str:
        """Generate an answer given the user question and structured travel context."""
        raise NotImplementedError
