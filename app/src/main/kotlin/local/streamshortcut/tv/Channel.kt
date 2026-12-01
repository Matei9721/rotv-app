package local.streamshortcut.tv

/** A source's label and URL belong together, so they cannot get out of step. */
internal data class ChannelSource(
    val name: String,
    val url: String,
)

internal enum class PlaybackType { WEB, NATIVE }

/**
 * A data class describes values. Kotlin generates equals(), hashCode(), and toString().
 * A val property cannot be reassigned. List exposes reading rather than list editing.
 */
internal data class Channel(
    val id: String,
    val name: String,
    val thumbnail: String,
    val sources: List<ChannelSource>,
    val playbackType: PlaybackType = PlaybackType.WEB,
    val browserUrl: String? = null,
    val playerFrameSelectors: List<String> = emptyList(),
    val allowedHosts: List<String> = emptyList(),
) {
    init {
        require(sources.isNotEmpty()) { "Channel $id must have at least one source." }
    }

    val usesNativePlayer: Boolean
        get() = playbackType == PlaybackType.NATIVE

    /** Old saved source indexes remain usable after the catalogue loses a source. */
    fun sourceAtSavedIndex(savedIndex: Int): ChannelSource {
        val safeIndex = savedIndex.coerceIn(0, sources.lastIndex)
        return sources[safeIndex]
    }
}
