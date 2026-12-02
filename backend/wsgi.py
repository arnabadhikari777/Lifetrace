"""WSGI entry point (PythonAnywhere / any WSGI server).

Production mode is the default and refuses to start without real secrets.
PythonAnywhere: see deploy/pythonanywhere_wsgi.py and docs/PYTHONANYWHERE_DEPLOYMENT.md
"""
from app import create_app

application = create_app()
