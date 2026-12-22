# Setting up a new app from the template

- [ ] **Name it.** At the bottom of `personalize.main.kts`, fill in your app name, package and root users and uncomment the call. Then run:
  ```
  kotlinc -script personalize.main.kts
  ```
  If you created the project with `init.sh`, the package is already renamed and this script won't run. Instead, set the root users in `UserEndpoints.kt`, and search for `LS KiteUI Starter`, `LSKiteUIStarter` and `ls-kiteui-starter` to replace the remaining names. The last one includes the Terraform state keys, which must be unique to your app.
- [ ] **Run it.** Follow "Running it" in [README.md](README.md), then run the tests.
- [ ] **Firebase** (push notifications). Create your own Firebase project and replace the template's credentials in:
  - `apps/src/jsMain/resources/public/firebase-messaging-sw.js` (the `firebase.initializeApp({...})` block)
  - `fcmSetup.js.kt` in `apps/src/jsMain` (the `firebaseAppOptions[...]` block and `vapidKey`)
  - `apps-android/google-services.json` (download it from the Firebase console)
  - `apps-ios/app/GoogleService-Info.plist` (download it too, and add it to the `app` target in Xcode)
- [ ] **iOS signing.** Set your development team in Xcode, unless you passed `iosTeamId` to the script.
- [ ] **Backends.** In `apiOptions.kt`, add your deployed servers to `ApiOption`. Then make them the default in `apiOptions.android.kt`, `apiOptions.ios.kt` and `apiOptions.js.kt`.
- [ ] **Deployment.** Everything is still set up for Lightning Kite's accounts. Change:
  - `deployments.kt` in `server/`: domains, Terraform state bucket, emergency contact, MongoDB Atlas organization, Grafana. Run `LkEnvPrepare` to regenerate `server/terraform/lk`.
  - `apps/terraform/default/main.tf`, and delete or change `apps/terraform/lk`.
  - `settings.example.json` is for local use only. On other hosts, generate your own `secretBasis` (`openssl rand -base64 64 | tr -d '\n'`), keep `refreshTokenCookieSecure` on, and list your real domains in `cors`.
- [ ] **Passkeys.** Set `webUrl` to your web app's URL; passkeys are bound to its domain. They work on the web as they are. For the native apps, add each app's origin to `allowedOrigins` in `UserAuth.webAuthN` (`https://<domain>` for iOS, `android:apk-key-hash:<base64url SHA-256 of the signing cert>` for Android, one per signing key) and serve `/.well-known/apple-app-site-association` and `/.well-known/assetlinks.json` from that domain. Until then, expect passkeys to fail there.
- [ ] **Store links.** Once the apps are published, add the store URL in the commented-out button in `checkAppVersion.kt`.
- [ ] **Clean up.** Delete `personalize.main.kts`, `init.sh`, this file, and the line in `README.md` that points here.
