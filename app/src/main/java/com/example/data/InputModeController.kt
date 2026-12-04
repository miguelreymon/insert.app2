package com.example.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.hypot

/**
 * Coordinates seamless switching between:
 * 1) Synced / hardware gamepad navigation (pure section-to-section D-pad/A/B focus, pointer hidden)
 * 2) TV Box / air-mouse pointer mode (custom hand pointer shown when pointer actually moves)
 */
object InputModeController {

    private val _isGamepadMode = MutableStateFlow(false)
    val isGamepadMode: StateFlow<Boolean> = _isGamepadMode.asStateFlow()

    private var lastPointerX = Float.NaN
    private var lastPointerY = Float.NaN

    private val focusedTokens: MutableSet<Int> = Collections.newSetFromMap(ConcurrentHashMap())

    // Callback provided by whichever screen/modal is currently frontmost
    @Volatile
    var currentFocusRestorer: (() -> Boolean)? = null

    fun onGamepadActivity() {
        if (!_isGamepadMode.value) {
            _isGamepadMode.value = true
        }
    }

    fun onPointerMotion(x: Float, y: Float, forceShow: Boolean = false) {
        val movedEnough = if (lastPointerX.isNaN() || lastPointerY.isNaN()) {
            true
        } else {
            hypot((x - lastPointerX).toDouble(), (y - lastPointerY).toDouble()) >= 3.5
        }
        if (forceShow || movedEnough) {
            lastPointerX = x
            lastPointerY = y
            if (_isGamepadMode.value) {
                _isGamepadMode.value = false
            }
        }
    }

    fun updateNodeFocus(token: Int, focused: Boolean) {
        if (focused) {
            focusedTokens.add(token)
        } else {
            focusedTokens.remove(token)
        }
    }

    fun hasLiveFocus(): Boolean = focusedTokens.isNotEmpty()

    fun ensureScreenHasFocus(): Boolean {
        return currentFocusRestorer?.invoke() == true
    }
}
