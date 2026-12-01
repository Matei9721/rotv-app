# Supply your own channel content

Keep your catalogue, images, and provider settings in `private-content/` at the
project root. This folder is ignored by Git and is the default content location.
You can also configure a directory outside the project.

Builds package the content's `assets` directory into your APK, so anyone receiving that APK can extract its channel
URLs and images. Keep personal APKs private too. History rewriting cannot recall
copies that were previously downloaded or cloned.

## Select the content directory

Builds select the content directory in this order:

1. Gradle property: `-PcontentDir=/absolute/path/to/my-tv-content`
2. Environment variable: `MATRO_TV_CONTENT_DIR`
3. Ignored `local.properties`: `content.dir=/absolute/path/to/my-tv-content`
4. Default: `private-content/` under the project root

Relative paths are resolved from the project root; `content.dir=private-content`
selects the default local folder. In Windows `.properties` files use forward
slashes for absolute paths, for example `content.dir=C:/private/my-tv-content`.
The directory must contain
`assets/channels.json` and every thumbnail referenced by that file.

`-PuseExampleContent=true` selects `examples/content` instead. It overrides private
configuration for reproducible public CI and demo builds.

## Catalogue schema

```json
{
  "channels": [
    {
      "id": "my-live-channel",
      "name": "My Live Channel",
      "thumbnail": "thumbnails/my-channel.png",
      "playbackType": "native",
      "browserUrl": "https://channels.example/live",
      "sources": [{"name": "HD", "url": "https://streams.example/live.m3u8"}]
    }
  ]
}
```

Replace the example addresses with your own authorized stream or player-page
URLs. Supply PNG or JPEG thumbnails. Include any required image license notices
in your private assets directory. Asset paths are relative to `assets/`.

- `id`: stable unique identifier used for favourites and saved source choices.
- `name`: the displayed channel name.
- `thumbnail`: your local image path.
- `sources`: one or more objects with a display `name` and HTTPS `url`.
- `playbackType`: `web` by default, or `native` for a direct VideoView stream.
- `browserUrl`: optional page to open in an external browser instead of the source.
- `allowedHosts`: optional additional HTTPS hosts allowed for top-level web navigation.
- `playerFrameSelectors`: optional ordered CSS selectors for the designated player
  iframe. The app reads its `data-src` or `src`, then opens that player page.

For a web source, leave `playerFrameSelectors` empty if your URL already points
at the player. Set selectors explicitly when your channel page embeds the actual
player in an iframe. The source host is allowed automatically; additional hosts
and the discovered player host are scoped to that playback attempt.

No channel is treated specially by its name or ID. Playback mode and provider
settings come from this catalogue. Keep existing personal IDs when moving content
to preserve saved favourites and source choices.

## Public repository checks

Commit only code and fictional examples. Never commit your private catalogue,
thumbnails, content archives, APKs, or private build reports. The `.gitignore`
does not remove previously committed files. APK publishing is disabled, and CI
has access only to fictional example content.
