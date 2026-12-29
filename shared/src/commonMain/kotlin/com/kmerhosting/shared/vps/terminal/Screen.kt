package com.kmerhosting.shared.vps.terminal

/** Cells and cursor: what each request of the server changes on the screen. */
internal class Screen(var cols: Int, var rows: Int, history: Int, private val modes: Modes) {
    private val main = Grid(cols, rows, history)
    private val other = Grid(cols, rows, 0)
    var grid = main
        private set
    val alternate: Boolean get() = grid === other
    var cursorX = 0
        private set
    var cursorY = 0
        private set

    var style = CellStyle.PLAIN
    var top = 0
        private set
    var bottom = rows - 1
        private set

    /** The last column is written; the next character goes to the next line. */
    private var full = false

    /** Where "until the end of the row" starts: a row that was just completed has nothing left to erase. */
    val rest: Int get() = if (full) cols else cursorX
    var tabs = tabStops(cols)
        private set
    private var lastPrinted = ' '.code
    val drawing = booleanArrayOf(false, false)
    var charset = 0

    private class Saved(val x: Int, val y: Int, val style: Long, val full: Boolean, val origin: Boolean, val drawing: BooleanArray, val charset: Int)

    private var savedMain: Saved? = null
    private var savedOther: Saved? = null
    private var saved: Saved?
        get() = if (alternate) savedOther else savedMain
        set(value) = if (alternate) savedOther = value else savedMain = value

    fun resize(newCols: Int, newRows: Int) {
        if (newCols == cols && newRows == rows) return
        if (alternate) {
            val kept = savedMain
            val (x, y) = main.resize(newCols, newRows, kept?.x ?: 0, kept?.y ?: 0)
            savedMain = kept?.let { Saved(x, y, it.style, false, it.origin, it.drawing, it.charset) }
        } else other.resize(newCols, newRows, 0, 0)
        val (x, y) = grid.resize(newCols, newRows, cursorX, cursorY)
        cursorX = x
        cursorY = y
        if (newCols != cols) tabs = tabStops(newCols)
        cols = newCols
        rows = newRows
        top = 0
        bottom = rows - 1
        full = false
    }

    /** A new shell starts under the old text: what the old one had changed is undone. */
    fun prepareForNewSession() {
        if (alternate) showAlternate(false, saveCursor = true)
        softReset()
        cursorX = 0
        val last = (0 until rows).lastOrNull { grid.screen[it].used() > 0 }
        cursorY = last ?: 0
        if (last != null) index()
    }

    fun print(code: Int) {
        val shown = if (drawing[charset] && code in 0x5F..0x7E) LINE_DRAWING[code - 0x5F].code else code
        val width = charWidth(shown)
        if (width == 0) return addMark(shown)
        lastPrinted = code
        if (full && modes.wrap) newRow()
        full = false
        if (cursorX + width > cols) {
            if (!modes.wrap || width > cols) return
            newRow()
        }
        val line = grid.screen[cursorY]
        if (modes.insert) line.shift(cursorX, width, CellStyle.blank(style))
        separate(line, cursorX)
        separate(line, cursorX + width)
        line.set(cursorX, shown, style)
        if (width == 2) line.set(cursorX + 1, Line.TAIL, style)
        cursorX += width
        if (cursorX >= cols) {
            cursorX = cols - 1
            full = true
        }
    }

    fun repeatLast() = print(lastPrinted)

    private fun newRow() {
        cursorX = 0
        index()
        grid.screen[cursorY].continues = true
    }

    private fun addMark(code: Int) {
        val line = grid.screen[cursorY]
        var at = if (full) cursorX else cursorX - 1
        if (at > 0 && line.codes[at] == Line.TAIL) at--
        if (at >= 0 && line.codes[at] != Line.EMPTY) line.addMark(at, code)
    }

    /** Half a wide character means nothing: when a change starts at [at], the other half goes too. */
    private fun separate(line: Line, at: Int) {
        if (at in 1 until cols && line.codes[at] == Line.TAIL) {
            line.set(at - 1, Line.EMPTY, line.styles[at - 1])
            line.set(at, Line.EMPTY, line.styles[at])
        }
    }

    fun erase(y: Int, from: Int, to: Int) {
        val line = grid.screen[y]
        separate(line, from)
        separate(line, to)
        line.erase(from, to, CellStyle.blank(style))
        if (from == 0) line.continues = false
    }

    fun shift(by: Int) {
        val line = grid.screen[cursorY]
        separate(line, cursorX)
        if (by < 0) separate(line, minOf(cursorX - by, cols))
        line.shift(cursorX, by, CellStyle.blank(style))
        full = false
    }

    // Cursor

    fun moveTo(x: Int, y: Int) {
        val first = if (modes.origin) top else 0
        val last = if (modes.origin) bottom else rows - 1
        cursorX = x.coerceIn(0, cols - 1)
        cursorY = (y + first).coerceIn(first, last)
        full = false
    }

    /** Up or down without leaving the scrolling part when the cursor is inside it. */
    fun moveBy(lines: Int) {
        cursorY = if (lines < 0) maxOf(cursorY + lines, if (cursorY >= top) top else 0) else minOf(cursorY + lines, if (cursorY <= bottom) bottom else rows - 1)
        full = false
    }

    fun column(x: Int) {
        cursorX = x.coerceIn(0, cols - 1)
        full = false
    }

    fun index() {
        if (cursorY == bottom) grid.scrollUp(top, bottom, 1, CellStyle.blank(style)) else if (cursorY < rows - 1) cursorY++
        full = false
    }

    fun reverseIndex() {
        if (cursorY == top) grid.scrollDown(top, bottom, 1, CellStyle.blank(style)) else if (cursorY > 0) cursorY--
        full = false
    }

    fun saveCursor() {
        saved = Saved(cursorX, cursorY, style, full, modes.origin, drawing.copyOf(), charset)
    }

    fun restoreCursor() {
        val from = saved
        style = from?.style ?: CellStyle.PLAIN
        modes.origin = from?.origin ?: false
        drawing[0] = from?.drawing?.get(0) ?: false
        drawing[1] = from?.drawing?.get(1) ?: false
        charset = from?.charset ?: 0
        cursorX = (from?.x ?: 0).coerceIn(0, cols - 1)
        cursorY = (from?.y ?: 0).coerceIn(0, rows - 1)
        full = from?.full ?: false
    }

    fun tab(times: Int) = repeat(times) { column((cursorX + 1 until cols).firstOrNull { tabs[it] } ?: (cols - 1)) }
    fun backTab(times: Int) = repeat(times) { column((cursorX - 1 downTo 0).firstOrNull { tabs[it] } ?: 0) }

    // Screens and modes

    fun showAlternate(on: Boolean, saveCursor: Boolean) {
        if (on == alternate) return
        if (on) {
            // Kept in every case: the size may change while the other screen is shown.
            saveCursor()
            grid = other
            grid.clear()
        } else {
            val (x, y) = cursorX to cursorY
            grid = main
            if (saveCursor) restoreCursor() else {
                cursorX = x
                cursorY = y
            }
        }
        full = false
    }

    fun softReset() {
        modes.reset()
        style = CellStyle.PLAIN
        top = 0
        bottom = rows - 1
        full = false
        drawing.fill(false)
        charset = 0
    }

    fun fullReset() {
        if (alternate) showAlternate(false, saveCursor = false)
        softReset()
        main.clear()
        main.clearHistory()
        savedMain = null
        savedOther = null
        tabs = tabStops(cols)
        cursorX = 0
        cursorY = 0
    }

    fun setMargins(first: Int, last: Int) {
        if (first >= last) return
        top = first
        bottom = last
        moveTo(0, 0)
    }

    private companion object {
        const val LINE_DRAWING = " ◆▒␉␌␍␊°±␤␋┘┐┌└┼⎺⎻─⎼⎽├┤┴┬│≤≥π≠£·"
        fun tabStops(cols: Int) = BooleanArray(cols) { it > 0 && it % 8 == 0 }
    }
}
