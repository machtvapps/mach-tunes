package io.github.machtvapps.machtunes.ui

import android.content.Context
import android.graphics.Rect
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

class AlignLayoutManager(context: Context, orientation: Int, private val offset: Int) :
    LinearLayoutManager(context, orientation, false) {

    override fun requestChildRectangleOnScreen(
        parent: RecyclerView,
        child: View,
        rect: Rect,
        immediate: Boolean,
        focusedChildVisible: Boolean
    ): Boolean {
        if (orientation == HORIZONTAL) {
            val dx = child.left - offset
            if (dx != 0) scroll(parent, dx, 0, immediate)
        } else {
            val dy = child.top - offset
            if (dy != 0) scroll(parent, 0, dy, immediate)
        }
        return true
    }

    private fun scroll(parent: RecyclerView, dx: Int, dy: Int, immediate: Boolean) {
        if (immediate) parent.scrollBy(dx, dy) else parent.smoothScrollBy(dx, dy)
    }
}

class CardRow(context: Context) : RecyclerView(context) {
    var lastPosition = 0

    init {
        layoutManager = AlignLayoutManager(context, HORIZONTAL, context.dp(48))
        setPadding(context.dp(48), context.dp(24), context.dp(48), context.dp(24))
        clipToPadding = false
        clipChildren = false
        isFocusable = true
        descendantFocusability = FOCUS_AFTER_DESCENDANTS
        itemAnimator = null
        setHasFixedSize(true)
        overScrollMode = OVER_SCROLL_NEVER
    }

    override fun addFocusables(views: ArrayList<View>, direction: Int, focusableMode: Int) {
        if (!hasFocus() && (direction == FOCUS_UP || direction == FOCUS_DOWN)) {
            if (childCount > 0) views.add(this)
        } else {
            super.addFocusables(views, direction, focusableMode)
        }
    }

    override fun onRequestFocusInDescendants(direction: Int, previouslyFocusedRect: Rect?): Boolean {
        val target = findViewHolderForAdapterPosition(lastPosition)?.itemView ?: getChildAt(0)
        return target?.requestFocus() ?: false
    }

    override fun requestChildFocus(child: View?, focused: View?) {
        super.requestChildFocus(child, focused)
        if (child != null) {
            val position = getChildAdapterPosition(child)
            if (position != NO_POSITION) lastPosition = position
        }
    }

    override fun focusSearch(focused: View?, direction: Int): View? {
        val next = super.focusSearch(focused, direction)
        if (direction == FOCUS_LEFT || direction == FOCUS_RIGHT) {
            if (next == null || !isDescendant(next)) return focused
        }
        return next
    }

    private fun isDescendant(view: View): Boolean {
        var parent = view.parent
        while (parent != null) {
            if (parent === this) return true
            parent = parent.parent
        }
        return false
    }
}

class RowList(context: Context, topOffset: Int) : RecyclerView(context) {

    init {
        layoutManager = AlignLayoutManager(context, VERTICAL, topOffset)
        clipToPadding = false
        clipChildren = false
        itemAnimator = null
        overScrollMode = OVER_SCROLL_NEVER
        descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
    }

    override fun focusSearch(focused: View?, direction: Int): View? {
        val next = super.focusSearch(focused, direction)
        if (direction == FOCUS_DOWN && next == null) return focused
        return next
    }
}
