package io.github.machtvapps.machtunes.ui

import android.view.KeyEvent
import android.view.View
import android.view.ViewConfiguration
import java.util.WeakHashMap

private val states = WeakHashMap<View, PressOrHold>()

class PressOrHold {
    private var down = false
    private var held = false

    fun down(repeatCount: Int, longEnough: Boolean): Boolean {
        if (repeatCount == 0) {
            down = true
            held = false
            return false
        }
        if (!down || held || !longEnough) return false
        held = true
        return true
    }

    fun up(canceled: Boolean): Boolean {
        val press = down && !held && !canceled
        down = false
        held = false
        return press
    }
}

fun View.onPressOrHold(onPress: () -> Unit, onHold: () -> Unit) {
    val keys = states.getOrPut(this) { PressOrHold() }
    setOnKeyListener { _, keyCode, event ->
        val confirm = keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER
        when {
            keyCode == KeyEvent.KEYCODE_MENU -> {
                if (event.action == KeyEvent.ACTION_UP) onHold()
                true
            }
            !confirm -> false
            event.action == KeyEvent.ACTION_DOWN -> {
                val longEnough = event.isLongPress || event.eventTime - event.downTime >= ViewConfiguration.getLongPressTimeout()
                if (event.repeatCount == 0) isPressed = true
                if (keys.down(event.repeatCount, longEnough)) {
                    isPressed = false
                    onHold()
                }
                true
            }
            event.action == KeyEvent.ACTION_UP -> {
                isPressed = false
                if (keys.up(event.isCanceled)) onPress()
                true
            }
            else -> false
        }
    }
}
