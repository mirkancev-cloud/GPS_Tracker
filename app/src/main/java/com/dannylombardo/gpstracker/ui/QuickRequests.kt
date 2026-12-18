package com.dannylombardo.gpstracker.ui

import kotlinx.coroutines.flow.MutableStateFlow

/**
 * One-off requests from a shortcut or notification that a screen picks up when it shows:
 * the request is set where the intent arrives and cleared by the screen that acts on it.
 */
internal object QuickRequests {
    /** The next new fill-up form should open its camera to read the pump. */
    val snapPump = MutableStateFlow(false)

    /** Show the quick "business or personal?" list. */
    val sortDrives = MutableStateFlow(false)
}
