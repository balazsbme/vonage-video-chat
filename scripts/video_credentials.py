#!/usr/bin/env python3

from __future__ import annotations

import base64
import json
import os
import uuid
from dataclasses import dataclass
from datetime import datetime, timezone
from pathlib import Path
from typing import Any


VALID_ROLES = {"subscriber", "publisher", "moderator"}
VALID_MEDIA_MODES = {"routed", "relayed"}
VALID_ARCHIVE_MODES = {"manual", "always"}
DEFAULT_CLIENT_TOKEN_TTL_SECONDS = 86_400


@dataclass(frozen=True)
class CredentialCheckResult:
    ok: bool
    findings: list[str]
    payload: dict[str, Any] | None = None


def parse_args(argv: list[str]) -> dict[str, str]:
    args: dict[str, str] = {}
    index = 0
    while index < len(argv):
        current = argv[index]
        if not current.startswith("--"):
            index += 1
            continue

        key = current[2:]
        next_value = argv[index + 1] if index + 1 < len(argv) else None
        if next_value is None or next_value.startswith("--"):
            args[key] = "true"
            index += 1
            continue

        args[key] = next_value
        index += 2
    return args


def normalize_enum_option(raw_value: str | None, valid_values: set[str], option_name: str, default: str) -> str:
    normalized = (raw_value or default).strip().lower()
    if normalized not in valid_values:
        expected = ", ".join(sorted(valid_values))
        raise ValueError(f'Invalid {option_name}: "{raw_value}". Expected one of: {expected}')
    return normalized


def resolve_private_key_source(raw_value: str | None) -> str | None:
    if not raw_value:
        return None
    if "BEGIN" in raw_value or "\n" in raw_value:
        return raw_value

    candidate_path = Path(raw_value).expanduser().resolve()
    if not candidate_path.exists():
        raise FileNotFoundError(f"Private key path does not exist: {candidate_path}")
    return candidate_path.read_text(encoding="utf-8")


def decode_jwt_payload(token: str) -> dict[str, Any]:
    parts = token.split(".")
    if len(parts) != 3:
        raise ValueError("Token does not look like a JWT.")

    padded = parts[1] + "=" * ((4 - (len(parts[1]) % 4)) % 4)
    return json.loads(base64.urlsafe_b64decode(padded.encode("ascii")).decode("utf-8"))


def create_vonage_video_client(application_id: str, private_key_pem: str) -> Any:
    try:
        from vonage import Auth, Vonage
    except ImportError as error:
        raise RuntimeError(
            "Vonage Python server SDK is required. Install `vonage` and `vonage-video`."
        ) from error

    return Vonage(Auth(application_id=application_id, private_key=private_key_pem)).video


def create_video_session(
    application_id: str,
    private_key_pem: str,
    media_mode: str,
    archive_mode: str,
    location: str | None = None,
) -> dict[str, Any]:
    try:
        from vonage_video import SessionOptions
    except ImportError as error:
        raise RuntimeError(
            "Vonage Python video package is required. Install `vonage-video`."
        ) from error

    options = SessionOptions(
        media_mode=media_mode,
        archive_mode=archive_mode,
        location=location,
    )

    try:
        created_session = create_vonage_video_client(application_id, private_key_pem).create_session(options)
    except Exception as error:  # noqa: BLE001
        raise RuntimeError(f"Vonage session creation via SDK failed: {error}") from error

    session_id = extract_session_id(created_session)
    return {
        "sessionId": session_id,
        "mediaMode": media_mode,
        "archiveMode": archive_mode,
        "location": location,
    }


def extract_session_id(parsed_response: Any) -> str:
    if hasattr(parsed_response, "session_id"):
        value = getattr(parsed_response, "session_id")
        if isinstance(value, str) and value:
            return value

    model_dump = getattr(parsed_response, "model_dump", None)
    if callable(model_dump):
        return extract_session_id(model_dump())

    if isinstance(parsed_response, dict):
        for key in ("sessionId", "session_id"):
            value = parsed_response.get(key)
            if isinstance(value, str) and value:
                return value

        data = parsed_response.get("data")
        if isinstance(data, list):
            for item in data:
                try:
                    return extract_session_id(item)
                except ValueError:
                    continue

    if isinstance(parsed_response, list):
        for item in parsed_response:
            try:
                return extract_session_id(item)
            except ValueError:
                continue

    raise ValueError(f"Could not find a session ID in response: {parsed_response!r}")


def build_client_token(
    application_id: str,
    private_key_pem: str,
    session_id: str,
    role: str = "publisher",
    expire_time: int | None = None,
    data: str | None = None,
    initial_layout_class_list: list[str] | None = None,
    now_seconds: int | None = None,
) -> str:
    try:
        from vonage_video import TokenOptions
    except ImportError as error:
        raise RuntimeError(
            "Vonage Python video package is required. Install `vonage-video`."
        ) from error

    now_seconds = now_seconds or int(datetime.now(tz=timezone.utc).timestamp())
    token_options_kwargs: dict[str, Any] = {
        "session_id": session_id,
        "role": role,
        "connection_data": data,
        "initial_layout_class_list": initial_layout_class_list,
        "iat": now_seconds,
        "jti": str(uuid.uuid4()),
    }
    if expire_time is not None:
        token_options_kwargs["exp"] = expire_time

    token_options = TokenOptions(
        **token_options_kwargs,
    )
    if expire_time is None:
        token_options.exp = now_seconds + DEFAULT_CLIENT_TOKEN_TTL_SECONDS
    token = create_vonage_video_client(application_id, private_key_pem).generate_client_token(token_options)
    if isinstance(token, bytes):
        return token.decode("utf-8")
    return str(token)


def read_credentials_json(raw_path: str | None) -> dict[str, Any]:
    if not raw_path:
        return {}
    resolved_path = Path(raw_path).expanduser().resolve()
    return json.loads(resolved_path.read_text(encoding="utf-8"))


def read_dotenv(path: Path) -> dict[str, str]:
    values: dict[str, str] = {}
    for raw_line in path.read_text(encoding="utf-8").splitlines():
        line = raw_line.strip()
        if not line or line.startswith("#") or "=" not in line:
            continue
        key, value = line.split("=", 1)
        values[key.strip()] = value.strip()
    return values


def write_dotenv(path: Path, values: dict[str, str]) -> None:
    content = "\n".join(f"{key}={value}" for key, value in values.items()) + "\n"
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(content, encoding="utf-8")


def basic_sanity_checks(
    application_id: str | None,
    session_id: str | None,
    token: str | None,
    private_key_source: str | None,
) -> list[str]:
    findings: list[str] = []

    if not application_id:
        findings.append("Missing application ID.")
    elif not _looks_like_application_id(application_id):
        findings.append("Application ID is not a UUID.")

    if session_id and not session_id.startswith(("1_", "2_")):
        findings.append("Session ID does not have the expected Vonage Video prefix.")

    if token:
        try:
            decode_jwt_payload(token)
        except ValueError as error:
            findings.append(str(error))

    if private_key_source and "BEGIN" not in private_key_source:
        findings.append("Private key source was not loaded as PEM content.")

    return findings


def verify_consistency(application_id: str, session_id: str, token: str) -> CredentialCheckResult:
    payload = decode_jwt_payload(token)
    findings: list[str] = []
    now_seconds = int(datetime.now(tz=timezone.utc).timestamp())

    if payload.get("application_id") != application_id:
        findings.append(
            f"Token application_id mismatch: token={payload.get('application_id')} input={application_id}"
        )

    if payload.get("session_id") != session_id:
        findings.append(
            f"Token session_id mismatch: token={payload.get('session_id')} input={session_id}"
        )

    exp = payload.get("exp")
    if isinstance(exp, (int, float)) and int(exp) <= now_seconds:
        findings.append(f"Token expired at {datetime.fromtimestamp(int(exp), tz=timezone.utc).isoformat()}")

    role = str(payload.get("role", "")).lower()
    if role and role not in VALID_ROLES:
        findings.append(f"Unexpected token role: {payload.get('role')}")

    return CredentialCheckResult(ok=not findings, findings=findings, payload=payload)


def _looks_like_application_id(application_id: str) -> bool:
    try:
        uuid.UUID(application_id)
        return True
    except ValueError:
        return False


def read_application_id(args: dict[str, str], supplied_json: dict[str, Any]) -> str | None:
    return args.get("application-id") or supplied_json.get("applicationId") or os.environ.get("VONAGE_APPLICATION_ID")


def read_session_id(args: dict[str, str], supplied_json: dict[str, Any]) -> str | None:
    return args.get("session-id") or supplied_json.get("sessionId")


def read_token(args: dict[str, str], supplied_json: dict[str, Any]) -> str | None:
    return args.get("token") or supplied_json.get("token")


def read_private_key_input(args: dict[str, str]) -> str | None:
    return (
        args.get("private-key")
        or args.get("private-key-path")
        or os.environ.get("VONAGE_PRIVATE_KEY_PATH")
        or os.environ.get("VONAGE_PRIVATE_KEY")
    )
