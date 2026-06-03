#!/usr/bin/env python3

from __future__ import annotations

import json
import sys
from pathlib import Path

from video_credentials import (
    VALID_ROLES,
    build_client_token,
    normalize_enum_option,
    parse_args,
    read_private_key_input,
    resolve_private_key_source,
)


def print_usage() -> None:
    print(
        """Usage:
  python3 generate_token_for_env_session.py [options]

Reads VONAGE_APPLICATION_ID and VONAGE_SESSION_ID from the repo-root .env file,
then generates a fresh client token for that existing session.

Private key sources:
  --private-key /absolute/path/to/private.key
  --private-key-path /absolute/path/to/private.key

Environment alternatives:
  VONAGE_PRIVATE_KEY_PATH
  VONAGE_PRIVATE_KEY

Options:
  --env-file /absolute/path/to/.env     Default: repo-root .env
  --role subscriber|publisher|moderator Default: publisher
  --expire-time UNIX_SECONDS            Optional token expiry override
  --data STRING                         Optional token connection data
  --json                                Print JSON only
""",
        file=sys.stderr,
    )


def read_dotenv(path: Path) -> dict[str, str]:
    values: dict[str, str] = {}
    for raw_line in path.read_text(encoding="utf-8").splitlines():
        line = raw_line.strip()
        if not line or line.startswith("#") or "=" not in line:
            continue
        key, value = line.split("=", 1)
        values[key.strip()] = value.strip()
    return values


def main(argv: list[str]) -> int:
    args = parse_args(argv)
    if args.get("help") == "true" or args.get("h") == "true":
        print_usage()
        return 0

    script_dir = Path(__file__).resolve().parent
    default_env_path = script_dir.parent / ".env"
    env_path = Path(args.get("env-file", str(default_env_path))).expanduser().resolve()
    if not env_path.exists():
        print_usage()
        raise FileNotFoundError(f".env file does not exist: {env_path}")

    env_values = read_dotenv(env_path)
    application_id = env_values.get("VONAGE_APPLICATION_ID")
    session_id = env_values.get("VONAGE_SESSION_ID")
    if not application_id or not session_id:
        raise ValueError(f"{env_path} must define VONAGE_APPLICATION_ID and VONAGE_SESSION_ID.")

    private_key_input = read_private_key_input(args)
    if not private_key_input:
        print_usage()
        raise ValueError("A private key input is required.")
    private_key_pem = resolve_private_key_source(private_key_input)
    assert private_key_pem is not None

    role = normalize_enum_option(args.get("role"), VALID_ROLES, "role", "publisher")
    expire_time = int(args["expire-time"]) if args.get("expire-time") else None
    connection_data = args.get("data")

    token = build_client_token(
        application_id=application_id,
        private_key_pem=private_key_pem,
        session_id=session_id,
        role=role,
        expire_time=expire_time,
        data=connection_data,
    )

    output = {
        "applicationId": application_id,
        "sessionId": session_id,
        "token": token,
        "role": role,
        "envFile": str(env_path),
    }

    if args.get("json") == "true":
        sys.stdout.write(json.dumps(output, indent=2) + "\n")
        return 0

    print("Vonage token generated successfully for the existing .env session.\n")
    print(f"applicationId: {output['applicationId']}")
    print(f"sessionId: {output['sessionId']}")
    print(f"role: {output['role']}")
    print(f"envFile: {output['envFile']}")
    print(f"token: {output['token']}")
    return 0


if __name__ == "__main__":
    try:
        raise SystemExit(main(sys.argv[1:]))
    except Exception as error:  # noqa: BLE001
        print(str(error), file=sys.stderr)
        raise SystemExit(1)
