package io.github.machtvapps.machtunes.ui

import android.app.Activity
import android.graphics.Rect
import android.os.Bundle
import android.view.View
import android.widget.FrameLayout
import androidx.media3.session.MediaController
import com.google.common.util.concurrent.ListenableFuture
import io.github.machtvapps.machtunes.playback.Playback
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel

abstract class MachActivity : Activity() {
    protected lateinit var root: FrameLayout
    protected val scope = MainScope()
    var player: MediaController? = null
        private set
    protected var panel: PanelView? = null
        private set
    private var connecting: ListenableFuture<MediaController>? = null
    private var focusBeforePanel: View? = null
    private var afterPanel: (() -> Unit)? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(Look.themeRes)
        super.onCreate(savedInstanceState)
        root = createRoot()
        setContentView(root)
    }

    protected open fun createRoot(): FrameLayout = FrameLayout(this)

    protected open fun onPlayerReady(player: MediaController) {
    }

    protected open fun onPlayerGone() {
    }

    protected abstract fun focusFallback()

    override fun onStart() {
        super.onStart()
        connecting = Playback.connect(this) {
            player = it
            onPlayerReady(it)
        }
    }

    override fun onStop() {
        if (player != null) onPlayerGone()
        player = null
        connecting?.let { MediaController.releaseFuture(it) }
        connecting = null
        super.onStop()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    fun showPanel(page: PanelPage, under: View? = null, centred: Boolean = false) {
        if (panel != null) return
        focusBeforePanel = currentFocus
        val anchor = under?.let {
            val at = IntArray(2)
            it.getLocationInWindow(at)
            Rect(at[0], at[1], at[0] + it.width, at[1] + it.height)
        }
        (under as? Markable)?.marked = true
        val view = PanelView(this, anchor, centred) { closePanel() }
        panel = view
        root.addView(view, FrameLayout.LayoutParams(-1, -1))
        view.open(page)
    }

    fun refreshPanel() {
        panel?.refresh()
    }

    fun closePanelThen(action: () -> Unit) {
        afterPanel = action
        panel?.close()
    }

    private fun closePanel() {
        val view = panel ?: return
        panel = null
        root.removeView(view)
        afterPanel?.invoke()
        afterPanel = null
        val previous = focusBeforePanel
        focusBeforePanel = null
        (previous as? Markable)?.marked = false
        root.post {
            if (previous != null && previous.isAttachedToWindow && previous.isShown) previous.requestFocus() else focusFallback()
        }
    }
}
