package com.ricky.kanbu.ui.player

import android.annotation.SuppressLint
import android.content.Context
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.ViewConfiguration
import android.widget.FrameLayout
import kotlin.math.abs

/** What a swipe on the video controls. */
enum class DragTarget { BRIGHTNESS, VOLUME }

interface PlayerGestureListener {
    /** -1 left side, 1 right side. */
    fun onDoubleTap(side: Int)
    fun onDragStart(target: DragTarget)
    /** [delta] is the fraction of the view's height moved since the last call; up is positive. */
    fun onDrag(target: DragTarget, delta: Float)
    fun onDragEnd()
    /** true for pinch out (zoom in), false for pinch in. */
    fun onPinch(zoomIn: Boolean)
}

/**
 * Wraps the PlayerView and watches every touch first: double-tap on the outer thirds, vertical
 * swipes on the left (brightness) or right (volume) half, and two-finger pinch. Once one of those
 * starts, the PlayerView gets a cancel and sees nothing more of that touch, so single taps and the
 * control buttons keep working as before.
 */
@SuppressLint("ViewConstructor")
class PlayerGestureFrame(context: Context, private val listener: PlayerGestureListener) : FrameLayout(context) {
    private enum class Mode { NONE, DOUBLE_TAP, DRAG, PINCH }

    private var mode = Mode.NONE
    private var dragTarget = DragTarget.BRIGHTNESS
    private var pinchFactor = 1f
    private val slop = ViewConfiguration.get(context).scaledTouchSlop * 2

    private val scale = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScaleBegin(d: ScaleGestureDetector): Boolean {
            pinchFactor = 1f
            take(Mode.PINCH)
            return true
        }

        override fun onScale(d: ScaleGestureDetector): Boolean {
            pinchFactor *= d.scaleFactor
            return true
        }

        override fun onScaleEnd(d: ScaleGestureDetector) {
            if (pinchFactor > 1.15f) listener.onPinch(true) else if (pinchFactor < 0.87f) listener.onPinch(false)
        }
    })

    private val taps = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDoubleTap(e: MotionEvent): Boolean {
            val side = when {
                e.x < width / 3f -> -1
                e.x > width * 2 / 3f -> 1
                else -> return false
            }
            take(Mode.DOUBLE_TAP)
            listener.onDoubleTap(side)
            return true
        }

        override fun onScroll(e1: MotionEvent?, e2: MotionEvent, dx: Float, dy: Float): Boolean {
            if (e1 == null || mode == Mode.PINCH) return false
            if (mode == Mode.NONE) {
                val moveY = abs(e2.y - e1.y)
                if (moveY < slop || moveY < abs(e2.x - e1.x) * 1.5f) return false
                dragTarget = if (e1.x < width / 2f) DragTarget.BRIGHTNESS else DragTarget.VOLUME
                take(Mode.DRAG)
                listener.onDragStart(dragTarget)
            }
            if (mode == Mode.DRAG && height > 0) listener.onDrag(dragTarget, dy / height)
            return mode == Mode.DRAG
        }
    })

    /** Starts handling a gesture ourselves and tells the PlayerView to forget the touch. */
    private fun take(newMode: Mode) {
        if (mode == Mode.NONE) {
            val cancel = MotionEvent.obtain(0, 0, MotionEvent.ACTION_CANCEL, 0f, 0f, 0)
            super.dispatchTouchEvent(cancel)
            cancel.recycle()
        }
        mode = newMode
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        scale.onTouchEvent(ev)
        taps.onTouchEvent(ev)
        val ending = ev.actionMasked == MotionEvent.ACTION_UP || ev.actionMasked == MotionEvent.ACTION_CANCEL
        val handled = mode != Mode.NONE
        if (ending) {
            if (mode == Mode.DRAG) listener.onDragEnd()
            mode = Mode.NONE
        }
        return if (handled) true else super.dispatchTouchEvent(ev)
    }
}
