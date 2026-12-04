# Native Android Migration — Applications

## Goal

Replace the current iframe-based Applications Android wrapper with a genuinely native Android application. The GitHub Pages /applications/ site remains the browser/PWA version and is not modified by this migration.

The APK must eventually provide the same user-facing projects, accounts, data, rewards, and workflows without loading remote project pages in iframes or WebViews.

## Verified baseline (2026-12-04)

- The Android launcher currently loads https://seemsfunny21.github.io/applications/ in HomeActivity.
- The Applications web launcher dynamically creates remote iframes for projects and games.
- The launcher has 12 standalone project entries plus the Games hub, which contains 25 games.
- The Android code already contains a native Health Connect implementation, encrypted Activity member token storage, a local measurement store, WorkManager sync, and an Android APK updater.
- DashboardActivity displays the separate local Activity dashboard from bundled HTML assets, but it is still a WebView.
- The current Android project therefore provides a native host and selected Android integrations; it is not yet a native implementation of the Applications projects.
- Existing Android UI and GitHub Pages workflows are in .github/workflows/android-apk.yml and .github/workflows/pages.yml.

## Non-negotiable compatibility requirements

1. Keep the GitHub Pages /applications/ site and all project repositories operational and independent.
2. Do not change production Supabase schemas, authentication, member IDs, reward rules, or existing records as part of UI migration.
3. Preserve the existing package ID gr.seemsfunny.applications, signing key, update channel, and release URL so upgrades install over the current APK.
4. Do not remove the Health Connect bridge, encrypted token, local history, or background sync until their responsibilities have been migrated and verified.
5. The final APK must not use remote project iframes or remote project WebViews as its application UI.
6. Reuse existing backend contracts where possible. Any necessary contract change must be backward-compatible and tested against the browser version.
7. Keep each migration isolated and testable. Do not migrate all projects in one unreviewable change.

## Target architecture

- Native application shell: Android-native launcher, navigation, back handling, lifecycle, theme, permissions, notifications, and settings.
- Shared domain/data layer: typed models, authentication/session handling, Supabase/API clients, offline/cache policy, rewards and profile contracts.
- Feature modules: one native feature per existing project, with clear boundaries and independent tests.
- Platform integrations: Health Connect, location/GPS, notifications, file access, background work, and secure local storage.
- Browser version: existing HTML/JS/PWA projects remain served by GitHub Pages and retain their current URLs and behavior.

The implementation technology should be Kotlin with native Android UI (Jetpack Compose is the preferred default for new screens). Existing Kotlin platform code can be retained and refactored where it is sound. Existing JavaScript business logic may be used as a migration reference, but not embedded in a WebView as the final UI.

## Migration sequence

### Phase 0 — Baseline and contract inventory
- Inventory all 13 application tiles and all 25 games.
- Map each project's screens, user actions, API/Supabase calls, local storage, notifications, permissions, and external integrations.
- Record current repository/branch and workflow health.
- Identify shared authentication and data contracts before implementing feature screens.
- Capture regression scenarios from the current browser versions.

### Phase 1 — Native foundation
- Build the native launcher and navigation shell.
- Add shared theme/components, lifecycle-safe navigation, error/loading states, and accessibility behavior.
- Add shared API/session infrastructure without changing backend contracts.
- Add automated tests for navigation, session persistence, network errors, and app update compatibility.
- Remove remote iframe loading only after native feature replacements are ready; do not leave users with a partially functional launcher.

### Phase 2 — Feature-by-feature migration
For each project:
1. Map its complete behavior and backend contract.
2. Implement native screens and interactions.
3. Connect the existing backend without schema or reward-rule changes.
4. Add unit/UI/integration tests.
5. Compare behavior and data against the browser version.
6. Mark the feature complete only after real-device verification.

Recommended order: establish the shell and shared services first; then migrate a relatively self-contained project as a pilot; then migrate the larger and platform-sensitive projects (including Voltes/Health Connect, GPS, and notifications); migrate the remaining projects and games in controlled groups.

### Phase 3 — Native platform integrations
- Integrate Health Connect directly into the Voltes feature and request permissions contextually.
- Integrate GPS/location with explicit runtime permission and lifecycle handling.
- Implement notifications/background work using Android-native APIs.
- Preserve the existing secure member-token and daily-step sync contract until a tested replacement is in place.

### Phase 4 — Release and acceptance
- Build signed APKs using the existing permanent signing configuration.
- Preserve package ID, signing certificate, update URL, and automatic update behavior.
- Run CI tests and install/upgrade tests on a real Android device.
- Verify every project, login, persistence, rewards, notifications, GPS, Health Connect, and app switching.
- Keep the GitHub Pages version available throughout rollout.

## Definition of done

The migration is complete only when all current Applications projects and games are implemented natively, no project UI depends on remote iframes/WebViews, shared accounts and data remain compatible, platform permissions work on a real device, and the signed APK passes upgrade and regression tests.

## Current status

- [x] Baseline repository and Android entry-point inspected.
- [x] Confirmed current APK still loads the web Applications hub and remote iframes.
- [x] Confirmed existing native Health Connect and secure sync components.
- [ ] Full project/API/permission inventory.
- [ ] Native shell implementation.
- [ ] Feature migrations and device verification.