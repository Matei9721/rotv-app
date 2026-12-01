# Testing

Tests protect the current application's behaviour. Screen tests use a fictional
catalogue from `app/src/test/resources/catalogue.json`, regardless of which
content directory was selected for the APK. No test needs the owner's channel links.

For a public-source check with no personal content or signing key:

```powershell
.\gradlew.bat -PuseExampleContent=true -PunsignedBuild=true assembleRelease testReleaseUnitTest lintRelease
```

For a personal build with private content and signing configured:

```powershell
.\Build-App.ps1
```

Run one class using `--tests '*PlaybackPressTest'` with `testReleaseUnitTest`.
Reports are in `app/build/reports/tests/testReleaseUnitTest/index.html` and
`app/build/reports/lint-results-release.html`.

| Test class | Behaviour |
| --- | --- |
| `PlaybackPressTest` | Tap/hold boundaries, repeats, cancellations, replacement and missing presses |
| `PlaybackStateTest` | Stale callbacks, polling, timeouts, pause/resume, errors and retry |
| `AutoplayScriptTest` | Actual JavaScript: player API, initialization, fallback controls and resume |
| `ChannelCatalogueTest` | Parsing, configured playback modes, search, separate sources and supplied thumbnails |
| `AppLanguageTest` | First launch, saved language, invalid values and context isolation |
| `PlaybackNavigationTest` | Source-specific HTTPS allowlists, discovery and clearing old hosts |
| `LoadingOverlayTest` | Helper rotation, pause/resume, persistent errors and retry |
| `MainActivityTest` | Screens, preferences, sources, native/web playback, Referer, callbacks and recreation |

Pure state tests run on the JVM. Android-facing tests use Robolectric on API 26
and 35. Autoplay tests use a small fake page and the Rhino JavaScript engine;
Rhino is a test dependency, never part of the installed app. Public examples use
reserved domains and generated placeholder images.

Before sharing a personal APK privately, check real playback and remote controls
on a TV, verify saved favourites/language/source choices across an update, and
check loading, errors, retry, pause/resume, and returning focus to the catalogue.
Local tests do not promise that third-party streams remain available.
