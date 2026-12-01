"""Scaffold smoke test: the app factory can be imported and called."""
from app import create_app


def test_create_app():
    assert create_app() is not None
