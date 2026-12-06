package io.github.machtvapps.machtunes.library

enum class Shape { SQUARE, ROUND, LABEL, CATEGORY }

class Entry(
    val id: String,
    val title: String,
    val artUrl: String?,
    val progress: Float = 0f,
    val dimmed: Boolean = false,
    val subtitle: String? = null,
    val shape: Shape = Shape.SQUARE,
    val cover: (suspend () -> String?)? = null,
    val decade: Int? = null
)
