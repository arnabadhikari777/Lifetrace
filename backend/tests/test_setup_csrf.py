import re
import unittest

from app import create_app
from app.extensions import db


class SetupCsrfTest(unittest.TestCase):
    def setUp(self):
        class TestConfig:
            TESTING = True
            SECRET_KEY = "test-secret"
            SQLALCHEMY_DATABASE_URI = "sqlite:///:memory:"
            SQLALCHEMY_TRACK_MODIFICATIONS = False
            SESSION_COOKIE_SECURE = False
            WTF_CSRF_ENABLED = True
            DASHBOARD_ADMIN_PASSWORD_HASH = ""

        self.app = create_app(TestConfig)
        with self.app.app_context():
            db.create_all()
        self.client = self.app.test_client()

    def tearDown(self):
        with self.app.app_context():
            db.session.remove()
            db.drop_all()

    def test_setup_form_submits_with_csrf_token(self):
        response = self.client.get("/setup")
        match = re.search(rb'name="csrf_token" value="([^"]+)"', response.data)
        self.assertIsNotNone(match)

        response = self.client.post(
            "/setup",
            data={
                "csrf_token": match.group(1).decode(),
                "username": "admin",
                "password": "a-long-test-password",
            },
        )

        self.assertEqual(response.status_code, 302)
        self.assertTrue(response.headers["Location"].endswith("/login"))


if __name__ == "__main__":
    unittest.main()
