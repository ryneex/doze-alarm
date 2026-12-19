package com.dozealarm.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay

/**
 * Epoch millis that refreshes on every minute boundary while the screen is visible
 * (and immediately when it becomes visible again). Use it to keep "now"-dependent
 * UI like clocks and timeline markers fresh without a 1 s ticker.
 */
@Composable
fun rememberMinuteTicker(): State<Long> {
    val state = remember { mutableStateOf(System.currentTimeMillis()) }
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                val now = System.currentTimeMillis()
                state.value = now
                delay(60_000L - now % 60_000L + 50L)
            }
        }
    }
    return state
}
