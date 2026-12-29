package com.kmerhosting.shared.vps.terminal

/** Keys that are not text. [code] and [tilde] are the two ways xterm names them. */
enum class TerminalKey(internal val code: Char? = null, internal val tilde: Int = 0) {
    Up('A'), Down('B'), Right('C'), Left('D'), Home('H'), End('F'),
    Insert(tilde = 2), Delete(tilde = 3), PageUp(tilde = 5), PageDown(tilde = 6),
    F1('P'), F2('Q'), F3('R'), F4('S'), F5(tilde = 15), F6(tilde = 17), F7(tilde = 18), F8(tilde = 19),
    F9(tilde = 20), F10(tilde = 21), F11(tilde = 23), F12(tilde = 24),
}

/** What a real terminal would send for a key, a character or a paste. */
object TerminalKeys {
    const val ESCAPE = "\u001b"
    const val TAB = "\t"
    const val BACK_TAB = "\u001b[Z"
    const val ENTER = "\r"
    const val BACKSPACE = "\u007f"

    fun key(key: TerminalKey, application: Boolean, ctrl: Boolean = false, alt: Boolean = false, shift: Boolean = false): String {
        val held = 1 + (if (shift) 1 else 0) + (if (alt) 2 else 0) + (if (ctrl) 4 else 0)
        val function = key in TerminalKey.F1..TerminalKey.F4
        return when {
            key.code == null -> if (held > 1) "\u001b[${key.tilde};$held~" else "\u001b[${key.tilde}~"
            held > 1 -> "\u001b[1;$held${key.code}"
            function || application -> "\u001bO${key.code}"
            else -> "\u001b[${key.code}"
        }
    }

    /** Typed text. Ctrl and Alt apply to its first character only. */
    fun text(text: String, ctrl: Boolean = false, alt: Boolean = false): String {
        val typed = text.replace("\r\n", "\r").replace('\n', '\r')
        if (typed.isEmpty() || (!ctrl && !alt)) return typed
        val first = if (ctrl) control(typed[0]) else typed[0]
        return (if (alt) ESCAPE else "") + first + typed.substring(1)
    }

    private fun control(char: Char): Char = when (char) {
        in 'a'..'z', in '@'..'_' -> (char.code and 0x1F).toChar()
        ' ' -> '\u0000'
        '/', '-' -> '\u001f'
        '?' -> '\u007f'
        else -> char
    }

    /** Pasted text. [bracketed]: the program asked to know where it starts and ends. */
    fun paste(text: String, bracketed: Boolean): String {
        val clean = text(text)
        // An end mark hidden in the text would let the rest run as if it was typed.
        return if (bracketed) "\u001b[200~" + clean.replace("\u001b", "") + "\u001b[201~" else clean
    }

    /** Lines of a text to paste; the last line end does not count as one more. */
    fun lines(text: String): List<String> = text.replace("\r\n", "\n").replace('\r', '\n').trimEnd('\n').split('\n')

    /** Pieces small enough for one message, without cutting a character in two. */
    internal fun pieces(text: String, size: Int = 2_048): List<String> = buildList {
        var start = 0
        while (start < text.length) {
            var end = minOf(text.length, start + size)
            if (end < text.length && text[end - 1].isHighSurrogate()) end--
            add(text.substring(start, end))
            start = end
        }
    }
}

/**
 * Keyboards of phones do not send keys, they edit a text. This turns an edit into key presses: a correction by
 * the keyboard becomes as many backspaces as needed, then the new letters.
 */
object TypedChange {
    /** Kept in the hidden field, so there is always something to erase. */
    const val REST = "        "

    class Change(val erased: Int, val added: String)

    fun of(before: String, after: String): Change {
        var same = 0
        while (same < before.length && same < after.length && before[same] == after[same]) same++
        if (same > 0 && before[same - 1].isHighSurrogate()) same--
        val erased = before.substring(same).count { !it.isLowSurrogate() }
        return Change(erased, after.substring(same))
    }
}
