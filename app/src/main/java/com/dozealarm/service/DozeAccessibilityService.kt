package com.dozealarm.service

import android.accessibilityservice.AccessibilityService
import android.os.Build
import android.view.accessibility.AccessibilityEvent
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

/**
 * Minimal, privacy-safe AccessibilityService:
 * - canRetrieveWindowContent="false" (never reads text or media content)
 * - Only observes physical touch/click/long-click/scroll timestamps
 * - Provides lockScreen() via GLOBAL_ACTION_LOCK_SCREEN when sleep is confirmed
 */
class DozeAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instanceRef.set(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val now = System.currentTimeMillis()
        lastTouchEpochMillis.set(now)
        touchListeners.forEach { it(now) }
    }

    override fun onInterrupt() {
        // No ongoing speech/feedback to interrupt
    }

    override fun onDestroy() {
        instanceRef.compareAndSet(this, null)
        super.onDestroy()
    }

    companion object {
        private val instanceRef = AtomicReference<DozeAccessibilityService?>(null)
        private val lastTouchEpochMillis = AtomicLong(0L)
        private val touchListeners = CopyOnWriteArraySet<(Long) -> Unit>()

        fun isEnabled(): Boolean = instanceRef.get() != null

        fun lastTouchMillis(): Long = lastTouchEpochMillis.get()

        fun addTouchListener(listener: (Long) -> Unit) {
            touchListeners.add(listener)
        }

        fun removeTouchListener(listener: (Long) -> Unit) {
            touchListeners.remove(listener)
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
