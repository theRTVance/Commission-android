# Commission (Android)

A native Android app (Kotlin, Jetpack Compose) for the Commission family chore tracker, also called Choreboard. Kids submit chores with photos, parents review and approve, and a bank tab tracks earnings, expenses and punishments. A wall-display kiosk mode is included for a shared tablet.

**This is only the Android client.** It does nothing on its own: it needs a running Commission server (Node/Express + PostgreSQL) that you host. The server is a separate project and is **not included in this repo**. The app speaks to that server's existing `/api` and cannot create accounts or data by itself.

Licensed under GPL-3.0 (see `LICENSE`). Package: `com.rtvance.commission`.

## What you need before you start
| Item | Why |
|---|---|
| A running Commission server you can reach from your phone | Everything (login, chores, bank) is served by it |
| A user account on that server | Created on the server side, not in the app |
| Android Studio (current stable) with its bundled JDK 17+ | To build. A plain JRE older than 17 will not work |
| An Android 8.0+ device (API 26+) or emulator | Tested on phones and Android 12 tablets |
| A Firebase project (free) | Needed only for push notifications; see below |
| `adb` (ships with Android Studio) | To install the APK on a device |

## Build and install
1. Clone the repo and open it in Android Studio. Let Gradle sync finish.
2. **Firebase config (required to build).** The app includes Firebase Cloud Messaging, so the build expects `app/google-services.json`.
   - Create a project at the Firebase console, add an Android app with package name `com.rtvance.commission` (or change `applicationId` in `app/build.gradle.kts` and use that instead).
   - Download `google-services.json` and place it in `app/`.
   - It is gitignored. **Never commit it**, and never post it in issues.
3. Build: `./gradlew assembleDebug` (on Windows: `gradlew.bat assembleDebug`). If the build says the Java version is too old, set `JAVA_HOME` to Android Studio's bundled JBR folder.
4. Install on a connected device with USB debugging on:
   `adb install -r app/build/outputs/apk/debug/app-debug.apk`

## First run
1. Open the app. On the setup screen enter your server address, for example `https://commission.example.com` or `192.168.1.10:3001`.
2. Use `https://` with a valid certificate whenever the server is reachable from outside your home. Plain `http://` is intended only for a server on your home network.
3. Sign in with an account that already exists on the server.
4. Android 13+ asks for notification permission; the camera permission is requested when you first attach a photo.

If the server address is wrong or unreachable you will see a "can't reach server" error. Check that the phone is on the right network (or VPN), the port is open, and the address has no typos.

## Push notifications
Notifications need **both** sides configured: the app's `google-services.json` (above) and a Firebase service-account key on your server so it can send messages. Without the server key the app still works, but pushes will not arrive. A background poll (about every 15 minutes) is available in Settings as a fallback.

## Not included / known gaps
- The server (see above).
- Passkey (WebAuthn) step-up is not supported on Android; PIN login is.
- Release signing: no keystore is provided. Debug builds work as-is; to ship a release build, create your own keystore (`*.jks` and `*.keystore` are gitignored).
- Bulk "create from photos" uses AI detection on the server and may spend that server's API credits.

## Tests
`./gradlew test` runs the unit tests. Instrumented tests (`./gradlew connectedAndroidTest`) need a device or emulator.

## Contributing
Issues and pull requests are welcome. Please keep server addresses, tokens, credentials and `google-services.json` out of anything you post. This repo is published as snapshots, so changes merged here may be re-applied upstream by the maintainer.
