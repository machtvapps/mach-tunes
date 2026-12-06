package io.github.machtvapps.machtunes.nowplaying

enum class Swap { NONE, LYRICS, NOTES, CHAPTERS }

fun toggle(current: Swap, pressed: Swap): Swap = if (current == pressed) Swap.NONE else pressed
