package local.streamshortcut.tv

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A fake clock is just an explicit millisecond value; these tests never sleep. */
class PlaybackStateTest {
    private val playback = PlaybackState()

    @Test
    fun browsingDoesNotPollEvenWhenActivityIsResumed() {
        playback.resume(nowMillis = 0)

        assertTrue(playback.isBrowsing)
        assertFalse(playback.shouldPoll())
    }

    @Test
    fun newAttemptPollsOnlyWhileActivityIsActive() {
        playback.startAttempt(nowMillis = 1_000)
        assertFalse(playback.shouldPoll())

        playback.resume(nowMillis = 1_100)
        assertTrue(playback.shouldPoll())

        playback.pause()
        assertFalse(playback.shouldPoll())
    }

    @Test
    fun retryRejectsCallbacksFromPreviousAttempt() {
        playback.startAttempt(1_000)
        val oldRequest = playback.generation
        playback.startAttempt(2_000)

        assertFalse(playback.acceptsCallback(oldRequest))
        assertTrue(playback.acceptsCallback(playback.generation))
    }

    @Test
    fun returningToChannelsRejectsPendingPlaybackCallbacks() {
        playback.startAttempt(1_000)
        val request = playback.generation
        playback.showChannels()

        assertFalse(playback.acceptsCallback(request))
        assertFalse(playback.shouldPoll())
    }

    @Test
    fun pendingPageEvaluationPreventsOverlappingPolls() {
        playback.resume(0)
        playback.startAttempt(1_000)
        playback.pageEvaluationStarted()
        assertFalse(playback.shouldPoll())

        playback.pageEvaluationFinished()
        assertTrue(playback.shouldPoll())
    }

    @Test
    fun timeoutOccursAfterFortyFiveSeconds() {
        playback.startAttempt(1_000)

        assertFalse(playback.hasTimedOut(45_999))
        assertFalse(playback.hasTimedOut(46_000))
        assertTrue(playback.hasTimedOut(46_001))
    }

    @Test
    fun discoveredPlayerGetsItsOwnStartupTimeBudget() {
        playback.startAttempt(1_000)
        playback.extendDeadline(40_000)

        assertFalse(playback.hasTimedOut(46_001))
        assertTrue(playback.hasTimedOut(85_001))
    }

    @Test
    fun playingStopsPollingAndResumeRechecksPlaybackWithFreshTimeout() {
        playback.resume(0)
        playback.startAttempt(1_000)
        playback.playbackStarted()
        assertTrue(playback.hasStarted)
        assertFalse(playback.shouldPoll())

        playback.pause()
        playback.resume(100_000)
        assertFalse(playback.hasStarted)
        assertTrue(playback.shouldPoll())
        assertFalse(playback.hasTimedOut(144_999))
    }

    @Test
    fun failureStopsPollingAndResumeKeepsErrorUntilExplicitRetry() {
        playback.resume(0)
        playback.startAttempt(1_000)
        val failedRequest = playback.generation
        playback.pageEvaluationStarted()
        playback.fail()
        playback.pause()
        playback.resume(100_000)

        assertTrue(playback.hasFailed)
        assertFalse(playback.isEvaluatingPage)
        assertFalse(playback.shouldPoll())
        assertFalse(playback.acceptsCallback(failedRequest))

        playback.startAttempt(101_000)
        assertFalse(playback.hasFailed)
        assertTrue(playback.shouldPoll())
    }

    @Test
    fun destroyedActivityRejectsPendingCallbacksAndStopsPolling() {
        playback.resume(0)
        playback.startAttempt(1_000)
        val request = playback.generation
        playback.destroy()

        assertFalse(playback.isActive)
        assertFalse(playback.acceptsCallback(request))
        assertFalse(playback.shouldPoll())
    }
}
