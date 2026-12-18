package com.dannylombardo.gpstracker.ui

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect

/**
 * Material 3 motion in one place: the emphasized easing curves and the spring presets
 * (spatial for things that move or resize, effects for colour and opacity), so every
 * shared component moves the same way.
 */
internal object Motion {
    val Emphasized = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    val EmphasizedDecelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
    val EmphasizedAccelerate = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)

    const val SHORT = 200
    const val MEDIUM = 300
    const val LONG = 450

    /** Position and size: quick, with the faintest settle. */
    fun <T> spatial(): SpringSpec<T> = spring(dampingRatio = 0.9f, stiffness = 700f)

    /** Big moves across the screen, like a thumbnail growing into a map. */
    fun <T> spatialSlow(): SpringSpec<T> = spring(dampingRatio = 0.9f, stiffness = 380f)

    /** Presses and other small, fast responses. */
    fun <T> spatialFast(): SpringSpec<T> = spring(dampingRatio = 0.9f, stiffness = 1400f)

    /** Colour and opacity: no overshoot. */
    fun <T> effects(): SpringSpec<T> = spring(dampingRatio = 1f, stiffness = 1600f)
}

/** The shared-transition layout around the app's pages, when there is one. */
@OptIn(ExperimentalSharedTransitionApi::class)
internal val LocalSharedTransitions = compositionLocalOf<SharedTransitionScope?> { null }

/** The page this content belongs to, as it slides in or out. */
internal val LocalPageVisibility = compositionLocalOf<AnimatedVisibilityScope?> { null }

/**
 * Makes this element fly to (or from) the element with the same [key] on the next page,
 * like the route thumbnail growing into a drive's map. Does nothing outside the page layout.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun Modifier.sharedElementBounds(key: String): Modifier {
    val shared = LocalSharedTransitions.current ?: return this
    val page = LocalPageVisibility.current ?: return this
    return with(shared) {
        this@sharedElementBounds.sharedBounds(
            rememberSharedContentState(key),
            animatedVisibilityScope = page,
            boundsTransform = { _: Rect, _: Rect -> Motion.spatialSlow() },
        )
    }
}

internal fun driveMapKey(tripId: Long) = "drive-map-$tripId"
