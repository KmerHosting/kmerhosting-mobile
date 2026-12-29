package com.kmerhosting.shared.vps.terminal

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class EmulatorTest {
    private val answers = StringBuilder()
    private fun terminal(cols: Int = 10, rows: Int = 4, history: Int = 100) = Emulator(cols, rows, history) { answers.append(it) }

    /** The screen as text, one string per row, without what is empty at the end. */
    private fun Emulator.shown() = (0 until rows).map { line(historySize + it).text().trimEnd() }
    private fun Emulator.styleAt(x: Int, y: Int) = line(historySize + y).styles[x]
    private fun Emulator.cursor() = cursorX to cursorY

    @Test fun textWrapsAndScrolls() {
        val t = terminal()
        t.feed("one\r\n0123456789ab\r\nthree\r\nfour")
        assertEquals(listOf("0123456789", "ab", "three", "four"), t.shown())
        assertEquals(1, t.historySize)
        assertTrue(t.line(2).continues)
        assertEquals("one\n0123456789ab\nthree\nfour", t.text())
    }

    @Test fun lastColumnWaitsForTheNextCharacter() {
        val t = terminal()
        t.feed("0123456789")
        assertEquals(9 to 0, t.cursor())
        t.feed("\u001b[K")
        assertEquals("0123456789", t.shown()[0])
        t.feed("\r\nx")
        assertEquals(listOf("0123456789", "x", "", ""), t.shown())
        t.feed("\u001b[?7l\u001b[1;9Habcdef")
        assertEquals("01234567af", t.shown()[0])
    }

    @Test fun cursorMovesStayOnTheScreen() {
        val t = terminal()
        t.feed("\u001b[99;99H"); assertEquals(9 to 3, t.cursor())
        t.feed("\u001b[2A\u001b[3D"); assertEquals(6 to 1, t.cursor())
        t.feed("\u001b[H\u001b[B\u001b[5C"); assertEquals(5 to 1, t.cursor())
        t.feed("\u001b[3G"); assertEquals(2 to 1, t.cursor())
        t.feed("\u001b[4d"); assertEquals(2 to 3, t.cursor())
        t.feed("\u001b[F"); assertEquals(0 to 2, t.cursor())
        t.feed("\t"); assertEquals(8 to 2, t.cursor())
        t.feed("\u001b[Z"); assertEquals(0 to 2, t.cursor())
    }

    @Test fun eraseInsertAndDelete() {
        val t = terminal()
        t.feed("abcdefghij\u001b[1;4H\u001b[2P")
        assertEquals("abcfghij", t.shown()[0])
        t.feed("\u001b[2@"); assertEquals("abc  fghij", t.shown()[0])
        t.feed("\u001b[3X"); assertEquals("abc   ghij", t.shown()[0])
        t.feed("\u001b[1K"); assertEquals("    ".padEnd(6) + "ghij", t.shown()[0])
        t.feed("\u001b[K"); assertEquals("", t.shown()[0])
        t.feed("\u001b[H1\r\n2\r\n3\r\n4\u001b[2;1H\u001b[L"); assertEquals(listOf("1", "", "2", "3"), t.shown())
        t.feed("\u001b[2M"); assertEquals(listOf("1", "3", "", ""), t.shown())
        t.feed("\u001b[J"); assertEquals(listOf("1", "", "", ""), t.shown())
        t.feed("\u001b[2J"); assertEquals(listOf("", "", "", ""), t.shown())
        assertEquals(0, t.historySize)
    }

    @Test fun insertModeAndRepeat() {
        val t = terminal()
        t.feed("abc\u001b[1G\u001b[4hXY\u001b[4lZ"); assertEquals("XYZbc", t.shown()[0])
        t.feed("\u001b[2;1H-\u001b[4b"); assertEquals("-----", t.shown()[1])
    }

    @Test fun scrollRegionKeepsTheRest() {
        val t = terminal()
        t.feed("top\r\na\r\nb\r\nend\u001b[2;3r")
        assertEquals(0 to 0, t.cursor())
        t.feed("\u001b[3;1H\nc"); assertEquals(listOf("top", "b", "c", "end"), t.shown())
        t.feed("\u001b[2;1H\u001bM"); assertEquals(listOf("top", "", "b", "end"), t.shown())
        assertEquals(0, t.historySize)
        t.feed("\u001b[?6h\u001b[1;1Hx"); assertEquals("x", t.shown()[1])
    }

    @Test fun colorsAndEffects() {
        val t = terminal(cols = 40)
        t.feed("\u001b[1;31ma\u001b[0;38;5;208mb\u001b[48;2;1;2;3mc\u001b[38:2::9:8:7md\u001b[39;49;2;4;7me\u001b[22;24;27mf\u001b[mg\u001b[97;101mh\u001b[4:3mi\u001b[4:0mj")
        assertEquals(CellStyle.withForeground(CellStyle.BOLD, CellStyle.indexed(1)), t.styleAt(0, 0))
        assertEquals(CellStyle.indexed(208), CellStyle.foreground(t.styleAt(1, 0)))
        assertEquals(0xFF8700, CellStyle.value(CellStyle.indexed(208)))
        assertEquals(CellStyle.rgb(1, 2, 3), CellStyle.background(t.styleAt(2, 0)))
        assertEquals(CellStyle.rgb(9, 8, 7), CellStyle.foreground(t.styleAt(3, 0)))
        assertEquals(CellStyle.FAINT or CellStyle.UNDERLINE or CellStyle.INVERSE, t.styleAt(4, 0))
        assertEquals(CellStyle.PLAIN, t.styleAt(5, 0))
        assertEquals(CellStyle.PLAIN, t.styleAt(6, 0))
        assertEquals(CellStyle.indexed(15) to CellStyle.indexed(9), CellStyle.foreground(t.styleAt(7, 0)) to CellStyle.background(t.styleAt(7, 0)))
        assertTrue(CellStyle.has(t.styleAt(8, 0), CellStyle.UNDERLINE))
        assertFalse(CellStyle.has(t.styleAt(9, 0), CellStyle.UNDERLINE))
        // Erasing keeps the background and nothing else.
        t.feed("\u001b[1;44m\u001b[2;1H\u001b[K")
        assertEquals(CellStyle.withBackground(0, CellStyle.indexed(4)), t.styleAt(20, 1))
    }

    @Test fun fullScreenProgramLeavesTheTextAsItWas() {
        val t = terminal()
        t.feed("$ vim\r\n\u001b[?1049h\u001b[?1h\u001b[?25l\u001b[H~\r\n~")
        assertTrue(t.alternate && t.applicationCursor && !t.cursorVisible)
        assertEquals(listOf("~", "~", "", ""), t.shown())
        repeat(20) { t.feed("\r\nline $it") }
        assertEquals(0, t.historySize)
        t.feed("\u001b[?1l\u001b[?25h\u001b[?1049l")
        assertEquals(listOf("$ vim", "", "", ""), t.shown())
        assertEquals(0 to 1, t.cursor())
        assertTrue(!t.alternate && !t.applicationCursor && t.cursorVisible)
    }

    @Test fun wideCharactersAndMarks() {
        val t = terminal()
        t.feed("a漢字e\u0301👍")
        assertEquals("a漢字e\u0301👍", t.shown()[0])
        assertEquals(8 to 0, t.cursor())
        // Writing over half of a wide character removes all of it.
        t.feed("\u001b[1;3Hx"); assertEquals("a x字e\u0301👍", t.shown()[0])
        // No room for it at the end of the row.
        t.feed("\u001b[2;10H漢"); assertEquals("漢", t.shown()[2])
    }

    @Test fun bytesAndSequencesCutAnywhere() {
        val bytes = "é漢👍\u001b[1;32mok\u001b]0;root@vps\u0007".encodeToByteArray()
        for (cut in bytes.indices) {
            val t = terminal()
            t.feed(bytes.copyOfRange(0, cut))
            t.feed(bytes.copyOfRange(cut, bytes.size))
            assertEquals("é漢👍ok", t.shown()[0])
            assertEquals("root@vps", t.title)
        }
        val t = terminal()
        t.feed(byteArrayOf(0xC3.toByte(), 'a'.code.toByte(), 0xFF.toByte()))
        assertEquals("\uFFFDa\uFFFD", t.shown()[0])
    }

    @Test fun answersToQuestions() {
        val t = terminal()
        t.feed("ab\u001b[6n\u001b[5n\u001b[c\u001b[>c\u001b[?2004h\u001b[?2004\$p\u001b[?2026\$p\u001b[18t\u001b]11;?\u0007")
        assertEquals("\u001b[1;3R\u001b[0n\u001b[?1;2c\u001b[>0;276;0c\u001b[?2004;1\$y\u001b[?2026;0\$y\u001b[8;4;10t\u001b]11;rgb:2626/2626/2626\u001b\\", answers.toString())
        assertTrue(t.bracketedPaste)
    }

    @Test fun unknownSequencesShowNothing() {
        val t = terminal(cols = 20)
        t.feed("\u001bP+q544e\u001b\\\u001b_secret\u001b\\\u001b]8;;http://x\u001b\\link\u001b]8;;\u0007\u001b[?1000;1006h\u001b[>4;2m\u001b[?u\u001b(0qx\u001b(B.\u001b=\u001b>\u001b[2 q")
        assertEquals("link─│.", t.shown()[0])
    }

    @Test fun historyHasALimitAndStableNumbers() {
        val t = terminal(history = 5)
        repeat(20) { t.feed("$it\r\n") }
        assertEquals(5, t.historySize)
        assertEquals("12", t.line(0).text())
        assertEquals(12L, t.firstLine)
        assertEquals("13\n1", t.text(13, 0, 14, 1))
        t.feed("\u001b[3J")
        assertEquals(0, t.historySize)
        assertEquals(17L, t.firstLine)
    }

    @Test fun heightChangeMovesLinesInAndOutOfTheHistory() {
        val t = terminal()
        t.feed("1\r\n2\r\n3\r\n$ ls")
        t.resize(10, 2)
        assertEquals(listOf("3", "$ ls"), t.shown())
        assertEquals(4 to 1, t.cursor())
        t.resize(10, 5)
        assertEquals(listOf("1", "2", "3", "$ ls", ""), t.shown())
        assertEquals(4 to 3, t.cursor())
        // Empty rows under the cursor go first.
        t.feed("\u001b[2J\u001b[Hx"); t.resize(10, 3)
        assertEquals(listOf("x", "", ""), t.shown())
        assertEquals(0, t.historySize)
    }

    @Test fun widthChangeCutsTheSameTextAgain() {
        val t = terminal(rows = 5)
        t.feed("short\r\n0123456789abcdef\r\n$ end")
        t.resize(6, 5)
        assertEquals("short\n0123456789abcdef\n$ end", t.text())
        assertEquals(listOf("short", "012345", "6789ab", "cdef", "$ end"), t.shown())
        assertEquals(5 to 4, t.cursor())
        t.resize(20, 5)
        assertEquals(listOf("short", "0123456789abcdef", "$ end", "", ""), t.shown())
        assertEquals(5 to 2, t.cursor())
    }

    @Test fun sizeMayChangeWhileAFullScreenProgramIsOpen() {
        val t = terminal()
        t.feed("a\r\nb\r\nc\r\n$ top\u001b[?1049h\u001b[Hcpu")
        t.resize(8, 2)
        assertEquals(listOf("cpu", ""), t.shown())
        t.feed("\u001b[?1049l")
        assertEquals(listOf("c", "$ top"), t.shown())
        assertEquals(5 to 1, t.cursor())
    }

    @Test fun newSessionStartsUnderTheOldText() {
        val t = terminal()
        t.prepareForNewSession()
        assertEquals(0 to 0, t.cursor())
        t.feed("$ vim\u001b[?1049h\u001b[?2004h\u001b[31mxx\u001b[2")
        t.prepareForNewSession()
        t.feed("ok")
        assertEquals(listOf("$ vim", "ok", "", ""), t.shown())
        assertFalse(t.alternate || t.bracketedPaste)
        assertEquals(CellStyle.PLAIN, t.styleAt(0, 1))
    }

    @Test fun hostileNumbersAreHarmless() {
        val t = terminal()
        t.feed("\u001b[99999999999999;0;H\u001b[999999b\u001b[99999L\u001b[99999M\u001b[99999@\u001b[99999P\u001b[99999S\u001b[99999T\u001b[99999I\u001b[99999Z\u001b[0;0r\u001b[9;2r\u001b[;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;m\u001b[38;5m\u001b[38m\u001b[;5H")
        assertEquals(4 to 0, t.cursor())
        t.resize(20, 5)
        t.resize(300, 100)
        t.feed("x")
        assertEquals("x", t.shown()[t.cursorY].trim())
    }
}
