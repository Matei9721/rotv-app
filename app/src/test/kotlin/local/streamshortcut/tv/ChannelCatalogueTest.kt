package local.streamshortcut.tv

import android.graphics.BitmapFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 35])
class ChannelCatalogueTest {
    @Test
    fun parsingKeepsEachSourceLabelPairedWithItsUrlAndPreservesOrder() {
        val channel = ChannelCatalogue.parse(exampleCatalogue).single()

        assertEquals("example", channel.id)
        assertEquals("Example TV", channel.name)
        assertEquals("thumbnails/example.png", channel.thumbnail)
        assertEquals(ChannelSource("HD", "https://example.com/hd"), channel.sources[0])
        assertEquals(ChannelSource("SD", "https://example.com/sd"), channel.sources[1])
    }

    @Test
    fun savedSourceIndexIsClampedToTheRemainingSources() {
        val channel = ChannelCatalogue.parse(exampleCatalogue).single()

        assertEquals("HD", channel.sourceAtSavedIndex(-1).name)
        assertEquals("SD", channel.sourceAtSavedIndex(1).name)
        assertEquals("SD", channel.sourceAtSavedIndex(Int.MAX_VALUE).name)
    }

    @Test
    fun nativePlaybackDependsOnConfigurationRatherThanTheChannelId() {
        val source = listOf(ChannelSource("Live", "https://streams.example/live.m3u8"))
        val web = Channel("same-id", "Sample", "sample.png", source)
        val native = web.copy(playbackType = PlaybackType.NATIVE)

        assertFalse(web.usesNativePlayer)
        assertTrue(native.usesNativePlayer)
    }

    @Test
    fun unknownPlaybackTypeIsRejected() {
        val document = org.json.JSONObject(exampleCatalogue)
        document.getJSONArray("channels").getJSONObject(0).put("playbackType", "unknown")

        assertThrows(IllegalStateException::class.java) { ChannelCatalogue.parse(document.toString()) }
    }

    @Test
    fun emptyCatalogueIsRejected() {
        assertThrows(IllegalArgumentException::class.java) { ChannelCatalogue.parse("""{"channels": []}""") }
    }

    @Test
    fun channelWithoutSourcesIsRejectedBeforePlaybackCanIndexAnEmptyList() {
        val document = org.json.JSONObject(exampleCatalogue)
        document.getJSONArray("channels").getJSONObject(0).put("sources", org.json.JSONArray())

        assertThrows(IllegalArgumentException::class.java) { ChannelCatalogue.parse(document.toString()) }
    }

    @Test
    fun duplicateIdsAreRejected() {
        val entry = """{"id":"same","name":"TV","thumbnail":"tv.png","sources":[{"name":"HD","url":"https://example.com"}]}"""

        assertThrows(IllegalArgumentException::class.java) {
            ChannelCatalogue.parse("""{"channels": [$entry, $entry]}""")
        }
    }

    @Test
    fun blankIdIsRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            ChannelCatalogue.parse(exampleCatalogue.replace("\"example\"", "\" \""))
        }
    }

    @Test
    fun missingRequiredJsonFieldIsRejected() {
        assertThrows(org.json.JSONException::class.java) {
            ChannelCatalogue.parse("""{"channels": [{"id": "broken"}]}""")
        }
    }

    @Test
    fun searchTrimsWhitespaceIgnoresCaseAndKeepsCatalogueOrder() {
        val channels = bundledChannels()

        val results = ChannelCatalogue.search(channels, "  SaMpLe  ")

        assertEquals(listOf("Sample Live", "Sample Web", "Sample News", "Sample Extra"), results.map { it.name })
        assertEquals(channels, ChannelCatalogue.search(channels, "   "))
        assertTrue(ChannelCatalogue.search(channels, "unknown-channel").isEmpty())
    }

    @Test
    fun searchingIsIndependentOfTurkishDeviceCasingRules() {
        val originalLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("tr"))
            val channels = listOf(Channel("live", "LIVE", "live.png", listOf(ChannelSource("HD", "https://example.com"))))

            assertEquals(channels, ChannelCatalogue.search(channels, "live"))
        } finally {
            Locale.setDefault(originalLocale)
        }
    }

    @Test
    fun allBundledChannelsStillHaveUniqueIdsAndDecodableThumbnails() {
        val context = RuntimeEnvironment.getApplication()
        val json = context.assets.open("channels.json").bufferedReader().use { it.readText() }
        val channels = ChannelCatalogue.parse(json)
        assertTrue(channels.isNotEmpty())
        assertEquals(channels.size, channels.map { channel -> channel.id }.toSet().size)

        for (channel in channels) {
            assertTrue(channel.sources.isNotEmpty())
            val image = context.assets.open(channel.thumbnail).use { input -> BitmapFactory.decodeStream(input) }
            assertNotNull("Cannot decode ${channel.thumbnail} for ${channel.name}", image)
            image?.recycle()
        }
    }

    @Test
    fun suppliedChannelsKeepSeparateNamesSourcesAndPlaybackSettings() {
        val channels = bundledChannels().associateBy { channel -> channel.id }
        val web = channels.getValue("sample-web")
        val live = channels.getValue("sample-live")
        assertEquals("Sample Web", web.name)
        assertEquals("thumbnails/web.png", web.thumbnail)
        assertEquals("https://channels.example/sample-hd", web.sources[0].url)
        assertEquals(listOf("iframe[data-player]"), web.playerFrameSelectors)
        assertEquals(listOf("www.channels.example"), web.allowedHosts)
        assertFalse(web.usesNativePlayer)
        assertTrue(live.usesNativePlayer)
        assertEquals("https://channels.example/live", live.browserUrl)
    }

    private fun bundledChannels(): List<Channel> {
        return ChannelCatalogue.parse(TestCatalogue.json())
    }

    companion object {
        private val exampleCatalogue = """
            {"channels": [{
              "id": "example", "name": "Example TV", "thumbnail": "thumbnails/example.png",
              "sources": [
                  {"name": "HD", "url": "https://example.com/hd"},
                  {"name": "SD", "url": "https://example.com/sd"}
              ]
            }]}
        """.trimIndent()
    }
}
