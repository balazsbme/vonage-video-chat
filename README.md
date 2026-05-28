# Vonage Android Video Chat Take-Home

This repository contains the first iteration of a simple Kotlin Android app that wires the Vonage Video API Android SDK into a minimal Jetpack Compose UI.

## Scope of iteration 1

- Kotlin Android app with a standard Gradle/Android Studio project layout
- Jetpack Compose UI for editable session configuration
- Vonage/OpenTok Android SDK integration
- Session connect/disconnect flow
- Local self preview publishing path
- Single remote subscriber rendering path

The goal here is a clean, maintainable base that proves session setup, local publishing, and a minimal one-subscriber remote render path.

## Credentials and security

The app expects three values at runtime:

- `Application ID`
- `Session ID`
- `Token`

The Android SDK `Session.Builder(context, apiKey, sessionId)` parameter name is legacy OpenTok naming. When you use a Vonage application instead of an older OpenTok project, pass the Vonage application UUID in that slot.

This repo currently ships with baked-in demo defaults for local testing:

- `Application ID`: `83e598aa-d225-48be-8296-e131a64839ca`
- A matching `Session ID`
- A matching `Token`

Those values remain editable in the UI, but they should be treated as demo-only convenience defaults.

Generate real `Session ID` and `Token` values outside the app using Vonage server-side tooling or the Vonage dashboard test flow.

When you are using the Vonage application-ID flow shown here, the Android client does not use a legacy OpenTok API key. The `Session.Builder(context, apiKey, sessionId)` argument name is historical SDK naming only, and this app passes the Vonage application UUID in that slot.

Do not embed the Vonage private key or any API secret in the Android application.

The private key and token-generation flow belong on a server or other trusted backend, not in the mobile client.

## Server-side verification workflow

This repo includes two small Node helpers under [`scripts/`](./scripts):

- [`generate-video-session.js`](./scripts/generate-video-session.js)
  Creates a fresh Vonage Video session and generates a client token for it.
- [`verify-video-credentials.js`](./scripts/verify-video-credentials.js)
  Verifies the basic credential shape, can create a session only, can generate a token only, and can confirm that `applicationId`, `sessionId`, and `token` all agree.

They depend on the current Vonage Node packages:

- `@vonage/auth`
- `@vonage/video`

Install them locally when you need the script:

```bash
cd scripts
npm install
```

Run it with either flags or environment variables:

```bash
cd scripts
npm run generate-session -- \
  --application-id "$VONAGE_APPLICATION_ID" \
  --private-key /absolute/path/to/private.key \
  --json
```

Equivalent environment-variable usage:

```bash
cd scripts
VONAGE_APPLICATION_ID="your-application-id" \
VONAGE_PRIVATE_KEY_PATH="/absolute/path/to/private.key" \
npm run generate-session -- --json
```

### Step-by-step checks

1. Basic sanity and consistency for an existing credential set:

```bash
cd scripts
npm run verify-credentials -- \
  --check consistency \
  --credentials-json /absolute/path/to/vonage-session.json
```

2. Session creation only, to prove the application ID + private key path work:

```bash
cd scripts
VONAGE_APPLICATION_ID="your-application-id" \
VONAGE_PRIVATE_KEY_PATH="/absolute/path/to/private.key" \
npm run verify-credentials -- --check session
```

3. Token generation only, against an existing session ID:

```bash
cd scripts
VONAGE_APPLICATION_ID="your-application-id" \
VONAGE_PRIVATE_KEY_PATH="/absolute/path/to/private.key" \
npm run verify-credentials -- \
  --check token \
  --session-id "your-session-id"
```

4. End-to-end local probe:

```bash
cd scripts
VONAGE_APPLICATION_ID="your-application-id" \
VONAGE_PRIVATE_KEY_PATH="/absolute/path/to/private.key" \
npm run verify-credentials -- --check all --json
```

This last command does four things locally without involving Android:

- validates that the application ID looks like a Vonage application UUID
- creates a fresh session using the server SDK
- generates a token using the same server credentials
- decodes the token payload and verifies that `application_id` and `session_id` match

The private key is intentionally not stored in this repository. `.gitignore` excludes common local script secrets such as `scripts/*.pem` and `scripts/.env`.

## Android-specific notes

Vonage's current session guide uses the application ID, session ID, and token triple when initializing the Android `Session.Builder(...)` client flow. See the current guide: <https://developer.vonage.com/en/video/guides/joining-session>

Current Vonage best-practice docs also explicitly treat the application ID as public, and keep session creation plus token generation on the server side only. See: <https://developer.vonage.com/en/video/video-best-practices>

This app now does a local preflight before calling `session.connect(token)`:

- validates that the application ID looks like a UUID
- validates that the token decodes as JWT
- checks that token `application_id` matches the application ID field
- checks that token `session_id` matches the session ID field
- rejects expired tokens
- rejects `subscriber` tokens, because this app always tries to publish the local camera preview

If Android still reports a session error after those checks pass, the next thing to trust is the server-side script output, not the mobile UI. Prove session creation and token generation in `scripts/` first, then retry with those exact values in the app.

## Build requirements

- Android Studio Jellyfish or newer
- JDK 17
- Android SDK Platform 34
- Android SDK Build-Tools 34.x or newer

## Running the app

1. Open the project in Android Studio.
2. Let Gradle sync and install any missing Android SDK components.
3. Run the app on a physical Android device with camera and microphone access.
4. Review or edit the default Vonage application ID, session ID, and token in the app.
5. Tap `Connect`.

If the credentials are valid and permissions are granted, the app connects to the session, publishes the local preview, and subscribes to the first remote stream it receives.

## Validation target

The intended iteration-1 validation path is:

- Gradle sync completes
- `./gradlew assembleDebug` succeeds
- A debug APK is produced under `app/build/outputs/apk/debug/`

If a local build cannot be completed in the current environment, document the blocker and keep the project build-oriented rather than hiding the issue.
