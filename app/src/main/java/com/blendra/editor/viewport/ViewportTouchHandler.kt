package com.blendra.editor.viewport

import android.content.Context
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.ViewConfiguration
import kotlin.math.hypot

/**
 * Turns raw touch events into viewport gestures:
 * one-finger drag = orbit, two-finger pinch = zoom, short still touch = tap.
 *
 * While a pinch is in progress (or after a second finger touched down) no
 * orbit or tap is reported, and the drag reference point is re-seeded when a
 * finger lifts so the camera does not jump.
 */
class ViewportTouchHandler(context: Context, private val callbacks: Callbacks) : View.OnTouchListener {

    interface Callbacks {
        fun onOrbit(dxPx: Float, dyPx: Float)
        fun onZoom(scaleFactor: Float)
        fun onTap(xPx: Float, yPx: Float)
    }

    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val scaleDetector = ScaleGestureDetector(
        context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                callbacks.onZoom(detector.scaleFactor)
                return true
            }
        },
    )

    private var activePointerId = MotionEvent.INVALID_POINTER_ID
    private var lastX = 0f
    private var lastY = 0f
    private var downX = 0f
    private var downY = 0f
    private var downTime = 0L
    private var tapCandidate = false

    override fun onTouch(v: View, event: MotionEvent): Boolean {
        scaleDetector.onTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                activePointerId = event.getPointerId(0)
                lastX = event.x; lastY = event.y
                downX = lastX; downY = lastY
                downTime = event.eventTime
                tapCandidate = true
            }

            MotionEvent.ACTION_POINTER_DOWN -> tapCandidate = false

            MotionEvent.ACTION_MOVE -> {
                if (event.pointerCount == 1 && !scaleDetector.isInProgress) {
                    val i = event.findPointerIndex(activePointerId)
                    if (i >= 0) {
                        val x = event.getX(i); val y = event.getY(i)
                        if (tapCandidate && hypot(x - downX, y - downY) > touchSlop) tapCandidate = false
                        if (!tapCandidate) callbacks.onOrbit(x - lastX, y - lastY)
                        lastX = x; lastY = y
                    }
                }
            }

            MotionEvent.ACTION_POINTER_UP -> {
                val up = event.actionIndex
                if (event.getPointerId(up) == activePointerId) {
                    activePointerId = event.getPointerId(if (up == 0) 1 else 0)
                }
                val i = event.findPointerIndex(activePointerId)
                if (i >= 0) { lastX = event.getX(i); lastY = event.getY(i) }
            }

            MotionEvent.ACTION_UP -> {
                if (tapCandidate && event.eventTime - downTime <= TAP_TIMEOUT_MS) {
                    callbacks.onTap(event.x, event.y)
                    v.performClick()
                }
                tapCandidate = false
                activePointerId = MotionEvent.INVALID_POINTER_ID
            }

            MotionEvent.ACTION_CANCEL -> {
                tapCandidate = false
                activePointerId = MotionEvent.INVALID_POINTER_ID
            }
        }
        return true
    }

    private companion object {
        const val TAP_TIMEOUT_MS = 300L
    }
}
