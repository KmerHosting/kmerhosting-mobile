package com.kmerhosting.shared.vps.terminal

/** Switches that the programs turn on and off. */
internal class Modes {
    var insert = false
    var newLine = false
    var origin = false
    var wrap = true
        private set
    var applicationCursor = false
        private set
    var bracketedPaste = false
        private set
    var cursorVisible = true
        private set

    fun set(number: Int, on: Boolean) {
        when (number) {
            1 -> applicationCursor = on
            7 -> wrap = on
            25 -> cursorVisible = on
            2004 -> bracketedPaste = on
        }
    }

    /** State of a private mode; null for one that this terminal does not have. */
    fun get(number: Int): Boolean? = when (number) {
        1 -> applicationCursor
        6 -> origin
        7 -> wrap
        25 -> cursorVisible
        2004 -> bracketedPaste
        else -> null
    }

    fun reset() {
        insert = false
        newLine = false
        origin = false
        wrap = true
        applicationCursor = false
        bracketedPaste = false
        cursorVisible = true
    }
}

/** `ESC [ … m`: colors and effects of the text that follows. */
internal fun restyle(style: Long, params: Params): Long {
    var now = style
    var i = 0
    while (i < params.size) {
        when (val code = params.get(i)) {
            0 -> now = CellStyle.PLAIN
            1 -> now = now or CellStyle.BOLD
            2 -> now = now or CellStyle.FAINT
            3 -> now = now or CellStyle.ITALIC
            4 -> now = if (params.isSub(i + 1) && params.get(i + 1) == 0) now and CellStyle.UNDERLINE.inv() else now or CellStyle.UNDERLINE
            7 -> now = now or CellStyle.INVERSE
            8 -> now = now or CellStyle.HIDDEN
            9 -> now = now or CellStyle.STRIKE
            21 -> now = now or CellStyle.UNDERLINE
            22 -> now = now and (CellStyle.BOLD or CellStyle.FAINT).inv()
            23 -> now = now and CellStyle.ITALIC.inv()
            24 -> now = now and CellStyle.UNDERLINE.inv()
            27 -> now = now and CellStyle.INVERSE.inv()
            28 -> now = now and CellStyle.HIDDEN.inv()
            29 -> now = now and CellStyle.STRIKE.inv()
            in 30..37 -> now = CellStyle.withForeground(now, CellStyle.indexed(code - 30))
            39 -> now = CellStyle.withForeground(now, CellStyle.DEFAULT_COLOR)
            in 40..47 -> now = CellStyle.withBackground(now, CellStyle.indexed(code - 40))
            49 -> now = CellStyle.withBackground(now, CellStyle.DEFAULT_COLOR)
            in 90..97 -> now = CellStyle.withForeground(now, CellStyle.indexed(code - 82))
            in 100..107 -> now = CellStyle.withBackground(now, CellStyle.indexed(code - 92))
            38, 48, 58 -> {
                val (color, end) = longColor(params, i)
                if (color != null && code != 58) now = if (code == 38) CellStyle.withForeground(now, color) else CellStyle.withBackground(now, color)
                i = end
            }
        }
        i++
        // What follows a colon only completes the number before it.
        while (params.isSub(i)) i++
    }
    return now
}

/** `38;5;n`, `38;2;r;g;b`, and the same with colons (`38:2::r:g:b`). Returns the color and the place of its last number. */
private fun longColor(params: Params, at: Int): Pair<Int?, Int> {
    var last = at
    if (params.isSub(at + 1)) while (params.isSub(last + 1)) last++
    val colons = last > at
    return when (params.get(at + 1)) {
        5 -> CellStyle.indexed(params.get(at + 2)) to if (colons) last else at + 2
        2 -> {
            val first = if (colons && last - at >= 5) at + 3 else at + 2
            CellStyle.rgb(params.get(first), params.get(first + 1), params.get(first + 2)) to if (colons) last else at + 4
        }
        else -> null to if (colons) last else at + 1
    }
}
