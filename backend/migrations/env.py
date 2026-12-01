import logging
from logging.config import fileConfig
from flask import current_app
from alembic import context
from app.extensions import db

config = context.config
fileConfig(config.config_file_name)
logger = logging.getLogger("alembic.env")

def get_engine():
    return current_app.extensions["migrate"].db.get_engine()

def get_metadata():
    return db.metadata

def run_migrations_offline():
    url = config.get_main_option("sqlalchemy.url")
    context.configure(url=url, target_metadata=get_metadata(), literal_binds=True)
    with context.begin_transaction():
        context.run_migrations()

def run_migrations_online():
    def process_revision_directives(context, revision, directives):
        if getattr(config.cmd_opts, "autogenerate", False):
            script = directives[0]
            if script.upgrade_ops.is_empty():
                directives[:] = []
    conf = current_app.extensions["migrate"].configure_args
    if conf.get("process_revision_directives") is None:
        conf["process_revision_directives"] = process_revision_directives
    connectable = get_engine()
    with connectable.connect() as connection:
        context.configure(connection=connection, target_metadata=get_metadata(), **conf)
        with context.begin_transaction():
            context.run_migrations()

if context.is_offline_mode():
    run_migrations_offline()
else:
    run_migrations_online()
