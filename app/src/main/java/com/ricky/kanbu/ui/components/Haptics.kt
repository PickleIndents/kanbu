package com.ricky.kanbu.ui.components

import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView

/**
 * Short vibrations for taps that change something. Uses the feedback types every phone implements (key press and
 * long press): the finer ones (clock tick, confirm) are silently skipped by many phones. Follows the phone's own
 * touch-feedback setting, so it stays quiet when that's off.
 */
class Haptics(private val view: View) {
    /** A light tap: switching tabs, toggling a chip or checkbox, picking from a menu. */
    fun tick() { view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY) }

    /** A firmer buzz: +1 episode, saving a change, Next Episode. */
    fun confirm() { view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS) }

    /** A long press that opens a menu. */
    fun longPress() { view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS) }
}

@Composable
fun rememberHaptics(): Haptics {
    val view = LocalView.current
    return remember(view) { Haptics(view) }
}

/** [onLongClick] with a long-press buzz first; null stays null (no long press). */
@Composable
fun withLongPressHaptic(onLongClick: (() -> Unit)?): (() -> Unit)? {
    val haptics = rememberHaptics()
    return onLongClick?.let { action -> { haptics.longPress(); action() } }
}
