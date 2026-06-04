from __future__ import annotations

import unittest
from pathlib import Path
from unittest.mock import patch

from video_credentials import (
    DEFAULT_CLIENT_TOKEN_TTL_SECONDS,
    build_client_token,
    create_video_session,
    decode_jwt_payload,
    extract_session_id,
    read_dotenv,
    resolve_private_key_source,
    verify_consistency,
    write_dotenv,
)


class VideoCredentialsTests(unittest.TestCase):

    @classmethod
    def setUpClass(cls) -> None:
        from cryptography.hazmat.primitives import serialization
        from cryptography.hazmat.primitives.asymmetric import rsa

        private_key = rsa.generate_private_key(public_exponent=65537, key_size=2048)
        cls.fixture_private_key = private_key.private_bytes(
            encoding=serialization.Encoding.PEM,
            format=serialization.PrivateFormat.PKCS8,
            encryption_algorithm=serialization.NoEncryption(),
        ).decode("utf-8")

    def test_build_client_token_contains_expected_claims(self) -> None:
        token = build_client_token(
            application_id="00000000-0000-4000-8000-000000000001",
            private_key_pem=self.fixture_private_key,
            session_id="1_MX4x",
            role="moderator",
            data="name=alice",
            now_seconds=1_700_000_000,
        )
        payload = decode_jwt_payload(token)

        self.assertEqual(payload["application_id"], "00000000-0000-4000-8000-000000000001")
        self.assertEqual(payload["session_id"], "1_MX4x")
        self.assertEqual(payload["role"], "moderator")
        self.assertEqual(payload["connection_data"], "name=alice")
        self.assertEqual(payload["scope"], "session.connect")
        self.assertEqual(payload["iat"], 1_700_000_000)
        self.assertEqual(payload["exp"], 1_700_000_000 + DEFAULT_CLIENT_TOKEN_TTL_SECONDS)

    def test_create_video_session_uses_sdk_surface(self) -> None:
        fake_session = type("FakeSession", (), {"session_id": "2_MX40"})()
        fake_video = type("FakeVideo", (), {"create_session": lambda _self, options: fake_session})()

        with patch("video_credentials.create_vonage_video_client", return_value=fake_video), patch(
            "vonage_video.SessionOptions"
        ) as session_options:
            session_options.return_value = object()
            result = create_video_session(
                application_id="00000000-0000-4000-8000-000000000001",
                private_key_pem=self.fixture_private_key,
                media_mode="routed",
                archive_mode="manual",
                location="203.0.113.10",
            )

        session_options.assert_called_once_with(
            media_mode="routed",
            archive_mode="manual",
            location="203.0.113.10",
        )
        self.assertEqual(
            result,
            {
                "sessionId": "2_MX40",
                "mediaMode": "routed",
                "archiveMode": "manual",
                "location": "203.0.113.10",
            },
        )

    def test_verify_consistency_reports_mismatches(self) -> None:
        token = build_client_token(
            application_id="00000000-0000-4000-8000-000000000001",
            private_key_pem=self.fixture_private_key,
            session_id="1_MX4x",
            now_seconds=1_700_000_000,
        )

        result = verify_consistency("00000000-0000-4000-8000-000000000999", "1_MX4y", token)

        self.assertFalse(result.ok)
        self.assertTrue(any("application_id mismatch" in finding for finding in result.findings))
        self.assertTrue(any("session_id mismatch" in finding for finding in result.findings))

    def test_extract_session_id_accepts_sdk_response_shape(self) -> None:
        parsed = {"data": [{"session_id": "2_MX40"}]}
        self.assertEqual(extract_session_id(parsed), "2_MX40")

    def test_resolve_private_key_source_reads_file(self) -> None:
        tmp_dir = Path(self.id().replace(".", "_"))
        tmp_dir.mkdir(exist_ok=True)
        try:
            key_path = tmp_dir / "private.key"
            key_path.write_text(self.fixture_private_key, encoding="utf-8")
            self.assertEqual(resolve_private_key_source(str(key_path)), self.fixture_private_key)
        finally:
            if key_path.exists():
                key_path.unlink()
            if tmp_dir.exists():
                tmp_dir.rmdir()

    def test_write_dotenv_round_trips(self) -> None:
        tmp_dir = Path(self.id().replace(".", "_"))
        tmp_dir.mkdir(exist_ok=True)
        try:
            env_path = tmp_dir / ".env"
            values = {
                "VONAGE_APPLICATION_ID": "00000000-0000-4000-8000-000000000001",
                "VONAGE_SESSION_ID": "1_MX4x",
            }
            write_dotenv(env_path, values)
            self.assertEqual(read_dotenv(env_path), values)
        finally:
            if env_path.exists():
                env_path.unlink()
            if tmp_dir.exists():
                tmp_dir.rmdir()
