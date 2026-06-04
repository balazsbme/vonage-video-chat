# Vonage Android Video Chat Take-Home

This repository contains a simple native Android video chat app built with Kotlin, Jetpack Compose, and the Vonage Video Android SDK. It connects one device into a Vonage session, publishes the local camera/microphone stream, and renders the first remote participant that joins the same session.

## Features

- Join a Vonage Video session with application ID, session ID, and token
- Display the local camera preview
- Display the first remote participant stream
- Mute and unmute the local microphone during a call
- Enable and disable the local camera during a call
- End the call cleanly from the UI
- Show connection, reconnection, disconnection, permission, and credential validation states

## Setup

### Tooling conventions

- Gradle versions and dependency coordinates are centralized in [`gradle/libs.versions.toml`](./gradle/libs.versions.toml), matching the version-catalog style used in the current Vonage Android sample repo.
- The Android client now depends on `com.vonage:client-sdk-video`, which is the current Vonage Maven coordinate used by the reference samples. The runtime SDK APIs used by this app remain the same.
- Secret handling is unchanged: the app still reads only application/session IDs from `.env` at build time, and the token still has to be supplied at runtime.

### 1. Create the repo-root `.env`

Create a repo-root `.env` file from the checked-in example:

```bash
cp .env.example .env
```

You can either fill it manually with values generated elsewhere:

```dotenv
VONAGE_APPLICATION_ID=your-vonage-application-id
VONAGE_SESSION_ID=your-session-id
```

or let the helper below generate a fresh session and write both values into `.env` automatically.

The app reads the application ID and session ID at build time into `BuildConfig`. The client token is intentionally not baked into the APK, so it must be pasted into the app at runtime. The `.env` file is intentionally ignored by git. Keep token generation on a trusted backend, and do not commit your Vonage private key or any server-side signing secret.

If you prefer, you can leave `.env` blank and paste the three values directly into the app UI at runtime.

### 2. Generate a session and token

This repo includes small Python helpers under [`scripts/`](./scripts) for server-side credential generation and validation. They now use the official Vonage Python server SDK (`vonage` + `vonage-video`), with dependencies listed in [`scripts/requirements.txt`](./scripts/requirements.txt).

On a fresh Ubuntu 24.04 machine, install the Python venv support first:

```bash
sudo apt-get update
sudo apt-get install -y python3.12-venv
```

Install the Python helper dependencies first:

```bash
python3 -m venv .venv
. .venv/bin/activate
pip install -r scripts/requirements.txt
```

Create a fresh session and token, and write the generated application/session IDs into the repo-root `.env` automatically:

```bash
cd scripts
VONAGE_APPLICATION_ID="your-application-id" \
VONAGE_PRIVATE_KEY_PATH="/absolute/path/to/private.key" \
python3 generate_video_session.py --write-env --json
```

That command is sufficient if the only secrets you start with are:

- the Vonage application ID
- the absolute path to the Vonage private key

It generates a new session, writes `VONAGE_APPLICATION_ID` and `VONAGE_SESSION_ID` into `.env`, and prints a client token to paste into the app UI at runtime.

Generate a fresh token for the existing session already stored in the repo-root `.env`:

```bash
cd scripts
VONAGE_PRIVATE_KEY_PATH="/absolute/path/to/private.key" \
python3 generate_token_for_env_session.py --json
```

Validate an existing credential set:

```bash
cd scripts
VONAGE_APPLICATION_ID="your-application-id" \
VONAGE_PRIVATE_KEY_PATH="/absolute/path/to/private.key" \
python3 verify_video_credentials.py --check all --json
```

### 3. Build and run

Requirements:

- Android Studio Jellyfish or newer
- JDK 17
- Android SDK Platform 34
- Android SDK Build-Tools 34.x or newer
- Physical Android device recommended for camera/microphone testing

For a headless Ubuntu 24.04 environment, the following setup is sufficient:

```bash
sudo apt-get update
sudo apt-get install -y python3.12-venv openjdk-17-jdk unzip wget

mkdir -p "$HOME/android-sdk/cmdline-tools"
cd /tmp
wget -O commandlinetools-linux.zip https://dl.google.com/android/repository/commandlinetools-linux-11076708_latest.zip
unzip -q commandlinetools-linux.zip
rm -rf "$HOME/android-sdk/cmdline-tools/latest"
mv cmdline-tools "$HOME/android-sdk/cmdline-tools/latest"

export ANDROID_HOME="$HOME/android-sdk"
export ANDROID_SDK_ROOT="$HOME/android-sdk"
export JAVA_HOME="/usr/lib/jvm/java-17-openjdk-amd64"
export PATH="$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools:$PATH"

yes | sdkmanager --licenses
sdkmanager "platform-tools" "platforms;android-34" "build-tools;34.0.0"
```

You do **not** need to install Gradle separately. The checked-in Gradle wrapper (`./gradlew`) downloads and uses the pinned Gradle version for this project.

Build the debug APK:

```bash
export JAVA_HOME="/usr/lib/jvm/java-17-openjdk-amd64"
export ANDROID_HOME="$HOME/android-sdk"
export ANDROID_SDK_ROOT="$HOME/android-sdk"
./gradlew assembleDebug
```

Run local JVM tests:

```bash
./gradlew testDebugUnitTest
```

Run the app from Android Studio or install the generated debug APK from `app/build/outputs/apk/debug/`.

## How to test

### Single-device sanity check

1. Build and launch the app.
2. Grant camera and microphone permissions.
3. Confirm the local preview appears after tapping `Connect`.
4. Tap `Mute` and confirm the button changes to `Unmute`.
5. Tap `Video Off` and confirm the local preview stops publishing video.
6. Tap `Video On` and confirm video publishing resumes.
7. Tap `End Call` and confirm the status changes to `Call ended`.

### Two-device call validation

1. Install the same build on two devices.
2. Use the same application ID and session ID on both devices.
3. Generate a valid publisher token for each device.
4. Connect device A and verify its local preview appears.
5. Connect device B and verify each device shows the other participant on the main stage while its own camera remains in the smaller corner overlay.
6. Mute or disable video on one device and verify the call remains connected.
7. End the call on one device and verify the other device shows a remote participant disconnect message.

## Architecture Overview

The app keeps session state in [`VideoSessionViewModel`](./app/src/main/java/com/vonage/takehome/videochat/VideoSessionViewModel.kt), which owns the Vonage `Session`, `Publisher`, and `Subscriber` objects and translates SDK callbacks into a simple UI state model. [`VideoSessionUiState`](./app/src/main/java/com/vonage/takehome/videochat/VideoSessionUiState.kt) is the single source of truth for the Compose UI, including connection labels, toast events, status detail, advanced-config visibility, and call-control state. [`MainActivity`](./app/src/main/java/com/vonage/takehome/videochat/MainActivity.kt) handles permissions, shows short Android toasts for error events, and renders the Compose surface, while the actual SDK video views are bridged into Compose with `AndroidView`. Credential shape validation lives in [`VideoSessionCredentialValidator`](./app/src/main/java/com/vonage/takehome/videochat/VideoSessionCredentialValidator.kt) so obviously bad or mismatched values are rejected before `session.connect(...)`.

## Assumptions and decisions

- The app subscribes to the first remote stream only, because the take-home asks for a simple two-person video chat.
- Session creation and token generation stay outside the Android client.
- The Vonage application ID is treated as public client configuration; the private key is never used on-device.
- The app fails fast on mismatched or expired credentials before attempting to connect.
- Tooling alignment intentionally stops short of copying the reference sample's activity-centric architecture or moving token generation into the APK.

## Known issues and limitations

- Full two-device validation has not yet been completed in this repository state.
- The app does not yet persist the edited credential fields across app restarts.
- The UI is intentionally minimal and optimized for clarity over production polish.
