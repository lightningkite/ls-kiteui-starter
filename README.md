# LS KiteUI Starter

A Kotlin multiplatform app: [KiteUI](https://github.com/lightningkite/kiteui) on Android, iOS and the web, with a [Lightning Server](https://github.com/lightningkite/lightning-server) backend that can deploy to AWS Lambda.

**Just copied the template?** Work through [SETUP.md](SETUP.md) first.

## Modules

| Module | Purpose |
|--------|---------|
| `shared/` | Data models shared by the app and the server |
| `server/` | Backend: endpoints, authentication, email, push notifications |
| `apps/` | The app itself, for Android, iOS and the web |
| `apps-android/`, `apps-ios/` | The Android and Xcode projects that package it |
| `integration-tests/` | Runs the app's pages against the real server in one process |
| `testing/` | Scripts that start everything for browser testing; see [testing/README.md](testing/README.md) |
| `local/` | Local database and files; gitignored |

## Running it

You need JDK 17 and the Android SDK (`ANDROID_HOME`, or `sdk.dir=...` in `local.properties`).

```bash
cp settings.example.json settings.json    # once; local-only values, gitignored after copying
./gradlew :server:dev                     # prepares the database, then serves on http://localhost:8081
./gradlew :apps:jsViteDev                 # in a second terminal: the web app on http://localhost:8941
```

Open http://localhost:8941 and sign in with any email address. The login code is printed in the server's output.

To fill the database with sample data, stop the server and run `./gradlew :server:run --args="seed"`. Then sign in as `admin@example.com`.

Android and iOS reach the server through the web app's address too, so keep both commands running. For an Android device or emulator, first run `adb reverse tcp:8941 tcp:8941`.

## Common commands

```bash
./gradlew :server:test :integration-tests:test   # tests
./gradlew :server:generateSdk                    # after changing an endpoint: updates the app's client code
./gradlew :apps:jsBundleProduction               # web app, into apps/build/dist/js/production
./gradlew :apps-android:installDebug             # Android app
./gradlew :apps:podInstall                       # iOS (macOS only); then open the workspace in apps-ios/
./gradlew :server:lambda                         # AWS Lambda package, into server/build/dist/lambda
./gradlew :apps:deployWebdefault                 # deploys the web app; configure apps/terraform/default/main.tf first
```
