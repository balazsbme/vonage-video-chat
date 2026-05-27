# Vonage Android Video Chat Take-Home

This repository contains the first iteration of a simple Kotlin Android app that wires the Vonage Video API Android SDK into a minimal Jetpack Compose UI.

## Scope of iteration 1

- Kotlin Android app with a standard Gradle/Android Studio project layout
- Jetpack Compose UI for manual session configuration
- Vonage/OpenTok Android SDK integration
- Session connect/disconnect flow
- Local self preview publishing path

Iteration 1 deliberately stops short of rendering remote subscribers. The goal here is a clean, maintainable base that proves session setup and local publishing.

## Credentials and security

The app expects three values at runtime:

- `API key`
- `Session ID`
- `Token`

Generate the `Session ID` and `Token` outside the app using Vonage server-side tooling or the Vonage dashboard test flow.

Do not embed the Vonage private key or any API secret in the Android application.

The private key and token-generation flow belong on a server or other trusted backend, not in the mobile client.

## Build requirements

- Android Studio Jellyfish or newer
- JDK 17
- Android SDK Platform 35
- Android SDK Build-Tools compatible with Android Gradle Plugin 8.5.x

## Running the app

1. Open the project in Android Studio.
2. Let Gradle sync and install any missing Android SDK components.
3. Run the app on a physical Android device with camera and microphone access.
4. Paste the Vonage API key, session ID, and token into the app.
5. Tap `Connect`.

If the credentials are valid and permissions are granted, the app connects to the session and publishes the local preview.

## Validation target

The intended iteration-1 validation path is:

- Gradle sync completes
- `./gradlew assembleDebug` succeeds
- A debug APK is produced under `app/build/outputs/apk/debug/`

If a local build cannot be completed in the current environment, document the blocker and keep the project build-oriented rather than hiding the issue.
