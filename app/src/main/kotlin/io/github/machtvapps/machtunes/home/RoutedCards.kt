package io.github.machtvapps.machtunes.home

import io.github.machtvapps.machtunes.library.Entry
import io.github.machtvapps.machtunes.ui.CardListener

class RoutedCards(private val routes: Map<String, CardListener>) : CardListener {
    override fun onCardClicked(entry: Entry) {
        routes[entry.id]?.onCardClicked(entry)
    }

    override fun onCardMenu(entry: Entry) {
        routes[entry.id]?.onCardMenu(entry)
    }
}
