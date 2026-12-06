package io.github.machtvapps.machtunes.ui

import android.app.Activity
import android.app.Dialog
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import io.github.machtvapps.machtunes.R

class ConfirmDialog(activity: Activity, heading: String, note: String?, confirm: String, onConfirm: () -> Unit) : Dialog(activity) {
    private val frame = FrameLayout(activity)
    private var closing = false

    init {
        val box = LinearLayout(activity)
        box.orientation = LinearLayout.VERTICAL
        box.gravity = Gravity.CENTER_HORIZONTAL
        box.minimumWidth = activity.dp(280)
        box.background = MenuSurface(activity.dpf(1f), activity.dpf(20f), sheet = false)
        box.setPadding(activity.dp(24), activity.dp(24), activity.dp(24), activity.dp(24))
        box.clipChildren = false
        box.clipToPadding = false

        val title = TextView(activity)
        title.style(Look.semi(activity), 20f, Look.menu.ink)
        title.text = heading
        box.addView(title, LinearLayout.LayoutParams(-2, -2))

        if (note != null) {
            val body = TextView(activity)
            body.style(Look.medium(activity), 14f, Look.menu.secondary)
            body.gravity = Gravity.CENTER
            body.text = note
            box.addView(body, LinearLayout.LayoutParams(-2, -2).apply { topMargin = activity.dp(8) })
        }

        val buttons = LinearLayout(activity)
        buttons.orientation = LinearLayout.HORIZONTAL
        buttons.clipChildren = false
        buttons.clipToPadding = false
        val cancel = Pill(activity, activity.getString(R.string.cancel), PillSize.LARGE)
        cancel.setOnClickListener { close {} }
        val yes = Pill(activity, confirm, PillSize.LARGE)
        yes.setOnClickListener { close(onConfirm) }
        buttons.addView(cancel, LinearLayout.LayoutParams(-2, activity.dp(48)))
        buttons.addView(yes, LinearLayout.LayoutParams(-2, activity.dp(48)).apply { leftMargin = activity.dp(16) })
        box.addView(buttons, LinearLayout.LayoutParams(-2, -2).apply { topMargin = activity.dp(24) })

        frame.setBackgroundColor(0x8A000000.toInt())
        frame.clipChildren = false
        frame.alpha = 0f
        frame.addView(box, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))
        setContentView(frame)
        window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
            setWindowAnimations(0)
        }
        setOnShowListener {
            yes.requestFocus()
            frame.animate().alpha(1f).setDuration(FADE_MS).setInterpolator(easeOut)
        }
        setOnKeyListener { _, keyCode, event ->
            if ((keyCode == KeyEvent.KEYCODE_BACK || keyCode == KeyEvent.KEYCODE_ESCAPE) && event.action == KeyEvent.ACTION_UP) {
                close {}
                true
            } else {
                keyCode == KeyEvent.KEYCODE_BACK || keyCode == KeyEvent.KEYCODE_ESCAPE
            }
        }
    }

    private fun close(then: () -> Unit) {
        if (closing) return
        closing = true
        frame.animate().alpha(0f).setDuration(FADE_MS).setInterpolator(easeOut).withEndAction {
            dismiss()
            then()
        }
    }

    private companion object {
        const val FADE_MS = 150L
        val easeOut = PathInterpolator(0.215f, 0.61f, 0.355f, 1.0f)
    }
}
