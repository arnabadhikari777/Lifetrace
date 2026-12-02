"""
PythonAnywhere WSGI file template.

Open the Web tab -> "WSGI configuration file" and REPLACE its contents with this file,
after editing the two values below.
"""
import os
import sys

# 1) Where you uploaded/unzipped the backend folder (the one that contains wsgi.py and app/)
PROJECT_HOME = "/home/YOURUSERNAME/lifetrace-ai/backend"
# 2) Secrets live in this file, outside the web-served code (see backend/.env.example)
ENV_FILE = "/home/YOURUSERNAME/lifetrace-ai/backend/.env"

if PROJECT_HOME not in sys.path:
    sys.path.insert(0, PROJECT_HOME)
os.chdir(PROJECT_HOME)
os.environ["LIFETRACE_ENV_FILE"] = ENV_FILE
os.environ.setdefault("APP_ENV", "production")

# Fails with a clear error in the error log if a required secret is missing or a placeholder.
from wsgi import application  # noqa: E402,F401
