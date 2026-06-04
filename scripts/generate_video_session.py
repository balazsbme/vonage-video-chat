#!/usr/bin/env python3

from __future__ import annotations

import json
import sys
from pathlib import Path

from video_credentials import (
    VALID_ARCHIVE_MODES,
    VALID_MEDIA_MODES,
    build_client_token,
    normalize_enum_option,
    parse_args,
    read_application_id,
    read_private_key_input,
    write_dotenv,
    resolve_private_key_source,
    create_video_session,
)


def print_usage() -> None:
    print(
        """Usage:
  python3 generate_video_session.py --application-id APP_ID --private-key /absolute/path/to/private.key [options]

Environment alternatives:
  VONAGE_APPLICATION_ID
  VONAGE_PRIVATE_KEY_PATH
  VONAGE_PRIVATE_KEY

Options:
  --media-mode routed|relayed       Default: routed
  --archive-mode manual|always      Default: manual
  --role subscriber|publisher|moderator
                                    Default: publisher
  --write-env                       Persist application/session IDs into repo-root .env
  --env-file /absolute/path/to/.env Default: repo-root .env when --write-env is set
  --expire-time UNIX_SECONDS        Optional token expiry override
  --data STRING                     Optional token connection data
  --json                            Print JSON only
""",
        file=sys.stderr,
    )


def main(argv: list[str]) -> int:
    args = parse_args(argv)
    if args.get("help") == "true" or args.get("h") == "true":
        print_usage()
        return 0

    application_id = read_application_id(args, {})
    private_key_input = read_private_key_input(args)
    if not application_id or not private_key_input:
        print_usage()
        raise ValueError("Both application ID and private key input are required.")

    private_key_pem = resolve_private_key_source(private_key_input)
    assert private_key_pem is not None

    media_mode = normalize_enum_option(args.get("media-mode"), VALID_MEDIA_MODES, "media mode", "routed")
    archive_mode = normalize_enum_option(args.get("archive-mode"), VALID_ARCHIVE_MODES, "archive mode", "manual")
    role = normalize_enum_option(args.get("role"), {"subscriber", "publisher", "moderator"}, "role", "publisher")
    expire_time = int(args["expire-time"]) if args.get("expire-time") else None
    connection_data = args.get("data")

    session = create_video_session(
        application_id=application_id,
        private_key_pem=private_key_pem,
        media_mode=media_mode,
        archive_mode=archive_mode,
    )
    token = build_client_token(
        application_id=application_id,
        private_key_pem=private_key_pem,
        session_id=session["sessionId"],
        role=role,
        expire_time=expire_time,
        data=connection_data,
    )

    output = {
        "applicationId": application_id,
        "sessionId": session["sessionId"],
        "token": token,
        "mediaMode": session["mediaMode"],
        "archiveMode": session["archiveMode"],
        "location": session["location"],
    }

    env_path: Path | None = None
    if args.get("write-env") == "true":
        script_dir = Path(__file__).resolve().parent
        default_env_path = script_dir.parent / ".env"
        env_path = Path(args.get("env-file", str(default_env_path))).expanduser().resolve()
        write_dotenv(
            env_path,
            {
                "VONAGE_APPLICATION_ID": application_id,
                "VONAGE_SESSION_ID": session["sessionId"],
            },
        )
        output["envFile"] = str(env_path)

    if args.get("json") == "true":
        sys.stdout.write(json.dumps(output, indent=2) + "\n")
        return 0

    print("Vonage Video credentials generated successfully.\n")
    print(f"applicationId: {output['applicationId']}")
    print(f"sessionId: {output['sessionId']}")
    print(f"token: {output['token']}")
    print(f"mediaMode: {output['mediaMode']}")
    print(f"archiveMode: {output['archiveMode']}")
    print(f"location: {output['location']}")
    if env_path is not None:
        print(f"envFile: {env_path}")
    return 0


if __name__ == "__main__":
    try:
        raise SystemExit(main(sys.argv[1:]))
    except Exception as error:  # noqa: BLE001
        print(str(error), file=sys.stderr)
        raise SystemExit(1)
