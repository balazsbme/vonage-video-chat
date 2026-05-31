#!/usr/bin/env python3

from __future__ import annotations

import json
import sys

from video_credentials import (
    VALID_ROLES,
    basic_sanity_checks,
    build_client_token,
    create_video_session,
    normalize_enum_option,
    parse_args,
    read_application_id,
    read_credentials_json,
    read_private_key_input,
    read_session_id,
    read_token,
    resolve_private_key_source,
    verify_consistency,
)


VALID_CHECKS = {"sanity", "session", "token", "consistency", "all"}


def print_usage() -> None:
    print(
        """Usage:
  python3 verify_video_credentials.py [options]

Checks:
  --check sanity|session|token|consistency|all
                                  Default: all

Credential sources:
  --credentials-json PATH         JSON file with applicationId/sessionId/token
  --application-id APP_ID
  --session-id SESSION_ID
  --token TOKEN

Private key sources:
  --private-key /absolute/path/to/private.key
  --private-key-path /absolute/path/to/private.key

Token options:
  --role subscriber|publisher|moderator
                                  Default: publisher
  --expire-time UNIX_SECONDS      Optional token expiry override
  --data STRING                   Optional token connection data

Other:
  --json                          Print JSON only

Environment alternatives:
  VONAGE_APPLICATION_ID
  VONAGE_PRIVATE_KEY_PATH
  VONAGE_PRIVATE_KEY
""",
        file=sys.stderr,
    )


def main(argv: list[str]) -> int:
    args = parse_args(argv)
    if args.get("help") == "true" or args.get("h") == "true":
        print_usage()
        return 0

    supplied_json = read_credentials_json(args.get("credentials-json"))
    application_id = read_application_id(args, supplied_json)
    session_id = read_session_id(args, supplied_json)
    token = read_token(args, supplied_json)
    private_key_input = read_private_key_input(args)
    check = normalize_enum_option(args.get("check"), VALID_CHECKS, "check", "all")

    private_key_source = resolve_private_key_source(private_key_input) if private_key_input else None
    result: dict[str, object] = {
        "check": check,
        "input": {
            "applicationId": application_id,
            "hasSessionId": bool(session_id),
            "hasToken": bool(token),
            "hasPrivateKey": bool(private_key_input),
        },
        "sanity": None,
        "createdSession": None,
        "generatedToken": None,
        "consistency": None,
    }

    sanity_findings = basic_sanity_checks(application_id, session_id, token, private_key_source)
    result["sanity"] = {
        "ok": not any(
            finding.startswith("Missing") or "not a UUID" in finding or "does not look like a JWT" in finding
            for finding in sanity_findings
        ),
        "findings": sanity_findings,
    }

    if check in {"session", "token", "all"}:
        if not application_id or not private_key_source:
            raise ValueError("Application ID and private key are required for server-side checks.")
        result["input"]["privateKeySource"] = "[inline private key]" if "BEGIN" in private_key_source else private_key_source

    if check in {"session", "all"}:
        assert application_id is not None and private_key_source is not None
        created_session = create_video_session(
            application_id=application_id,
            private_key_pem=private_key_source,
            media_mode="routed",
            archive_mode="manual",
        )
        result["createdSession"] = created_session

    if check in {"token", "all"}:
        assert application_id is not None and private_key_source is not None
        role = normalize_enum_option(args.get("role"), VALID_ROLES, "role", "publisher")
        expire_time = int(args["expire-time"]) if args.get("expire-time") else None
        target_session_id = session_id or (
            result["createdSession"]["sessionId"] if isinstance(result["createdSession"], dict) else None
        )
        if not target_session_id:
            raise ValueError("Token generation requires a session ID or a prior session creation step.")

        generated_token = build_client_token(
            application_id=application_id,
            private_key_pem=private_key_source,
            session_id=target_session_id,
            role=role,
            expire_time=expire_time,
            data=args.get("data"),
        )
        result["generatedToken"] = {
            "sessionId": target_session_id,
            "token": generated_token,
        }

        consistency = verify_consistency(application_id, target_session_id, generated_token)
        result["consistency"] = {
            "ok": consistency.ok,
            "findings": consistency.findings,
            "payload": consistency.payload,
        }

    if check in {"consistency", "all"} and result["consistency"] is None and application_id and session_id and token:
        consistency = verify_consistency(application_id, session_id, token)
        result["consistency"] = {
            "ok": consistency.ok,
            "findings": consistency.findings,
            "payload": consistency.payload,
        }

    if args.get("json") == "true":
        sys.stdout.write(json.dumps(result, indent=2) + "\n")
        return 0

    print(json.dumps(result, indent=2))
    return 0


if __name__ == "__main__":
    try:
        raise SystemExit(main(sys.argv[1:]))
    except Exception as error:  # noqa: BLE001
        print(str(error), file=sys.stderr)
        raise SystemExit(1)
