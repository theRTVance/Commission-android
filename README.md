# Commission (Android)

Native Kotlin / Jetpack Compose client for the Commission (Choreboard) family chore tracker. It talks to the Commission server's existing `/api`; it does not include the server.

Licensed under GPL-3.0 (see `LICENSE`).

## Requirements
- Android 8.0+ (minSdk 26); tested on phones and Android 12 tablets
- Android Studio with its bundled JBR (JDK 17+) for building
- A running Commission server you control

## Build
1. Clone the repo and open it in Android Studio, or run `./gradlew assembleDebug`.
2. Push notifications use Firebase Cloud Messaging. Create your own Firebase project, register the app id `com.rtvance.commission` (or change `applicationId`), and put your `google-services.json` in `app/`. It is gitignored; never commit it.
3. Install: `adb install -r app/build/outputs/apk/debug/app-debug.apk`

## First run
Enter your server address (for example `https://your.domain` or `192.168.1.10:3001`) on the setup screen, then sign in.

## Tests
`./gradlew test`

## Contributing
Issues and pull requests are welcome. Please do not include server addresses, credentials, or `google-services.json` in anything you post.
