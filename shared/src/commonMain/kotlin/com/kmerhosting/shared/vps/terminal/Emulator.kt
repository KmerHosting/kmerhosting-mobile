package com.kmerhosting.shared.vps.terminal

/**
 * Terminal of the xterm family (`TERM=xterm-256color`): turns the output of the server into rows of cells.
 * It knows what shells, editors and monitors use. Not safe for several threads: feed it and draw it from one.
 */
class Emulator(
    cols: Int = 80,
    rows: Int = 24,
    history: Int = 2_000,
    /** Background and text colors told to the programs that ask, 0xRRGGBB. */
    private val background: Int = 0x262626,
    private val foreground: Int = 0xF7F7F7,
    /** Answers that some programs wait for: to send like key presses. */
    private val onAnswer: (String) -> Unit = {},
) {
    private val modes = Modes()
    private val screen = Screen(cols, rows, history, modes)
    private val parser = Parser(Reader())
    private val decoder = Utf8()
    private var highHalf = 0

    var title = ""
        private set
    val cols: Int get() = screen.cols
    val rows: Int get() = screen.rows
    val cursorX: Int get() = screen.cursorX
    val cursorY: Int get() = screen.cursorY
    val cursorVisible: Boolean get() = modes.cursorVisible
    val applicationCursor: Boolean get() = modes.applicationCursor
    val bracketedPaste: Boolean get() = modes.bracketedPaste

    /** A full-screen program (editor, monitor, pager) is open. */
    val alternate: Boolean get() = screen.alternate

    /** Lines above the screen. */
    val historySize: Int get() = screen.grid.history.size

    /** History and screen together. */
    val lineCount: Int get() = historySize + rows

    /** Number of the oldest line, so a line keeps its number when older ones are forgotten. */
    val firstLine: Long get() = screen.grid.forgotten

    fun line(index: Int): Line = screen.grid.line(index)

    fun feed(text: String) {
        for (char in text) when {
            char.isHighSurrogate() -> highHalf = char.code
            char.isLowSurrogate() && highHalf != 0 -> {
                parser.read(0x10000 + (highHalf - 0xD800 shl 10) + (char.code - 0xDC00))
                highHalf = 0
            }
            else -> {
                highHalf = 0
                parser.read(char.code)
            }
        }
    }

    /** Same thing for raw bytes: a character may be cut between two calls. */
    fun feed(bytes: ByteArray) = decoder.decode(bytes, parser::read)

    fun resize(cols: Int, rows: Int) = screen.resize(cols, rows)

    /** A new shell starts under the old text: what the old one had changed is undone. */
    fun prepareForNewSession() {
        parser.reset()
        screen.prepareForNewSession()
    }

    /** Text between two places, end excluded. Lines are counted from [firstLine]. A line cut by the width stays one line. */
    fun text(fromLine: Long, fromCol: Int, toLine: Long, toCol: Int): String = buildString {
        val start = maxOf(fromLine, firstLine)
        val end = minOf(toLine, firstLine + lineCount - 1)
        for (number in start..end) {
            val line = line((number - firstLine).toInt())
            if (number > start && !line.continues) append('\n')
            append(line.text(if (number == fromLine) fromCol else 0, if (number == toLine) toCol else line.size))
        }
    }

    /** Everything, history included, without the empty lines of the end. */
    fun text(): String = text(firstLine, 0, firstLine + lineCount - 1, cols).trimEnd()

    // What the server asks

    private fun mode(prefix: Char?, number: Int, on: Boolean) {
        if (prefix == null) {
            if (number == 4) modes.insert = on else if (number == 20) modes.newLine = on
            return
        }
        if (prefix != '?') return
        when (number) {
            6 -> {
                modes.origin = on
                screen.moveTo(0, 0)
            }
            47, 1047 -> screen.showAlternate(on, saveCursor = false)
            1048 -> if (on) screen.saveCursor() else screen.restoreCursor()
            1049 -> screen.showAlternate(on, saveCursor = true)
            else -> modes.set(number, on)
        }
    }

    private fun answerMode(prefix: Char?, number: Int) {
        val on = if (prefix == '?') when (number) {
            47, 1047, 1049 -> alternate
            else -> modes.get(number)
        } else when (number) { 4 -> modes.insert; 20 -> modes.newLine; else -> null }
        onAnswer("\u001b[${prefix ?: ""}$number;${when (on) { null -> 0; true -> 1; false -> 2 }}\$y")
    }

    private inner class Reader : Actions {
        override fun print(code: Int) = screen.print(code)

        override fun control(code: Int) {
            when (code) {
                0x08 -> screen.column(screen.cursorX - 1)
                0x09 -> screen.tab(1)
                0x0A, 0x0B, 0x0C -> {
                    screen.index()
                    if (modes.newLine) screen.column(0)
                }
                0x0D -> screen.column(0)
                0x0E -> screen.charset = 1
                0x0F -> screen.charset = 0
            }
        }

        override fun escape(between: Char?, last: Char) {
            when (between) {
                null -> when (last) {
                    '7' -> screen.saveCursor()
                    '8' -> screen.restoreCursor()
                    'D' -> screen.index()
                    'E' -> { screen.column(0); screen.index() }
                    'H' -> screen.tabs[screen.cursorX] = true
                    'M' -> screen.reverseIndex()
                    'Z' -> onAnswer(DEVICE)
                    'c' -> {
                        screen.fullReset()
                        title = ""
                    }
                }
                '(' -> screen.drawing[0] = last == '0'
                ')' -> screen.drawing[1] = last == '0'
                '#' -> if (last == '8') for (y in 0 until rows) for (x in 0 until cols) screen.grid.screen[y].set(x, 'E'.code, CellStyle.PLAIN)
                else -> Unit
            }
        }

        override fun sequence(prefix: Char?, params: Params, between: Char?, last: Char) {
            when {
                between == '$' && last == 'p' -> answerMode(prefix, params.get(0))
                between == '!' && last == 'p' -> screen.softReset()
                between != null -> Unit
                last == 'h' || last == 'l' -> for (i in 0 until params.size) mode(prefix, params.get(i), last == 'h')
                last == 'J' -> eraseScreen(params.get(0))
                last == 'K' -> when (params.get(0)) {
                    0 -> screen.erase(screen.cursorY, screen.cursorX, cols)
                    1 -> screen.erase(screen.cursorY, 0, screen.cursorX + 1)
                    2 -> screen.erase(screen.cursorY, 0, cols)
                }
                last == 'c' -> if (prefix == null) onAnswer(DEVICE) else if (prefix == '>') onAnswer("\u001b[>0;276;0c")
                last == 'n' -> when (params.get(0)) {
                    5 -> if (prefix == null) onAnswer("\u001b[0n")
                    6 -> onAnswer("\u001b[${prefix ?: ""}${screen.cursorY + 1 - if (modes.origin) screen.top else 0};${screen.cursorX + 1}R")
                }
                prefix == null -> plain(params, last)
            }
        }

        private fun plain(params: Params, last: Char) {
            val fill = CellStyle.blank(screen.style)
            val count = params.count()
            when (last) {
                '@' -> screen.shift(minOf(count, cols - screen.cursorX))
                'P' -> screen.shift(-minOf(count, cols - screen.cursorX))
                'X' -> screen.erase(screen.cursorY, screen.cursorX, minOf(cols, screen.cursorX + count))
                'A' -> screen.moveBy(-count)
                'B', 'e' -> screen.moveBy(count)
                'C', 'a' -> screen.column(screen.cursorX + count)
                'D' -> screen.column(screen.cursorX - count)
                'E' -> { screen.moveBy(count); screen.column(0) }
                'F' -> { screen.moveBy(-count); screen.column(0) }
                'G', '`' -> screen.column(count - 1)
                'H', 'f' -> screen.moveTo(params.count(1) - 1, count - 1)
                'd' -> screen.moveTo(screen.cursorX, count - 1)
                'I' -> screen.tab(minOf(count, cols))
                'Z' -> screen.backTab(minOf(count, cols))
                'L' -> if (screen.cursorY in screen.top..screen.bottom) { screen.grid.scrollDown(screen.cursorY, screen.bottom, count, fill); screen.column(0) }
                // Lines deleted under the first one are not history.
                'M' -> if (screen.cursorY in screen.top..screen.bottom) { screen.grid.deleteLines(screen.cursorY, screen.bottom, count, fill); screen.column(0) }
                'S' -> screen.grid.scrollUp(screen.top, screen.bottom, count, fill)
                'T' -> screen.grid.scrollDown(screen.top, screen.bottom, count, fill)
                'b' -> repeat(minOf(count, cols * rows)) { screen.repeatLast() }
                'g' -> if (params.get(0) == 3) screen.tabs.fill(false) else if (params.get(0) == 0) screen.tabs[screen.cursorX] = false
                'm' -> screen.style = restyle(screen.style, params)
                'r' -> screen.setMargins(params.count(0) - 1, minOf(params.get(1).let { if (it == 0) rows else it }, rows) - 1)
                's' -> screen.saveCursor()
                'u' -> screen.restoreCursor()
                't' -> if (params.get(0) == 18) onAnswer("\u001b[8;$rows;${cols}t")
            }
        }

        private fun eraseScreen(what: Int) {
            when (what) {
                0 -> {
                    screen.erase(screen.cursorY, screen.cursorX, cols)
                    for (y in screen.cursorY + 1 until rows) screen.erase(y, 0, cols)
                }
                1 -> {
                    for (y in 0 until screen.cursorY) screen.erase(y, 0, cols)
                    screen.erase(screen.cursorY, 0, screen.cursorX + 1)
                }
                2 -> for (y in 0 until rows) screen.erase(y, 0, cols)
                3 -> screen.grid.clearHistory()
            }
        }

        override fun command(text: String) {
            val number = text.substringBefore(';')
            val value = text.substringAfter(';', "")
            when (number) {
                "0", "2" -> title = value
                "10" -> if (value == "?") onAnswer(color(10, foreground))
                "11" -> if (value == "?") onAnswer(color(11, background))
            }
        }

        // Editors go on faster with a plain "I do not know" than with silence.
        override fun question(text: String) {
            if (text.startsWith("\$q")) onAnswer("\u001bP0\$r\u001b\\") else if (text.startsWith("+q")) onAnswer("\u001bP0+r\u001b\\")
        }

        private fun color(number: Int, value: Int): String {
            fun part(shift: Int) = (value shr shift and 0xFF).toString(16).padStart(2, '0').let { it + it }
            return "\u001b]$number;rgb:${part(16)}/${part(8)}/${part(0)}\u001b\\"
        }
    }

    private companion object {
        /** "VT100 with advanced video", what xterm.js answers too. */
        const val DEVICE = "\u001b[?1;2c"
    }
}
