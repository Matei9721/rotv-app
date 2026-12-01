package local.streamshortcut.tv

/** Waits for release to distinguish a tap from a hold, without pausing on key-down. */
internal class PlaybackPress {
    // An enum gives each possible result a name instead of using unexplained numbers.
    enum class Action { NONE, TAP, HOLD }

    private var pressedKey: Int? = null
    private var pressStartedAtMillis: Long = 0
    private var pressGeneration: Int = 0

    fun down(keyCode: Int, eventTimeMillis: Long, generation: Int, isRepeat: Boolean) {
        // Repeated key-down events must not move the beginning of a long press.
        if (isRepeat) return

        pressedKey = keyCode
        pressStartedAtMillis = eventTimeMillis
        pressGeneration = generation
    }

    fun up(keyCode: Int, eventTimeMillis: Long, generation: Int, isCancelled: Boolean): Action {
        val matchesOriginalPress = pressedKey == keyCode && pressGeneration == generation
        val hasValidTime = eventTimeMillis >= pressStartedAtMillis

        val action: Action
        if (!matchesOriginalPress || isCancelled || !hasValidTime) {
            action = Action.NONE
        } else {
            val heldForMillis = eventTimeMillis - pressStartedAtMillis
            action = if (heldForMillis >= HOLD_DURATION_MILLIS) Action.HOLD else Action.TAP
        }

        // Consume every release, including a cancelled one. A second release does nothing.
        reset()
        return action
    }

    fun reset() {
        pressedKey = null
    }

    companion object {
        private const val HOLD_DURATION_MILLIS = 800L
    }
}
