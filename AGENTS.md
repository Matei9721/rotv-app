# Development

- This is a standard Android Studio project. Use the checked-in Gradle wrapper
  and Android Studio's bundled JDK. The Windows build entrypoint is `Build-App.ps1`.
- App sources belong under `app/src/main`; do not develop in the old source
  archives or use the former custom compiler script.
- Keep application ID `local.streamshortcut.tv` and the original signing
  certificate. Both Debug and Release must install as updates to the existing app.
- Keep signing keys and actual passwords outside this checkout. See docs/development.md
  for external local configuration and encrypted GitHub Actions secrets.
- Public CI builds only fictional example content, has no signing credentials,
  and must not upload APKs or publish releases.
- Run `assembleRelease testReleaseUnitTest lintRelease` after Android changes.
  Preserve the nine remote tap/hold checks and verify bundled channel thumbnails.
- Keep channel catalogues, thumbnails, and provider settings in the gitignored
  `private-content/` folder, or an external directory selected by local configuration.
  Public examples and tests must contain only fictional channels and reserved domains.
- Catalogue identity, thumbnails, and source URLs must agree; do not infer identity
  or playback type from source URL slugs or channel IDs.
