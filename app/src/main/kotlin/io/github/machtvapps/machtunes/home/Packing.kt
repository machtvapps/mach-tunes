package io.github.machtvapps.machtunes.home

import io.github.machtvapps.machtunes.library.Entry
import io.github.machtvapps.machtunes.library.Shape
import io.github.machtvapps.machtunes.ui.ArtPlate
import io.github.machtvapps.machtunes.ui.CARD_GAP
import io.github.machtvapps.machtunes.ui.CategoryCard
import io.github.machtvapps.machtunes.ui.LabelCard

object Packing {
    const val BUDGET = 888

    fun width(entry: Entry): Int = CARD_GAP + when (entry.shape) {
        Shape.LABEL -> LabelCard.WIDTH
        Shape.CATEGORY -> CategoryCard.WIDTH
        else -> ArtPlate.SIZE
    }

    fun rows(entries: List<Entry>, budget: Int): List<List<Entry>> {
        val rows = ArrayList<List<Entry>>()
        var row = ArrayList<Entry>()
        var used = 0
        for (entry in entries) {
            val wide = width(entry)
            if (row.isNotEmpty() && used + wide > budget) {
                rows.add(row)
                row = ArrayList()
                used = 0
            }
            row.add(entry)
            used += wide
        }
        if (row.isNotEmpty()) rows.add(row)
        return rows
    }
}
