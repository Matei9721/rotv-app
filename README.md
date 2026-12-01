# rotv-app

A wrapper app over streaming sources for easier access on TVs and mobiles.

An Android TV channel browser and player written in Kotlin. **Bring your own
channel URLs and thumbnails.** This repository provides no working channel list
or downloadable APKs. Public examples use fictional channels and reserved
`.example` domains, so they cannot play real streams.

Keep your content in the gitignored `private-content/` folder in this project:

```text
private-content/
  assets/
    channels.json
    thumbnails/
      my-channel.png
```

Builds use this folder by default. To use another location, set
`MATRO_TV_CONTENT_DIR`, pass `-PcontentDir=/path/to/my-tv-content`, or add
`content.dir=/path/to/my-tv-content` to the ignored `local.properties`.
See [Content](docs/content.md) for the schema and playback settings.

Open the project in Android Studio and use its bundled JDK. Existing personal
installations use the original external signing configuration:

```powershell
.\Build-App.ps1
```

For a fictional demo or CI check that needs no personal content or signing key:

```powershell
.\gradlew.bat -PuseExampleContent=true -PunsignedBuild=true assembleRelease testReleaseUnitTest lintRelease
```

Choose Romanian or English on first launch, or change it in Settings. Use OK to
watch, hold OK for options, and Back to return to the catalogue.

Read the [development guide](docs/development.md), [testing guide](docs/testing.md),
and [Kotlin learning guide](docs/learning-kotlin.md).
