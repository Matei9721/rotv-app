# Changelog

## Unreleased

- Start embedded channels through their player API to avoid intermittent native-HLS startup failures.
- Test the bundled autoplay JavaScript, including player initialization and pause/resume.
- Rewrite the application, tests, and Gradle scripts in readable Kotlin, with a learning guide.
- Preserve the nine remote-control cases and add catalogue, language, playback, and screen regression tests.
- Reject discovered player URLs with an empty host.
- Add Romanian and English, a first-launch language choice, and Settings to change it later.
- Move favourites into the channel's hold-OK menu and give each channel one focus target.
- Keep the selected channel visible when the favourites row changes.
- Cover stream startup with a local HyperFrames TV animation and five rotating helper lines.
- Keep loading failures behind a matching retry screen, with source options and Back still available.

## 2.10 - 2026-11-29

- Migrate the v2.9 app to a standard Android Studio / Gradle project.
- Preserve the original app ID, signing certificate, catalogue, assets, and Java source.
- Use build-time version codes so local and CI APKs can update existing installations.
- Run the existing nine remote-control regression checks through JUnit.
- Build and check PRs with GitHub Actions; publish signed PR prereleases and main releases.
- Keep the original signing key outside the public repository checkout.

Verified locally: signed release/debug builds, nine tests per variant, Android
Lint (zero errors, eleven warnings), CI's unsigned build, workflow validation,
and installing 2.10 over 2.9 in an Android emulator with a saved favourite retained.
Physical-TV playback has not been retested during the migration.
