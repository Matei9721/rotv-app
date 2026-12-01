package local.streamshortcut.tv

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mozilla.javascript.Context as JavaScriptContext
import org.mozilla.javascript.Scriptable
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Runs the shipped script, rather than replacing WebView's result with a canned string. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 35])
class AutoplayScriptTest {
    private lateinit var javascript: JavaScriptContext
    private lateinit var page: Scriptable
    private lateinit var autoplayScript: String

    @Before
    fun createPlayerPage() {
        javascript = JavaScriptContext.enter()
        page = javascript.initStandardObjects()
        autoplayScript = RuntimeEnvironment.getApplication().assets.open("autoplay.js")
            .bufferedReader().use { reader -> reader.readText() }
        evaluate(fakePlayerPage)
    }

    @After
    fun closeJavaScriptContext() {
        JavaScriptContext.exit()
    }

    @Test
    fun unpreparedVideoIsNotForcedToPlayBeforeTheSiteAttachesItsHlsEngine() {
        evaluate("video.readyState = 0;")

        assertEquals("starting", runAutoplay())
        assertEquals(0, number("playCalls"))
        assertEquals(1, number("controlClicks"))
    }

    @Test
    fun preparedVideoReceivesOnlyOnePlayRequestAcrossPolls() {
        evaluate("video.readyState = 1;")

        runAutoplay()
        runAutoplay()

        assertEquals(1, number("playCalls"))
    }

    @Test
    fun waitingForVideoInitializationDoesNotMarkThePlayRequestAsSent() {
        runAutoplay()
        assertEquals(0, number("playCalls"))

        evaluate("video.readyState = 1;")
        runAutoplay()

        assertEquals(1, number("playCalls"))
    }

    @Test
    fun designatedPlayerControlIsClickedOnlyOncePerPage() {
        runAutoplay()
        runAutoplay()

        assertEquals(1, number("controlClicks"))
    }

    @Test
    fun playerControlCanAppearOnALaterPoll() {
        evaluate("hasControl = false;")
        runAutoplay()
        assertEquals(0, number("controlClicks"))

        evaluate("hasControl = true;")
        runAutoplay()

        assertEquals(1, number("controlClicks"))
    }

    @Test
    fun unrelatedLabelsAreNeverClicked() {
        evaluate("playLabel.textContent = 'Open advertisement';")

        runAutoplay()

        assertEquals(0, number("controlClicks"))
    }

    @Test
    fun rejectedPlayPromiseCanBeRetriedOnTheNextPoll() {
        evaluate("video.readyState = 1; rejectPlay = true;")
        runAutoplay()
        evaluate("rejectPlay = false;")
        runAutoplay()

        assertEquals(2, number("playCalls"))
    }

    @Test
    fun existingPlaybackIsReportedWithoutClickingOrPlayingAgain() {
        evaluate("video.readyState = 2; video.paused = false; video.currentTime = 1;")

        assertEquals("playing", runAutoplay())
        assertEquals(0, number("controlClicks"))
        assertEquals(0, number("playCalls"))
    }

    @Test
    fun pausedVideoWithNoProgressIsNotReportedAsPlaying() {
        evaluate("video.readyState = 2; video.paused = true; video.currentTime = 0;")

        assertEquals("starting", runAutoplay())
    }

    @Test
    fun missingVideoKeepsWaitingForThePageToCreateIt() {
        evaluate("hasVideo = false;")

        assertEquals("waiting", runAutoplay())
        assertEquals(0, number("playCalls"))
    }

    @Test
    fun mediaErrorIsReportedToTheAndroidStartupController() {
        evaluate("video.error = {code: 4};")

        assertEquals("media-error", runAutoplay())
    }

    @Test
    fun sitePlayerApiStartsItsHlsEngineWithoutClickingOrCallingRawVideoPlay() {
        evaluate(installSitePlayer)

        assertEquals("starting", runAutoplay())
        assertEquals(1, number("playerPlayCalls"))
        assertEquals(0, number("controlClicks"))
        assertEquals(0, number("playCalls"))
    }

    @Test
    fun sitePlayerApiIsNotRepeatedWhileTheFirstStartupIsInProgress() {
        evaluate(installSitePlayer)

        runAutoplay()
        runAutoplay()
        runAutoplay()

        assertEquals(1, number("playerPlayCalls"))
    }

    @Test
    fun sitePlayerGetsAChanceToReplaceAnInitiallyFailedVideo() {
        evaluate(installSitePlayer)
        evaluate("video.error = {code: 4};")

        assertEquals("starting", runAutoplay())
        assertEquals(1, number("playerPlayCalls"))

        evaluate("video.error = null; video.readyState = 2; video.paused = false; video.currentTime = 1;")
        assertEquals("playing", runAutoplay())
    }

    @Test
    fun persistentErrorAfterSitePlayerStartupIsStillReported() {
        evaluate(installSitePlayer)
        runAutoplay()
        evaluate("video.error = {code: 4};")

        assertEquals("media-error", runAutoplay())
    }

    @Test
    fun apiForAnotherPlayerIsIgnored() {
        evaluate(installSitePlayer)
        evaluate("playerId = 'advertisement';")

        runAutoplay()

        assertEquals(0, number("playerPlayCalls"))
        assertEquals(1, number("controlClicks"))
    }

    @Test
    fun pausingTheActivityAllowsSitePlayerStartupAgainOnResume() {
        evaluate(installSitePlayer)
        runAutoplay()

        evaluate(PlayerScripts.pauseAllMedia)
        runAutoplay()

        assertEquals(2, number("playerPlayCalls"))
        assertEquals(1, number("pauseCalls"))
    }

    private fun runAutoplay(): String {
        return evaluate(autoplayScript).toString()
    }

    private fun number(expression: String): Int {
        return JavaScriptContext.toNumber(evaluate(expression)).toInt()
    }

    private fun evaluate(script: String): Any? {
        return javascript.evaluateString(page, script, "player-test", 1, null)
    }

    companion object {
        private val installSitePlayer = """
            var playerPlayCalls = 0;
            var playerId = 'plrboss';
            window.plk = {api: function (command) {
                if (command === 'id') return playerId;
                if (command === 'play') playerPlayCalls++;
            }};
        """.trimIndent()

        // This small fake provides only the DOM methods that autoplay.js needs. The
        // video starts unprepared, just like the real page before HLS initialization.
        private val fakePlayerPage = """
            var window = {};
            var playCalls = 0;
            var pauseCalls = 0;
            var controlClicks = 0;
            var rejectPlay = false;
            var hasVideo = true;
            var hasControl = true;
            var video = {
                paused: true, readyState: 0, currentTime: 0, error: null,
                play: function () {
                    playCalls++;
                    return {catch: function (callback) { if (rejectPlay) callback(); }};
                },
                pause: function () { pauseCalls++; video.paused = true; }
            };
            var control = {dispatchEvent: function () { controlClicks++; }};
            var container = {querySelector: function () { return control; }};
            var playLabel = {
                textContent: 'Apasa pentru Play',
                parentElement: {parentElement: {parentElement: container}}
            };
            var document = {
                querySelector: function () { return hasVideo ? video : null; },
                querySelectorAll: function (selector) {
                    if (selector === 'video,audio') return hasVideo ? [video] : [];
                    return hasControl ? [playLabel] : [];
                }
            };
            function MouseEvent() {}
        """.trimIndent()
    }
}
