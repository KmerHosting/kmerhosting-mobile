package com.kmerhosting.shared.vps.terminal

/** Numbers of a control sequence. A missing number is -1; [isSub] marks the ones written after a colon. */
internal class Params {
    private val values = IntArray(MAX)
    private val subs = BooleanArray(MAX)
    var size = 0
        private set

    fun clear() {
        size = 1
        values[0] = -1
        subs[0] = false
    }

    fun digit(value: Int) {
        val at = size - 1
        values[at] = (maxOf(values[at], 0) * 10 + value).coerceAtMost(99_999)
    }

    fun next(sub: Boolean) {
        if (size == MAX) return
        values[size] = -1
        subs[size] = sub
        size++
    }

    /** The number at [index], or [default] when it is absent. */
    fun get(index: Int, default: Int = 0): Int = if (index < size && values[index] >= 0) values[index] else default

    /** How many times: absent and zero both mean once. */
    fun count(index: Int = 0): Int = maxOf(1, get(index, 1))
    fun isSub(index: Int): Boolean = index < size && subs[index]

    private companion object {
        const val MAX = 32
    }
}

/** What the text of the server asks, once cut into pieces. */
internal interface Actions {
    fun print(code: Int)
    fun control(code: Int)
    fun escape(between: Char?, last: Char)

    /** `ESC [ prefix params between last`. */
    fun sequence(prefix: Char?, params: Params, between: Char?, last: Char)

    /** `ESC ] text`: title, colors. */
    fun command(text: String)

    /** `ESC P text`: questions about the terminal. */
    fun question(text: String)
}

/** Reads the output one character at a time; a sequence cut between two messages goes on with the next one. */
internal class Parser(private val actions: Actions) {
    private enum class State { Text, Escape, Sequence, Command, Question, Ignored }

    private var state = State.Text
    private val params = Params()
    private var prefix: Char? = null
    private var between: Char? = null
    private val text = StringBuilder()
    private var closing = false

    fun reset() {
        state = State.Text
        closing = false
    }

    fun read(code: Int) {
        when (state) {
            State.Text -> if (code < 0x20 || code == 0x7F) control(code) else if (code !in 0x80..0x9F) actions.print(code)
            State.Escape -> escape(code)
            State.Sequence -> sequence(code)
            State.Command, State.Question, State.Ignored -> string(code)
        }
    }

    private fun control(code: Int) {
        when (code) {
            ESC -> {
                state = State.Escape
                between = null
            }
            CANCEL, SUBSTITUTE -> state = State.Text
            else -> if (code != 0x7F) actions.control(code)
        }
    }

    private fun escape(code: Int) {
        when {
            code < 0x20 || code == 0x7F -> control(code)
            code in 0x20..0x2F -> between = code.toChar()
            between != null -> finish { actions.escape(between, code.toChar()) }
            code == '['.code -> {
                state = State.Sequence
                params.clear()
                prefix = null
            }
            code == ']'.code -> string(State.Command)
            code == 'P'.code -> string(State.Question)
            code == 'X'.code || code == '^'.code || code == '_'.code -> string(State.Ignored)
            else -> finish { actions.escape(null, code.toChar()) }
        }
    }

    private fun sequence(code: Int) {
        when (code) {
            in 0x30..0x39 -> params.digit(code - 0x30)
            ';'.code -> params.next(sub = false)
            ':'.code -> params.next(sub = true)
            in 0x3C..0x3F -> prefix = code.toChar()
            in 0x20..0x2F -> between = code.toChar()
            in 0x40..0x7E -> finish { actions.sequence(prefix, params, between, code.toChar()) }
            else -> if (code < 0x20 || code == 0x7F) control(code) else state = State.Text
        }
    }

    private fun string(kind: State) {
        state = kind
        closing = false
        text.clear()
    }

    private fun string(code: Int) {
        when {
            closing -> {
                val kind = state
                closing = false
                end(kind)
                if (code != '\\'.code) {
                    // Not the end mark: the string was cut and another sequence starts here.
                    state = State.Escape
                    between = null
                    escape(code)
                }
            }
            code == ESC -> closing = true
            code == BELL && state == State.Command -> end(state)
            code == CANCEL || code == SUBSTITUTE -> state = State.Text
            code >= 0x20 && text.length < 4_096 -> text.appendCode(code)
        }
    }

    private fun end(kind: State) = finish {
        when (kind) {
            State.Command -> actions.command(text.toString())
            State.Question -> actions.question(text.toString())
            else -> Unit
        }
    }

    private inline fun finish(action: () -> Unit) {
        state = State.Text
        action()
    }

    private companion object {
        const val BELL = 0x07
        const val CANCEL = 0x18
        const val SUBSTITUTE = 0x1A
        const val ESC = 0x1B
    }
}
