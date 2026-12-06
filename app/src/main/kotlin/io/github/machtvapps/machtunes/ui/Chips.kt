package io.github.machtvapps.machtunes.ui

import android.content.Context
import android.graphics.Rect

fun entryChip(lit: List<Boolean>): Int = lit.indexOf(true).coerceAtLeast(0)

class Chip(val label: String, val lit: () -> Boolean, val open: () -> Unit)

class ChipStrip(context: Context, private val chips: List<Chip>) : PillStrip(context) {
    private val pills = chips.map { chip ->
        Pill(context, chip.label).also { pill ->
            pill.setOnClickListener {
                chip.open()
                refresh()
            }
        }
    }

    init {
        pills.forEachIndexed { place, pill ->
            addView(pill, LayoutParams(-2, dp(PillSize.COMPACT.height)).apply { if (place > 0) leftMargin = dp(8) })
        }
        refresh()
    }

    val focusedChip: Int get() = pills.indexOfFirst { it.isFocused }

    fun refresh() {
        pills.forEachIndexed { place, pill -> pill.lit = chips[place].lit() }
    }

    override fun onRequestFocusInDescendants(direction: Int, previouslyFocusedRect: Rect?): Boolean =
        pills.getOrNull(entryChip(pills.map { it.lit }))?.requestFocus() == true || super.onRequestFocusInDescendants(direction, previouslyFocusedRect)

    fun focusChip(place: Int) {
        pills.getOrNull(place)?.requestFocus()
    }
}
