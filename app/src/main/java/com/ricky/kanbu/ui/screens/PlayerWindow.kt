package com.ricky.kanbu.ui.screens

import android.app.Activity
import android.content.pm.ActivityInfo
import android.view.WindowManager
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

/**
 * Landscape, hidden system bars and a screen that stays on, for as long as anything is playing. Each episode has its own
 * player screen and the two overlap or leave a gap as they swap, so neither can put the window back by itself.
 */
object PlayerWindow {
    private var players = 0
    /** Another episode is on its way: stay in landscape although no player is open. */
    private var expectingNext = false
    private var oldOrientation: Int? = null

    fun enter(activity: Activity) {
        players++
        expectingNext = false
        if (oldOrientation == null) oldOrientation = activity.requestedOrientation
        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.getInsetsController(activity.window, activity.window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    fun exit(activity: Activity) {
        players = (players - 1).coerceAtLeast(0)
        if (!expectingNext) restore(activity)
    }

    /** Call just before switching episodes. */
    fun expectNext() { expectingNext = true }

    /** The next episode isn't coming after all (its page was closed). */
    fun nextCancelled(activity: Activity) {
        if (!expectingNext) return
        expectingNext = false
        restore(activity)
    }

    private fun restore(activity: Activity) {
        if (players > 0) return
        val window = activity.window
        window.attributes = window.attributes.apply { screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE }
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.getInsetsController(window, window.decorView).show(WindowInsetsCompat.Type.navigationBars())
        activity.requestedOrientation = oldOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        oldOrientation = null
    }
}
