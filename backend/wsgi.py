"""WSGI entry point for PythonAnywhere / production."""
from app import create_app

application = create_app()
