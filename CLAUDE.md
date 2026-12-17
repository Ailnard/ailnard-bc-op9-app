# Ailnard Bikecomputer

Android app (Kotlin, Jetpack Compose) for the owner's OnePlus 9 Pro.
Package `io.github.ailnard.bikecomputer` — permanent, never change it.

## How changes ship

- Every push to `main` that touches more than Markdown runs
  `.github/workflows/release.yml`: it builds both flavors, publishes a GitHub
  release `v1.0.<run number>` and uploads the Play bundle to the Google Play
  **internal testing** track. The owner gets it as a Play Store update a few
  minutes later. No manual approval step.
- The owner works from the Claude phone app: commit and push directly to
  `main` unless asked otherwise. Only push code that builds.
- versionCode = GitHub run number (set in `app/build.gradle.kts`), so never
  hardcode versions.

## Flavors

- `play` (what the owner uses): no self-update code, no install permissions —
  Play policy forbids self-updating apps.
- `github`: sideload APK with its own OTA updater (`app/src/github/...`,
  GitHub Releases API). Fallback only.
- Shared code lives in `app/src/main`. Flavor-specific code goes into a class
  with the same API in both `app/src/github` and `app/src/play`
  (see `OtaController`).

## Building locally

Needs the Android SDK (platform 36). Release signing reads env vars
`SIGNING_STORE_FILE` and `SIGNING_PASSWORD` (key alias `op9app`); without them
build debug instead: `./gradlew assembleGithubDebug assemblePlayDebug`.

## Secrets (GitHub Actions) — never commit key material

`SIGNING_KEYSTORE_BASE64`, `SIGNING_PASSWORD` (upload/signing key),
`PLAY_SERVICE_ACCOUNT_JSON` (Play Console service account).

## Conventions

- UI text in German.
- minSdk 26, targetSdk 36 (Google Play requirement).
