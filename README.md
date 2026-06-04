# Vonage Android Video Chat Take-Home

This repository contains a simple native Android video chat app built with Kotlin, Jetpack Compose, and the Vonage Video Android SDK. It connects one device into a Vonage session, publishes the local camera/microphone stream, and renders the first remote participant that joins the same session.

## Setup

### Prerequisites

Create an Application in https://dashboard.vonage.com/ and generate a private key for it.

So the following two are needed for building and setting up the Video App:
- the Vonage application ID
- the absolute path to the Vonage private key

### 1. Create the repo-root `.env`

Create a repo-root `.env` file from the checked-in example:

```bash
cp .env.example .env
```

Use the helper below yo generate a fresh session and write both values into `.env` automatically.

The app reads the application ID and session ID at build time into `BuildConfig`. The client token is intentionally not baked into the APK, so it must be pasted into the app at runtime. The `.env` file is intentionally ignored by git. 

### 2. Generate a session and token

The repo includes small Python helpers under [`scripts/`](./scripts) for server-side credential generation and validation. 
They use the official Vonage Python server SDK (`vonage` + `vonage-video`), with dependencies listed in [`scripts/requirements.txt`](./scripts/requirements.txt).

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

Install the generated debug APK from `app/build/outputs/apk/debug/`.

## How to test

1. Install the APK on two devices (the specific installation source, e.g. local file manager, must be enabled)
2. Generate the token in the same repo where the APK was built (so the Application ID and the Session ID match)
3. Enter the token on both devices and connect to the session
4. Verify that the session is live, and test the mute/unmute, etc. desired features.

## Architecture Overview

The app keeps session state in [`VideoSessionViewModel`](./app/src/main/java/com/vonage/takehome/videochat/VideoSessionViewModel.kt), which owns the Vonage `Session`, `Publisher`, and `Subscriber` objects and translates SDK callbacks into a simple UI state model. [`VideoSessionUiState`](./app/src/main/java/com/vonage/takehome/videochat/VideoSessionUiState.kt) is the single source of truth for the Compose UI, including connection labels, toast events, status detail, advanced-config visibility, and call-control state. [`MainActivity`](./app/src/main/java/com/vonage/takehome/videochat/MainActivity.kt) handles permissions, shows short Android toasts for error events, and renders the Compose surface, while the actual SDK video views are bridged into Compose with `AndroidView`. Credential shape validation lives in [`VideoSessionCredentialValidator`](./app/src/main/java/com/vonage/takehome/videochat/VideoSessionCredentialValidator.kt) so obviously bad or mismatched values are rejected before `session.connect(...)`.

## Callback Design Pattern

A key design pattern is the Callback Pattern: The [`VideoSessionViewModel`](./app/src/main/java/com/vonage/takehome/videochat/VideoSessionViewModel.kt) implements the Vonage SDK-defined interfaces, such as `Session.SessionListener` and an instance of the `VideoSessionViewModel` class is given to the Vonage SDK Session instance, using `setSessionListener(this@VideoSessionViewModel)`. This enables the Vonage SDK to callback functions of the Video App in case of events such as `onConnected`, `onStreamReceived`, etc.

## Assumptions and decisions

- The app subscribes to the first remote stream only, because the take-home asks for a simple two-person video chat.
- Session creation and token generation stay outside the Android client.
- The Vonage Application ID is treated as public client configuration; the private key is never used on-device.
- Backend development is skipped, for the demo purposes the Application ID and Session ID are baked into the APK, while the token must be manually generated using the private key with the included Python scripts.

## Known issues and limitations

- The app does not persist the edited credential fields across app restarts.
- The UI is intentionally minimal and optimized for simplicity.

## Time spent on the project

- Development, review, iterations, testing, demo: Approx 4 hours, enabled by Codex-backed OpenClaw in a local development environment on OpenNebula. See details of the setup here:
- Presentation preps: 1 hour.
