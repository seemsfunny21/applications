# seemsfunny Android (private test)

This project wraps the existing Applications website without modifying the browser/PWA projects.
The Activity tile is routed to the native Health Connect module copied from the Activity Android project.

## Build
Run `gradle :app:assembleDebug` from this directory with JDK 17 and Android SDK 36.

The APK is a private test build. Do not publish it on the Applications website until the full device test plan passes.

## Known test requirements
- Sign in to each existing web application inside the APK once; Android WebView has its own cookies/storage and does not inherit Chrome's logged-in sessions.
- Verify every iframe-based app, forms, uploads, navigation, external links, and persistent login.
- Verify Health Connect permissions, Activity pairing from Voltes, and WorkManager background sync.
- Android WebView does not provide Chrome's Web Push implementation. Existing browser push notifications must be validated separately; native push parity is not claimed by this first build.
