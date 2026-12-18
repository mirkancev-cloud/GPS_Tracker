package com.dannylombardo.gpstracker.ui

/**
 * Things the app can be asked to do the moment it opens: from the Quick Settings tile or a
 * home-screen shortcut (long-press the app icon). Each arrives at MainActivity as an intent
 * action. The tile can't start drive tracking itself (Android 14 and later don't let a
 * background app start location tracking), so it opens the app with one of these and the
 * app, now on screen, does it.
 */
object QuickActions {
    const val ACTION_START_DRIVE = "com.dannylombardo.gpstracker.action.QUICK_START_DRIVE"
    const val ACTION_END_DRIVE = "com.dannylombardo.gpstracker.action.QUICK_END_DRIVE"

    /** Starts a drive, or ends the one being recorded: for the shortcut, which can't show which. */
    const val ACTION_TOGGLE_DRIVE = "com.dannylombardo.gpstracker.action.QUICK_TOGGLE_DRIVE"
    const val ACTION_ADD_FILL_UP = "com.dannylombardo.gpstracker.action.QUICK_ADD_FILL_UP"

    /** Opens a new fill-up with the camera already up, to read the pump's display. */
    const val ACTION_SNAP_PUMP = "com.dannylombardo.gpstracker.action.QUICK_SNAP_PUMP"

    /** Opens the quick "business or personal?" list, from the evening reminder. */
    const val ACTION_SORT_DRIVES = "com.dannylombardo.gpstracker.action.QUICK_SORT_DRIVES"

    /** What to do for an action. */
    enum class Step {
        START_DRIVE,
        END_DRIVE,

        /** Asked to start a drive without location access: open the app, which asks for it. */
        NEED_LOCATION,
        ADD_FILL_UP,
        SNAP_PUMP,
        SORT_DRIVES,

        /** Nothing to do (say, "end" with no drive going): just show the app. */
        NONE,
    }

    /**
     * Works out what [action] means right now. [recording] is whether a drive is being
     * recorded; while GPS is only checking whether we're driving, "start" confirms the drive.
     * Returns null for an intent that isn't one of ours.
     */
    fun resolve(action: String?, recording: Boolean, hasLocation: Boolean): Step? {
        fun start() = if (hasLocation) Step.START_DRIVE else Step.NEED_LOCATION
        return when (action) {
            ACTION_START_DRIVE -> if (recording) Step.NONE else start()
            ACTION_END_DRIVE -> if (recording) Step.END_DRIVE else Step.NONE
            ACTION_TOGGLE_DRIVE -> if (recording) Step.END_DRIVE else start()
            ACTION_ADD_FILL_UP -> Step.ADD_FILL_UP
            ACTION_SNAP_PUMP -> Step.SNAP_PUMP
            ACTION_SORT_DRIVES -> Step.SORT_DRIVES
            else -> null
        }
    }
}
