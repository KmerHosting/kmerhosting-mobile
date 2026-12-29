package com.kmerhosting.shared.vps.terminal

/** Rows of one screen of the terminal, with the lines that left it by the top ([historyLimit] at most). */
internal class Grid(var cols: Int, var rows: Int, private val historyLimit: Int) {
    var screen = Array(rows) { Line(cols) }
        private set
    val history = ArrayDeque<Line>()

    /** Lines forgotten since the start: gives every line a number that never changes. */
    var forgotten = 0L
        private set

    fun line(index: Int): Line = if (index < history.size) history[index] else screen[index - history.size]

    /** The first line of the screen becomes history when it leaves. */
    fun scrollUp(top: Int, bottom: Int, count: Int, fill: Long) {
        repeat(minOf(count, bottom - top + 1)) {
            val gone = screen[top]
            deleteLines(top, bottom, 1, fill)
            if (top == 0 && historyLimit > 0) remember(gone)
        }
    }

    fun deleteLines(top: Int, bottom: Int, count: Int, fill: Long) {
        repeat(minOf(count, bottom - top + 1)) {
            for (y in top until bottom) screen[y] = screen[y + 1]
            screen[bottom] = Line(cols, fill)
        }
    }

    fun scrollDown(top: Int, bottom: Int, count: Int, fill: Long) {
        repeat(minOf(count, bottom - top + 1)) {
            for (y in bottom downTo top + 1) screen[y] = screen[y - 1]
            screen[top] = Line(cols, fill)
        }
    }

    private fun remember(line: Line) {
        history.addLast(line)
        if (history.size > historyLimit) {
            history.removeFirst()
            forgotten++
        }
    }

    fun clearHistory() {
        forgotten += history.size
        history.clear()
    }

    fun clear(fill: Long = CellStyle.PLAIN) {
        for (y in 0 until rows) screen[y] = Line(cols, fill)
    }

    /**
     * New size. The text follows the width when this screen has a history; the cursor stays on its character.
     * Returns the new place of the cursor, column then row.
     */
    fun resize(newCols: Int, newRows: Int, cursorX: Int, cursorY: Int): Pair<Int, Int> {
        var x = cursorX
        var y = cursorY
        if (newCols != cols) {
            if (historyLimit > 0) {
                val place = reflow(newCols, x, y)
                x = place.first
                y = place.second
            } else screen.forEach { it.resize(newCols) }
            cols = newCols
        }
        if (newRows < rows) {
            // The empty rows under the cursor go first, then the oldest rows go up.
            val up = maxOf(0, y - newRows + 1)
            if (historyLimit > 0) for (i in 0 until up) remember(screen[i])
            screen = Array(newRows) { screen[it + up] }
            y -= up
        } else if (newRows > rows) {
            val back = if (historyLimit > 0) minOf(history.size, newRows - rows) else 0
            val restored = List(back) { history.removeLast() }.asReversed()
            val old = screen
            screen = Array(newRows) { if (it < back) restored[it] else if (it - back < old.size) old[it - back] else Line(cols) }
            y += back
        }
        rows = newRows
        return minOf(x, cols - 1) to y.coerceIn(0, rows - 1)
    }

    /** Cuts the same text again for another width, history included. */
    private fun reflow(newCols: Int, cursorX: Int, cursorY: Int): Pair<Int, Int> {
        val last = maxOf(cursorY, screen.indexOfLast { it.used() > 0 })
        val old = history + screen.take(last + 1)
        val cursorLine = history.size + cursorY
        val fresh = mutableListOf<Line>()
        var place = 0 to 0
        var start = 0
        while (start < old.size) {
            var end = start + 1
            while (end < old.size && old[end].continues) end++
            var line = Line(newCols).also { it.continues = false }
            var at = 0
            fun next() {
                fresh += line
                line = Line(newCols).also { it.continues = true }
                at = 0
            }
            for (i in start until end) {
                val source = old[i]
                val used = if (i < end - 1) maxOf(source.used(), 1) else source.used()
                val stop = if (i == cursorLine) maxOf(used, cursorX) else used
                for (c in 0 until stop) {
                    if (i == cursorLine && c == cursorX) place = minOf(at, newCols - 1) to fresh.size
                    val code = source.codes[c]
                    if (code == Line.TAIL) continue
                    val width = if (code == Line.EMPTY) 1 else charWidth(code).coerceIn(1, newCols)
                    if (at + width > newCols) next()
                    line.set(at, code, source.styles[c], source.mark(c))
                    if (width == 2) line.set(at + 1, Line.TAIL, source.styles[c])
                    at += width
                }
                if (i == cursorLine && cursorX >= stop) place = minOf(at, newCols - 1) to fresh.size
            }
            fresh += line
            start = end
        }
        // Lines have new numbers from here, so a selection made before would point elsewhere.
        forgotten += history.size
        history.clear()
        val above = maxOf(0, fresh.size - rows)
        for (i in 0 until above) remember(fresh[i])
        screen = Array(rows) { fresh.getOrNull(above + it) ?: Line(newCols) }
        return place.first to maxOf(0, place.second - above)
    }
}
