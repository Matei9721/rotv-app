package local.streamshortcut.tv

import android.net.Uri
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 35])
class PlaybackNavigationTest {
    private val navigation = PlaybackNavigation()

    @Test
    fun catalogueSitesAreAllowedOverHttps() {
        navigation.reset("https://channels.example/channel", listOf("www.channels.example"))
        for (host in listOf("channels.example", "www.channels.example")) {
            assertTrue(navigation.isAllowed(Uri.parse("https://$host/channel")))
        }
    }

    @Test
    fun insecureSchemesUnrelatedSitesAndLookalikeHostsAreBlocked() {
        navigation.reset("https://channels.example/channel")
        for (url in listOf(
            "http://channels.example/channel", "file:///etc/passwd", "javascript:alert(1)",
            "https://advertising.example", "https://channels.example.attacker.invalid/channel",
        )) {
            assertFalse(url, navigation.isAllowed(Uri.parse(url)))
        }
    }

    @Test
    fun discoveredPlayerHostIsAllowedOnlyUntilTheNextAttempt() {
        val player = Uri.parse("https://player.example/embed")
        assertFalse(navigation.isAllowed(player))

        assertTrue(navigation.trustPlayerFrame(player.toString()))
        assertTrue(navigation.isAllowed(player))
        assertFalse(navigation.isAllowed(Uri.parse("https://other.example/embed")))

        navigation.reset()
        assertFalse(navigation.isAllowed(player))
    }

    @Test
    fun playerDiscoveryRejectsInsecureUrlsMissingHostsAndCredentials() {
        for (url in listOf("", "waiting", "http://player.example", "https:///", "https://user:password@player.example")) {
            assertFalse(url, navigation.trustPlayerFrame(url))
        }
        assertFalse(navigation.isAllowed(Uri.parse("https://player.example")))
    }

    @Test
    fun changingSourceClearsPreviouslyAllowedCatalogueHosts() {
        navigation.reset("https://first.example/live", listOf("redirect.example"))
        navigation.reset("https://second.example/live")

        assertFalse(navigation.isAllowed(Uri.parse("https://first.example/live")))
        assertFalse(navigation.isAllowed(Uri.parse("https://redirect.example/live")))
        assertTrue(navigation.isAllowed(Uri.parse("https://second.example/live")))
    }
}
