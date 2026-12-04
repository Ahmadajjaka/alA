package com.example.security

import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class AppLockManager : DefaultLifecycleObserver {

    private var lastBackgroundTimestampMs: Long = 0L
    private var pinEnabled: Boolean = false
    private var autoLockDelayMs: Long = 60_000L

    private val _isLocked = MutableStateFlow(false)
    val isLocked: StateFlow<Boolean> = _isLocked.asStateFlow()

    fun configure(pinEnabled: Boolean, autoLockSeconds: Int) {
        val wasEnabled = this.pinEnabled
        this.pinEnabled = pinEnabled
        this.autoLockDelayMs = autoLockSeconds.coerceAtLeast(0) * 1000L
        if (!pinEnabled) {
            _isLocked.value = false
        } else if (!wasEnabled && lastBackgroundTimestampMs == 0L) {
            // Do not lock immediately right when user enables PIN in settings
            _isLocked.value = false
        }
    }

    fun lockOnColdStartIfEnabled(pinEnabled: Boolean) {
        this.pinEnabled = pinEnabled
        if (pinEnabled) {
            _isLocked.value = true
        }
    }

    fun unlock() {
        _isLocked.value = false
        lastBackgroundTimestampMs = 0L
    }

    fun lockNow() {
        if (pinEnabled) {
            _isLocked.value = true
        }
    }

    override fun onStop(owner: LifecycleOwner) {
        if (pinEnabled) {
            lastBackgroundTimestampMs = System.currentTimeMillis()
        }
    }

    override fun onStart(owner: LifecycleOwner) {
        if (pinEnabled && lastBackgroundTimestampMs > 0L) {
            val elapsed = System.currentTimeMillis() - lastBackgroundTimestampMs
            if (elapsed >= autoLockDelayMs) {
                _isLocked.value = true
            }
        }
    }
}
