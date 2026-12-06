package io.github.machtvapps.machtunes.ui

import android.content.Context
import android.graphics.Rect
import android.view.View
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView

class GridList(context: Context, topOffset: Int, cardWidth: Int) : RecyclerView(context) {

    init {
        val span = dp(cardWidth + CARD_GAP)
        val screen = resources.displayMetrics.widthPixels
        val columns = ((screen - 2 * dp(MARGIN) + dp(CARD_GAP)) / span).coerceAtLeast(1)
        layoutManager = object : GridLayoutManager(context, columns) {
            override fun requestChildRectangleOnScreen(
                parent: RecyclerView,
                child: View,
                rect: Rect,
                immediate: Boolean,
                focusedChildVisible: Boolean
            ): Boolean {
                val dy = child.top - topOffset
                if (dy != 0) {
                    if (immediate) parent.scrollBy(0, dy) else parent.smoothScrollBy(0, dy)
                }
                return true
            }
        }
        clipToPadding = false
        clipChildren = false
        itemAnimator = null
        overScrollMode = OVER_SCROLL_NEVER
        setPadding(dp(MARGIN), topOffset, screen - dp(MARGIN) - columns * span, dp(40))
        addItemDecoration(object : ItemDecoration() {
            override fun getItemOffsets(outRect: Rect, view: View, parent: RecyclerView, state: State) {
                outRect.bottom = dp(CARD_GAP)
            }
        })
    }

    override fun focusSearch(focused: View?, direction: Int): View? {
        val next = super.focusSearch(focused, direction)
        if (direction == FOCUS_DOWN && next == null) return focused
        if (direction == FOCUS_LEFT || direction == FOCUS_RIGHT) {
            var parent = next?.parent
            while (parent != null && parent !== this) parent = parent.parent
            if (parent == null) return focused
        }
        return next
    }

    private companion object {
        const val MARGIN = 48
    }
}
