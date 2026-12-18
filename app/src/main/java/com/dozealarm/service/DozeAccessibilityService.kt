package com.dozealarm.service

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

/**
 * Minimal, privacy-safe AccessibilityService:
 * - canRetrieveWindowContent="false" (never reads text or media content)
 * - Uses a 1x1 invisible pass-through TYPE_ACCESSIBILITY_OVERLAY with FLAG_WATCH_OUTSIDE_TOUCH
 *   while screen-on monitoring is active so EVERY physical screen touch (including video taps,
 *   Melolo 2x holds, swipes, and app switches) resets the sleep timer without ever blocking input.
 * - Provides lockScreen() via GLOBAL_ACTION_LOCK_SCREEN when sleep is confirmed.
 */
class DozeAccessibilityService : AccessibilityService() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var touchOverlayView: View? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        instanceRef.set(this)
        if (overlayRequested.get()) {
            attachTouchOverlay()
        }
        NightMonitorService.refreshStatus()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        dispatchTouch("window")
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        detachTouchOverlay()
        instanceRef.compareAndSet(this, null)
        NightMonitorService.refreshStatus()
        super.onDestroy()
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachTouchOverlay() {
        mainHandler.post {
            if (touchOverlayView != null) return@post
            val wm = getSystemService(WindowManager::class.java) ?: return@post

            val view = View(this).apply {
                setOnTouchListener { _, event ->
                    if (event.action == MotionEvent.ACTION_OUTSIDE ||
                        event.action == MotionEvent.ACTION_DOWN
                    ) {
                        dispatchTouch("overlay")
                    }
                    false
                }
            }

            val params = WindowManager.LayoutParams(
                1,
                1,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
            }

            runCatching {
                wm.addView(view, params)
                touchOverlayView = view
            }
        }
    }

    private fun detachTouchOverlay() {
        mainHandler.post {
            val view = touchOverlayView ?: return@post
            touchOverlayView = null
            runCatching {
                getSystemService(WindowManager::class.java)?.removeView(view)
            }
        }
    }

    private fun dispatchTouch(source: String) {
        val now = System.currentTimeMillis()
        // Debounce rapid touch/scroll bursts to at most once every 3 seconds
        val prev = lastTouchEpochMillis.get()
        if (now - prev < 3_000L) return
        lastTouchEpochMillis.set(now)
        Log.d(TAG, "Touch detected via $source -> timer reset")
        touchListeners.forEach { it(now) }
    }

    companion object {
        private const val TAG = "DozeTouch"
        private val instanceRef = AtomicReference<DozeAccessibilityService?>(null)
        private val lastTouchEpochMillis = AtomicLong(0L)
        private val overlayRequested = AtomicBoolean(false)
        private val touchListeners = CopyOnWriteArraySet<(Long) -> Unit>()

        fun isEnabled(): Boolean = instanceRef.get() != null

        fun lastTouchMillis(): Long = lastTouchEpochMillis.get()

        fun addTouchListener(listener: (Long) -> Unit) {
            touchListeners.add(listener)
        }

        fun removeTouchListener(listener: (Long) -> Unit) {
            touchListeners.remove(listener)
        }

        fun setTouchOverlayActive(active: Boolean) {
            overlayRequested.set(active)
            val service = instanceRef.get() ?: return
            if (active) {
                service.attachTouchOverlay()
            } else {
                service.detachTouchOverlay()
            }
        }

        fun lockScreen(): Boolean {
            val service = instanceRef.get() ?: return false
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                service.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)
            } else {
                false
            }
        }
    }
}
