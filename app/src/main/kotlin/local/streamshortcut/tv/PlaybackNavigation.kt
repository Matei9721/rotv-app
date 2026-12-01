package local.streamshortcut.tv

import android.net.Uri

/** Limits top-level WebView navigation to catalogue sites and the discovered player host. */
internal class PlaybackNavigation {
    private var playerHost: String? = null
    private var sourceHosts: Set<String> = emptySet()

    fun reset(sourceUrl: String = "", additionalHosts: List<String> = emptyList()) {
        playerHost = null
        val sourceHost = Uri.parse(sourceUrl).host
        sourceHosts = additionalHosts.toSet() + listOfNotNull(sourceHost)
    }

    fun isAllowed(uri: Uri): Boolean {
        val host = uri.host ?: return false
        if (uri.scheme != "https") return false

        return host in sourceHosts || host == playerHost
    }

    /** Only call with the URL returned by the channel page's designated player iframe. */
    fun trustPlayerFrame(url: String): Boolean {
        if (!url.startsWith("https://")) return false
        val uri = Uri.parse(url)
        val host = uri.host ?: return false
        if (host.isEmpty() || uri.userInfo != null) return false

        playerHost = host
        return true
    }
}
