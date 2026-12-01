package local.streamshortcut.tv

import org.json.JSONArray

/** These strings run inside the remote webpage, so their contents must be JavaScript. */
internal object PlayerScripts {
    // trimIndent removes the Kotlin source indentation, keeping the script readable here.
    fun findPlayerFrame(selectors: List<String>): String = """
        (function () {
            var selectors = ${JSONArray(selectors)};
            for (var index = 0; index < selectors.length; index++) {
                var frame = document.querySelector(selectors[index]);
                if (frame) return new URL(frame.getAttribute('data-src') || frame.src, location.href).href;
            }
            return '';
        })()
    """.trimIndent()

    val togglePlayback: String = """
        (function () {
            var video = document.querySelector('video');
            if (video) {
                if (video.paused) video.play().catch(function () {});
                else video.pause();
            }
        })()
    """.trimIndent()

    val pauseAllMedia: String = """
        window.__streamShortcutPlayerRequested = false;
        document.querySelectorAll('video,audio').forEach(function (media) {
            media.pause();
            media.__shortcutRequested = false;
        })
    """.trimIndent()
}
