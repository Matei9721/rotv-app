package local.streamshortcut.tv

import org.json.JSONObject
import java.util.Locale

/** An object is a single shared instance. This one has no changing state. */
internal object ChannelCatalogue {
    fun parse(json: String): List<Channel> {
        val document = JSONObject(json)
        val entries = document.getJSONArray("channels")
        val channels = mutableListOf<Channel>()
        val usedIds = mutableSetOf<String>()

        require(entries.length() > 0) { "The channel catalogue is empty." }

        for (channelIndex in 0 until entries.length()) {
            val entry = entries.getJSONObject(channelIndex)
            val id = entry.getString("id")
            require(id.isNotBlank() && usedIds.add(id)) { "Missing or duplicate channel ID: $id" }
            val playbackType = when (entry.optString("playbackType", "web")) {
                "web" -> PlaybackType.WEB
                "native" -> PlaybackType.NATIVE
                else -> error("Unknown playback type for $id")
            }

            val sourceEntries = entry.getJSONArray("sources")
            val sources = mutableListOf<ChannelSource>()
            for (sourceIndex in 0 until sourceEntries.length()) {
                val source = sourceEntries.getJSONObject(sourceIndex)
                sources.add(ChannelSource(source.getString("name"), source.getString("url")))
            }

            channels.add(
                Channel(
                    id = id,
                    name = entry.getString("name"),
                    thumbnail = entry.getString("thumbnail"),
                    sources = sources.toList(),
                    playbackType = playbackType,
                    browserUrl = entry.optString("browserUrl").ifBlank { null },
                    playerFrameSelectors = stringList(entry, "playerFrameSelectors"),
                    allowedHosts = stringList(entry, "allowedHosts"),
                )
            )
        }

        return channels.toList()
    }

    private fun stringList(entry: JSONObject, key: String): List<String> {
        val values = entry.optJSONArray(key) ?: return emptyList()
        val result = mutableListOf<String>()
        for (index in 0 until values.length()) result.add(values.getString(index))
        return result
    }

    /** Locale.ROOT makes matching independent of the device's language. */
    fun search(channels: List<Channel>, query: String): List<Channel> {
        val searchText = query.trim().lowercase(Locale.ROOT)
        val matches = mutableListOf<Channel>()

        for (channel in channels) {
            if (channel.name.lowercase(Locale.ROOT).contains(searchText)) {
                matches.add(channel)
            }
        }

        return matches
    }
}
