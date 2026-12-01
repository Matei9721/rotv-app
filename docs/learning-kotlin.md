# Learn Kotlin with this app

This project deliberately uses ordinary classes, explicit names, and small
functions. You do not need Compose, coroutines, dependency injection, or a
separate architecture framework to follow it. The UI uses Android Views.

## Suggested reading order

All application files are in `app/src/main/kotlin/local/streamshortcut/tv`.
Tests are in the matching package under `app/src/test/kotlin`.

| Read | What to learn | Test to read alongside it |
| --- | --- | --- |
| `Channel.kt` | Classes, constructors, values, lists, computed properties | `ChannelCatalogueTest.kt` |
| `PlaybackPress.kt` | Variables, nullable values, enums, conditions, time arithmetic | `PlaybackPressTest.kt` |
| `PlaybackState.kt` | Encapsulation and state changes without Android dependencies | `PlaybackStateTest.kt` |
| `ChannelCatalogue.kt` | Loops, JSON parsing, collections, validation, search | `ChannelCatalogueTest.kt` |
| `AppLanguage.kt` | An `object`, preferences, and localized Android contexts | `AppLanguageTest.kt` |
| `PlaybackNavigation.kt` | URL checks and early returns | `PlaybackNavigationTest.kt` |
| `LoadingOverlay.kt` | Custom views, a repeating callback, and nullable resources | `MainActivityTest.kt` |
| `ChannelMenu.kt` | Creating views, callbacks, favourites, and restoring focus | `MainActivityTest.kt` |
| `PlayerScripts.kt` | Multiline strings containing JavaScript | `MainActivityTest.kt` |
| `MainActivity.kt` | How the pieces fit together and follow the Android lifecycle | `MainActivityTest.kt` |

Start with the first three files. They contain most of the language ideas without
needing to understand Android's WebView or UI APIs.

## Kotlin features used here

### `val`, `var`, and types

```kotlin
val timeoutMillis = 45_000L
var isLoading = false
val channelName: String = "Sample Live"
```

`val` means a reference cannot be reassigned. `var` means it can. Kotlin can
usually infer a type from the initial value; an explicit `: String` is useful
when it makes the code clearer. `_` separates digits for readability. The `L`
makes a number a `Long`, which is suitable for Android timestamps.

A `val` holding a mutable list still allows the list's contents to change. That
is why the channel model exposes `List` and the builder uses `mutableListOf`
locally before returning a copy with `toList()`.

### Constructor properties and data classes

```kotlin
data class ChannelSource(val name: String, val url: String)
```

The constructor takes two arguments and stores them as read-only properties.
`data class` generates useful value operations, including equality and a readable
`toString()`. A source's name and URL live together instead of in parallel lists.

`internal` in the app means a declaration is available inside this Gradle module.
`private` limits access further. Tests can still exercise internal declarations.

### Nullability and early returns

```kotlin
val channel = currentChannel ?: return
```

`currentChannel` has type `Channel?`: there might be no selection yet. The Elvis
operator `?:` uses its right side when the value is null. Here it returns from
the function. After that line, `channel` is known to be non-null.

`fullscreenCallback?.onCustomViewHidden()` calls the method only when the callback
exists. Avoid `!!`: it forces a nullable value to be non-null and crashes if the
assumption is wrong. The production code does not need it.

### `lateinit`

Android creates an Activity before calling `onCreate`. The Activity therefore
declares views such as `private lateinit var webPlayer: WebView` and assigns them
when its Context is ready. Accessing one before assignment is an error.
`::channelMenu.isInitialized` checks the exceptional path where catalogue loading
failed before the menu could be created.

### Enums, `when`, and `Unit`

`PlaybackPress.Action` is an enum: its only values are `NONE`, `TAP`, and `HOLD`.
A `when` expression handles each explicitly. This is easier to follow than
remembering which integer means "hold".

`Unit` means a function has no meaningful return value. In a `when` branch it can
also express that no action is needed.

### Objects and companion objects

`AppLanguage` is an `object`: Kotlin creates one shared instance. Its operations
do not require constructing a language manager for each screen.

A `companion object` holds members associated with a class rather than with an
individual instance. For example, the hold-duration constant belongs to
`PlaybackPress`, while the currently pressed key belongs to each press tracker.

### Functions as arguments

```kotlin
onChannelSelected = { channel -> openChannel(channel) }
```

The braces describe a lambda, a function passed as a value. The menu calls it
after a channel is selected. `(Channel) -> Unit` means "accept a Channel and
return no meaningful result". An underscore in `{ _, selectedIndex -> ... }`
means the first callback argument is intentionally unused.

Named arguments such as `generation = 1` explain what a value means at the call
site. `channel -> channel.id` is written out in much of the app for clarity;
some short test helpers use Kotlin's implicit single argument, `it`.

### Properties, loops, and collections

Android's Java getters and setters are often exposed as Kotlin properties:
`view.visibility = View.GONE` calls `setVisibility`.

`0 until count` includes zero and excludes `count`, making it suitable for array
indexes. `for ((index, source) in sources.withIndex())` gives both the position
and the source. `filter` keeps matching elements, `map` transforms them, and
`associateBy` builds a lookup map. Each lambda describes the operation on one item.

`savedIndex.coerceIn(0, sources.lastIndex)` clamps an old saved source index to
the range that is valid in today's catalogue.

### Resource ownership with `use`

```kotlin
assets.open("channels.json").bufferedReader().use { reader -> reader.readText() }
```

`use` closes the reader and its underlying stream, including when reading fails.
The lambda's last expression becomes its result, so this returns the file text.

## Follow one interaction

1. A tile in `ChannelMenu` receives a remote key-down event.
2. `PlaybackPress` remembers when it started. Repeat events keep that time.
3. On release, it returns `TAP` or `HOLD`. Holding never starts playback first.
4. A tap calls `MainActivity.openChannel`, which selects the saved source.
5. `restartPlayback` begins a new generation and displays `LoadingOverlay`.
6. Channels configured as `native` use `VideoView`; web channels use their configured player page.
7. A poll or video-rendering event confirms playback and hides the overlay.
8. Back invalidates the attempt and returns focus to the menu.

The generation is a request number. When the user changes channel, old callbacks
can still arrive. Comparing request numbers prevents an old player from replacing
the new one. `PlaybackStateTest` and `MainActivityTest` cover this case.

## Use the tests as exercises

Read a test's setup, action, and assertion. Run it, change an expectation, and
observe its failure. Then restore the expectation before changing the app.

Suggested exercises:

1. Change the hold threshold in `PlaybackPress` and update the two boundary tests.
2. Add a catalogue-search test for a partial channel name before changing search.
3. Add an allowed-navigation test and decide whether the new host should be trusted.
4. Add a third language by first writing a failing language test, then adding its
   Android string resources and updating the chooser.

Use a separate branch for exercises. For test commands and the remaining
physical-TV checks, see [Testing](testing.md).

## Build files are Kotlin too

`settings.gradle.kts` declares the module and dependency repositories.
`build.gradle.kts` pins the Android Gradle plugin. `app/build.gradle.kts` configures
Android, tests, catalogue validation, and the original signing identity.

Gradle provides a Kotlin DSL: functions such as `android { ... }` configure Gradle
objects. These scripts run during builds, not inside the Android app. The signing
section is a useful later exercise; start by reading the application's small classes.

The project uses AGP 9's [built-in Kotlin support](https://developer.android.com/build/migrate-to-built-in-kotlin).
The browser still requires JavaScript, resources require XML, and CI uses YAML.
Those formats remain in their respective roles.
