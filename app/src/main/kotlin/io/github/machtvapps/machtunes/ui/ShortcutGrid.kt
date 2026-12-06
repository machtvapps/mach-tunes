package io.github.machtvapps.machtunes.ui

import android.content.Context
import android.widget.LinearLayout
import androidx.recyclerview.widget.RecyclerView

fun shortcutAfter(keys: List<String>, key: String?, place: Int): Int =
    keys.indexOf(key).takeIf { it >= 0 } ?: place.coerceAtMost(keys.lastIndex)

class ShortcutGrid(context: Context) : LinearLayout(context) {
    private val tiles = ArrayList<QuickRow>()
    private var keys: List<String> = emptyList()

    init {
        orientation = VERTICAL
        clipChildren = false
        clipToPadding = false
        layoutParams = RecyclerView.LayoutParams(-1, -2).apply {
            leftMargin = dp(48)
            rightMargin = dp(48)
            bottomMargin = dp(8)
        }
    }

    val focusedPlace: Int get() = tiles.indexOfFirst { it.hasFocus() }

    val focusedKey: String? get() = keys.getOrNull(focusedPlace)

    fun focusShortcut(key: String?, place: Int): Boolean = tiles.getOrNull(shortcutAfter(keys, key, place))?.requestFocus() == true

    fun set(items: List<Quick>) {
        removeAllViews()
        tiles.clear()
        keys = items.map { it.key }
        items.chunked(COLUMNS).forEachIndexed { place, chunk ->
            val line = LinearLayout(context)
            line.orientation = HORIZONTAL
            line.clipChildren = false
            chunk.forEachIndexed { column, quick ->
                val row = QuickRow(context)
                row.bind(quick)
                tiles.add(row)
                line.addView(row, LayoutParams(dp(TILE_WIDTH), dp(TILE_HEIGHT)).apply { if (column > 0) leftMargin = dp(GAP) })
            }
            addView(line, LayoutParams(-2, -2).apply { if (place > 0) topMargin = dp(GAP) })
        }
    }

    private companion object {
        const val COLUMNS = 4
        const val TILE_WIDTH = 207
        const val TILE_HEIGHT = 48
        const val GAP = 12
    }
}
