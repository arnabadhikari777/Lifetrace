"""Flask extensions – shared instances initialised in the application factory."""
from flask_sqlalchemy import SQLAlchemy
from flask_migrate import Migrate
from flask_limiter import Limiter
from flask_limiter.util import get_remote_address

db = SQLAlchemy()
migrate = Migrate()
# Storage URI and default limits come from app.config (RATELIMIT_STORAGE_URI / RATELIMIT_DEFAULT).
limiter = Limiter(key_func=get_remote_address)
