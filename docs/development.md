# Development

Open the root in Android Studio. Use its bundled JDK 25 with the checked-in
Gradle 9.3.1 wrapper and Android Gradle Plugin 9.1.1. AGP includes Kotlin support;
do not add a separate `org.jetbrains.kotlin.android` plugin. The JVM target is 17.
Install SDK Platform 35 and Build Tools 36.0.0. The app supports API 26 and later.

## Content

Keep private channel catalogues, images, and provider settings in the gitignored
`private-content/` folder at the project root. This is the default; another location
can be selected as described in [Content](content.md). Ordinary builds
fail with setup instructions if content is missing. There is no hidden catalogue
URL, automatic download, or secret fallback in the public source.

`-PuseExampleContent=true` explicitly selects the fictional public examples.
Those URLs do not provide real streams. Public CI always uses this mode.

## Existing personal signing

Keep the original signing key and passwords outside the checkout. Select the
properties file using `MATRO_TV_SIGNING_PROPERTIES` or the ignored
`signing.properties` entry in `local.properties`. The default is
`~/.android/matro-tv-signing.properties`.

Both Debug and Release retain `local.streamshortcut.tv` and require this existing
certificate for personal update builds:

```text
56ce67927a986311f4095ac34a5b016a8566dce5b6cc073b0b8f6a85a793e5fc
```

Missing or mismatched signing credentials stop a signed build. No replacement key
is generated. Other builders can use `-PunsignedBuild=true` with their own content
and sign the resulting APK with their own certificate using Android SDK
`apksigner`. Their certificate does not update installations signed by someone else.

## Build and test

```powershell
.\Build-App.ps1
```

This builds the selected personal content, runs unit tests and lint, and copies
the signed APK to `outputs/RomanianOnlineTv.apk`. Use `-Configuration Debug` for
a debug build. With `JAVA_HOME` configured, the equivalent release checks are:

```powershell
.\gradlew.bat assembleRelease testReleaseUnitTest lintRelease
```

Version names are in `app/build.gradle.kts`. Version codes use seconds since
2020-01-01 UTC; use `-PversionCode=...` for a reproducible value.

## GitHub Actions

Public CI builds fictional examples, runs tests, and lints. It uploads verification
reports only. APK uploads, signing, release publishing, and the publishing workflow
have been removed. Never supply private content or signing credentials to public CI.

## Source layout

Application Kotlin is under `app/src/main/kotlin/local/streamshortcut/tv`.
Tests are under `app/src/test`; their screen fixture is fictional and independent
of a personal build's catalogue. Shared UI assets are under `app/src/main/assets`.
Selected channel assets are added from the configured content directory at build time.

`autoplay.js` runs inside a webpage and must remain JavaScript. Android resources
remain XML, catalogue data JSON, CI configuration YAML, and the Windows entrypoint
PowerShell. See [Testing](testing.md) and [Learning Kotlin](learning-kotlin.md).
