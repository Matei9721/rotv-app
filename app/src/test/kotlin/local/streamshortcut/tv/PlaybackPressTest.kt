package local.streamshortcut.tv

import org.junit.Assert.assertEquals
import org.junit.Test

/** Remote tap/hold decisions, timing boundaries, repeat events, and cancellation. */
class PlaybackPressTest {
    // JUnit makes a fresh test class instance for each test, so presses cannot leak between tests.
    private val press = PlaybackPress()

    @Test
    fun shortOkIsTap() {
        press.down(OK_KEY, 1_000, generation = 1, isRepeat = false)

        val result = press.up(OK_KEY, 1_100, generation = 1, isCancelled = false)

        assertEquals(PlaybackPress.Action.TAP, result)
    }

    @Test
    fun repeatsKeepOriginalHoldStart() {
        press.down(OK_KEY, 2_000, 1, false)
        press.down(OK_KEY, 2_400, 1, true)
        press.down(OK_KEY, 2_800, 1, true)

        assertEquals(PlaybackPress.Action.HOLD, press.up(OK_KEY, 2_900, 1, false))
    }

    @Test
    fun duplicateReleaseIsIgnored() {
        press.down(OK_KEY, 2_000, 1, false)
        press.up(OK_KEY, 2_900, 1, false)

        assertEquals(PlaybackPress.Action.NONE, press.up(OK_KEY, 3_000, 1, false))
    }

    @Test
    fun enterHoldStartsAtThreshold() {
        press.down(ENTER_KEY, 4_000, 1, false)

        assertEquals(PlaybackPress.Action.HOLD, press.up(ENTER_KEY, 4_800, 1, false))
    }

    @Test
    fun belowThresholdIsTap() {
        press.down(OK_KEY, 5_000, 1, false)

        assertEquals(PlaybackPress.Action.TAP, press.up(OK_KEY, 5_799, 1, false))
    }

    @Test
    fun cancelledHoldIsIgnored() {
        press.down(OK_KEY, 6_000, 1, false)

        assertEquals(PlaybackPress.Action.NONE, press.up(OK_KEY, 6_900, 1, true))
    }

    @Test
    fun channelChangeCancelsPendingAction() {
        press.down(OK_KEY, 7_000, 1, false)

        assertEquals(PlaybackPress.Action.NONE, press.up(OK_KEY, 7_100, 2, false))
    }

    @Test
    fun backgroundingResetsPress() {
        press.down(OK_KEY, 8_000, 1, false)
        press.reset()

        assertEquals(PlaybackPress.Action.NONE, press.up(OK_KEY, 8_100, 1, false))
    }

    @Test
    fun mismatchedReleaseIsIgnored() {
        press.down(OK_KEY, 9_000, 1, false)

        assertEquals(PlaybackPress.Action.NONE, press.up(ENTER_KEY, 9_100, 1, false))
    }

    @Test
    fun releaseWithoutPressIsIgnored() {
        assertEquals(PlaybackPress.Action.NONE, press.up(OK_KEY, 1_000, 1, false))
    }

    @Test
    fun repeatWithoutInitialPressIsIgnored() {
        press.down(OK_KEY, 1_000, 1, true)

        assertEquals(PlaybackPress.Action.NONE, press.up(OK_KEY, 2_000, 1, false))
    }

    @Test
    fun timeBeforeKeyDownIsIgnoredAndConsumesThePress() {
        press.down(OK_KEY, 2_000, 1, false)

        assertEquals(PlaybackPress.Action.NONE, press.up(OK_KEY, 1_999, 1, false))
        assertEquals(PlaybackPress.Action.NONE, press.up(OK_KEY, 2_100, 1, false))
    }

    @Test
    fun newPressAfterCancellationStillWorks() {
        press.down(OK_KEY, 1_000, 1, false)
        press.up(OK_KEY, 1_200, 1, true)
        press.down(ENTER_KEY, 2_000, 1, false)

        assertEquals(PlaybackPress.Action.TAP, press.up(ENTER_KEY, 2_100, 1, false))
    }

    @Test
    fun newKeyDownReplacesAnUnreleasedPress() {
        press.down(OK_KEY, 1_000, 1, false)
        press.down(ENTER_KEY, 2_000, 1, false)

        assertEquals(PlaybackPress.Action.TAP, press.up(ENTER_KEY, 2_100, 1, false))
    }

    companion object {
        // Android key codes are just numbers to this platform-independent class.
        private const val OK_KEY = 23
        private const val ENTER_KEY = 66
    }
}
