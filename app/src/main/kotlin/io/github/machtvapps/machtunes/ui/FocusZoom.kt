package io.github.machtvapps.machtunes.ui

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View
import android.view.animation.PathInterpolator

class FocusZoom(
    private val host: View,
    private val target: View,
    private val zoom: Float,
    private val pressedScale: Float,
    private val radius: () -> Float
) {
    private val d = host.dpf(1f)
    private val lift = LIFT * d
    private var focused = false
    private var pressed = false
    private var scale = 1f
    private var raised = 0f
    private var progress = 0f
    private var animator: ValueAnimator? = null
    private val redraw = { host.invalidate() }
    private val shadow = Held { w, h, r -> Materials.shadow(w, h, r, SHADOW_BLUR, d, redraw) }

    fun focus(on: Boolean) {
        if (focused == on) return
        focused = on
        update()
    }

    fun press(on: Boolean) {
        if (pressed == on) return
        pressed = on
        update()
    }

    private fun update() {
        animator?.cancel()
        val fromScale = scale
        val fromRaised = raised
        val fromProgress = progress
        val toScale = when {
            pressed -> pressedScale
            focused -> zoom
            else -> 1f
        }
        val toRaised = if (focused && !pressed) 1f else 0f
        val toProgress = if (focused) 1f else 0f
        if (target !== host) target.setLayerType(View.LAYER_TYPE_HARDWARE, null)
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = FOCUS_MS
            interpolator = easeOut
            addUpdateListener {
                val t = it.animatedValue as Float
                scale = fromScale + (toScale - fromScale) * t
                raised = fromRaised + (toRaised - fromRaised) * t
                progress = fromProgress + (toProgress - fromProgress) * t
                target.scaleX = scale
                target.scaleY = scale
                target.translationY = -lift * raised
                host.invalidate()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    if (target !== host) target.setLayerType(View.LAYER_TYPE_NONE, null)
                }
            })
            start()
        }
    }

    fun drawShadow(canvas: Canvas) {
        if (progress <= 0f || target.width <= 0) return
        val baked = shadow.get(target.width, target.height, radius()) ?: return
        val color = ((SHADOW_ALPHA * progress).toInt() shl 24)
        canvas.save()
        if (target !== host) {
            canvas.translate(target.left.toFloat(), target.top + target.translationY)
            canvas.scale(target.scaleX, target.scaleY, target.width / 2f, target.height / 2f)
        }
        baked.draw(canvas, 0f, DROP * d * progress, color)
        canvas.restore()
    }

    internal companion object {
        const val FOCUS_MS = 180L
        const val LIFT = 4f
        const val DROP = 14f
        const val SHADOW_BLUR = 28f
        const val SHADOW_ALPHA = 0x99
        val easeOut = PathInterpolator(.215f, .61f, .355f, 1f)
    }
}

fun mix(a: Int, b: Int, t: Float): Int {
    fun channel(shift: Int): Int {
        val x = (a ushr shift) and 0xFF
        val y = (b ushr shift) and 0xFF
        return (x + (y - x) * t).toInt() and 0xFF
    }
    return (channel(24) shl 24) or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
}

class FocusFade(private val host: View, private val ms: Long, private val onFrame: (Float) -> Unit) {
    var t = 0f
        private set
    private var animator: ValueAnimator? = null

    fun set(on: Boolean) {
        val to = if (on) 1f else 0f
        animator?.cancel()
        if (t == to) return
        animator = ValueAnimator.ofFloat(t, to).apply {
            duration = ms
            interpolator = FocusZoom.easeOut
            addUpdateListener {
                t = it.animatedValue as Float
                onFrame(t)
                host.invalidate()
            }
            start()
        }
    }
}

class FocusFill(private val host: View, private val radius: Float) {
    private val d = host.dpf(1f)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val redraw = { host.invalidate() }
    private val shadow = Held { w, h, r -> Materials.shadow(w, h, r, SHADOW_BLUR, d, redraw) }

    fun draw(canvas: Canvas, t: Float, color: Int) {
        if (t <= 0f || host.width <= 0) return
        shadow.get(host.width, host.height, radius)
            ?.draw(canvas, 0f, SHADOW_DROP * d, (SHADOW_ALPHA * t).toInt() shl 24)
        fill.color = Look.withAlpha(color, t)
        canvas.drawRoundRect(0f, 0f, host.width.toFloat(), host.height.toFloat(), radius, radius, fill)
    }

    private companion object {
        const val SHADOW_BLUR = 8f
        const val SHADOW_DROP = 3f
        const val SHADOW_ALPHA = 0x61
    }
}
