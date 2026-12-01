package local.streamshortcut.tv

/**
 * The rules for a playback attempt, kept separate from Android views so tests need no TV.
 * MainActivity owns the actual players; this class only answers which work is still valid.
 */
internal class PlaybackState {
    enum class Screen { CHANNELS, LOADING, PLAYING, ERROR }

    var screen: Screen = Screen.CHANNELS
        private set

    var isActive: Boolean = false
        private set

    // A generation identifies one attempt. Late callbacks from old attempts are ignored.
    var generation: Int = 0
        private set

    var isEvaluatingPage: Boolean = false
        private set

    private var deadlineMillis: Long = 0

    val isBrowsing: Boolean
        get() = screen == Screen.CHANNELS

    val hasFailed: Boolean
        get() = screen == Screen.ERROR

    val hasStarted: Boolean
        get() = screen == Screen.PLAYING

    fun showChannels() {
        generation += 1
        screen = Screen.CHANNELS
        isEvaluatingPage = false
    }

    fun startAttempt(nowMillis: Long) {
        generation += 1
        screen = Screen.LOADING
        isEvaluatingPage = false
        extendDeadline(nowMillis)
    }

    fun resume(nowMillis: Long) {
        isActive = true
        if (!isBrowsing && !hasFailed) {
            // Recheck playback after returning from another app, with a fresh timeout.
            screen = Screen.LOADING
            extendDeadline(nowMillis)
        }
    }

    fun pause() {
        isActive = false
    }

    fun destroy() {
        generation += 1
        isActive = false
        isEvaluatingPage = false
    }

    fun acceptsCallback(requestGeneration: Int): Boolean {
        return requestGeneration == generation && !isBrowsing && !hasFailed
    }

    fun shouldPoll(): Boolean {
        return isActive && screen == Screen.LOADING && !isEvaluatingPage
    }

    fun hasTimedOut(nowMillis: Long): Boolean {
        return nowMillis > deadlineMillis
    }

    fun extendDeadline(nowMillis: Long) {
        deadlineMillis = nowMillis + STARTUP_TIMEOUT_MILLIS
    }

    fun pageEvaluationStarted() {
        isEvaluatingPage = true
    }

    fun pageEvaluationFinished() {
        isEvaluatingPage = false
    }

    fun playbackStarted() {
        screen = Screen.PLAYING
    }

    fun fail() {
        screen = Screen.ERROR
        isEvaluatingPage = false
    }

    companion object {
        private const val STARTUP_TIMEOUT_MILLIS = 45_000L
    }
}
