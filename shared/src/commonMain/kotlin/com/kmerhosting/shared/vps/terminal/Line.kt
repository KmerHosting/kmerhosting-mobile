package com.kmerhosting.shared.vps.terminal

/** One row of the terminal. */
class Line(cols: Int, fill: Long = CellStyle.PLAIN) {
    /** Unicode character of each cell; [EMPTY] was never written, [TAIL] is the second half of a wide character. */
    var codes = IntArray(cols)
        private set
    var styles = LongArray(cols).also { if (fill != 0L) it.fill(fill) }
        private set

    /** The row goes on with the one above: the text was cut by the width of the screen, not by the program. */
    var continues = false

    /** Accents and other marks added to a cell. */
    private var marks: MutableMap<Int, String>? = null

    val size: Int get() = codes.size

    fun mark(at: Int): String? = marks?.get(at)

    fun set(at: Int, code: Int, style: Long, mark: String? = null) {
        codes[at] = code
        styles[at] = style
        if (mark != null) marks = (marks ?: mutableMapOf()).also { it[at] = mark } else marks?.remove(at)
    }

    fun addMark(at: Int, code: Int) {
        val all = marks ?: mutableMapOf<Int, String>().also { marks = it }
        val before = all[at].orEmpty()
        // A few are enough; more would only fill the memory.
        if (before.length < 16) all[at] = buildString { append(before); appendCode(code) }
    }

    fun erase(from: Int, to: Int, fill: Long) {
        for (i in maxOf(from, 0) until minOf(to, size)) set(i, EMPTY, fill)
    }

    /** Moves the cells of [from] until the end by [by] places, inside `from until end`. */
    fun shift(from: Int, by: Int, fill: Long) {
        val old = copy()
        for (i in from until size) {
            val source = i - by
            if (source in from until size) set(i, old.codes[source], old.styles[source], old.mark(source)) else set(i, EMPTY, fill)
        }
    }

    fun copy(): Line = Line(0).also {
        it.codes = codes.copyOf()
        it.styles = styles.copyOf()
        it.continues = continues
        it.marks = marks?.toMutableMap()
    }

    fun resize(cols: Int) {
        if (cols == size) return
        if (cols < size) for (i in cols until size) marks?.remove(i)
        codes = codes.copyOf(cols)
        styles = styles.copyOf(cols)
        if (cols > 0 && codes[cols - 1] != TAIL && charWidth(codes[cols - 1]) == 2) set(cols - 1, EMPTY, styles[cols - 1])
    }

    /** Cells up to the last one that was written. */
    fun used(): Int {
        var end = size
        while (end > 0 && codes[end - 1] == EMPTY) end--
        return end
    }

    fun text(from: Int = 0, to: Int = size): String = buildString {
        for (i in maxOf(from, 0) until minOf(to, used())) {
            when (val code = codes[i]) {
                TAIL -> Unit
                EMPTY -> append(' ')
                else -> appendCode(code)
            }
            marks?.get(i)?.let(::append)
        }
    }

    companion object {
        const val EMPTY = 0
        const val TAIL = -1
    }
}
