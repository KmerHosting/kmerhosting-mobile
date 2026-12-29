package com.kmerhosting.app.ui.vps

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberScrollableState
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.theme.textStyle
import com.kmerhosting.shared.vps.terminal.CellStyle
import com.kmerhosting.shared.vps.terminal.Emulator
import com.kmerhosting.shared.vps.terminal.Line
import kotlin.math.floor

/** A cell of the text: line counted from the start of the session, then column. */
data class Cell(val line: Long, val col: Int) : Comparable<Cell> {
    override fun compareTo(other: Cell) = compareValuesBy(this, other, { it.line }, { it.col })
}

/** Part of the text the customer looks at, and part they chose. */
class TerminalWindow(private val emulator: Emulator) {
    /** First line shown, with its hidden part; null to follow the output. */
    var top by mutableStateOf<Double?>(null)
        private set
    private var from by mutableStateOf<Cell?>(null)
    private var to by mutableStateOf<Cell?>(null)

    /** First and last chosen cells, in order. */
    val chosen: ClosedRange<Cell>? get() {
        val a = from ?: return null
        val b = to ?: return null
        return if (a <= b) a..b else b..a
    }

    /** First line shown when the end of the text is on the screen. */
    private fun last(visible: Int): Double = (emulator.firstLine + emulator.lineCount - minOf(visible, emulator.rows)).toDouble()
    fun first(visible: Int): Double = top?.coerceIn(emulator.firstLine.toDouble(), last(visible)) ?: last(visible)

    /** Moves the text by [lines], up when positive. False at the end of the text. */
    fun scroll(lines: Double, visible: Int): Boolean {
        val before = first(visible)
        val now = (before - lines).coerceIn(emulator.firstLine.toDouble(), last(visible))
        top = now.takeIf { it < last(visible) }
        return now != before
    }

    fun follow() {
        top = null
    }

    fun choose(from: Cell, to: Cell) {
        this.from = from
        this.to = to
    }

    /** The word under the finger, or the cell alone. */
    fun chooseWord(at: Cell) {
        val index = (at.line - emulator.firstLine).toInt()
        if (index !in 0 until emulator.lineCount) return
        val line = emulator.line(index)
        fun word(col: Int) = col in 0 until line.size && line.codes[col] != Line.EMPTY && line.codes[col] != ' '.code
        var start = at.col
        var end = at.col
        if (word(at.col)) {
            while (word(start - 1)) start--
            while (word(end + 1)) end++
        }
        choose(Cell(at.line, start), Cell(at.line, end))
    }

    fun clearChoice() {
        from = null
        to = null
    }

    /** The chosen text, or everything when nothing is chosen. */
    fun text(): String = chosen?.let { emulator.text(it.start.line, it.start.col, it.endInclusive.line, it.endInclusive.col + 1) } ?: emulator.text()
}

private val Margins = PaddingValues(horizontal = 14.dp, vertical = 12.dp)

/**
 * The text of the terminal. [version] is read while drawing, so an output only draws again. [onSize] receives the
 * columns and rows that fit; [onArrows] the lines to go up (positive) in a full-screen program, which has no history.
 */
@Composable
fun TerminalText(
    emulator: Emulator, window: TerminalWindow, version: () -> Int, cursor: Boolean, modifier: Modifier = Modifier,
    onSize: (Int, Int) -> Unit = { _, _ -> }, onTap: () -> Unit = {}, onArrows: (Int) -> Unit = {},
) = BoxWithConstraints(modifier.fillMaxSize()) {
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer(256)
    val plain = textStyle(13, 19, color = TerminalPalette.text, mono = true)
    val pen = remember(measurer, plain, density) { Pen(measurer, plain) }
    val cell = pen.cell
    val (left, above) = with(density) { 14.dp.toPx() to 12.dp.toPx() }
    val cols = ((constraints.maxWidth - 2 * left) / cell.width + .01f).toInt()
    val rows = ((constraints.maxHeight - 2 * above) / cell.height + .01f).toInt()
    val fit by rememberUpdatedState(onSize)
    LaunchedEffect(cols, rows) { fit(cols, rows) }

    val visible by rememberUpdatedState(maxOf(rows, 1))
    val arrows by rememberUpdatedState(onArrows)
    val tapped by rememberUpdatedState(onTap)
    var rest by remember { mutableStateOf(0f) }
    val scroll = rememberScrollableState { by ->
        if (emulator.alternate) {
            rest += by
            val lines = (rest / cell.height).toInt()
            rest -= lines * cell.height
            if (lines != 0) arrows(lines)
            by
        } else if (window.scroll(by.toDouble() / cell.height, visible)) by else 0f
    }
    fun cellAt(place: Offset): Cell {
        val line = floor(window.first(visible) + (place.y - above) / cell.height).toLong()
        return Cell(line.coerceIn(emulator.firstLine, emulator.firstLine + emulator.lineCount - 1), floor((place.x - left) / cell.width).toInt().coerceIn(0, emulator.cols - 1))
    }
    val name = t("Terminal")
    Canvas(
        Modifier.fillMaxSize().semantics { contentDescription = name }
            .scrollable(scroll, Orientation.Vertical)
            .pointerInput(cell) {
                var start: Cell? = null
                detectDragGesturesAfterLongPress(onDragStart = {
                    window.chooseWord(cellAt(it))
                    start = window.chosen?.start
                }) { change, _ ->
                    change.consume()
                    start?.let { window.choose(it, cellAt(change.position)) }
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(onLongPress = {}) {
                    if (window.chosen != null) window.clearChoice() else tapped()
                }
            }
            .padding(Margins).clipToBounds(),
    ) {
        version()
        val first = window.first(visible)
        val start = floor(first).toLong()
        val shift = ((first - start) * cell.height).toFloat()
        for (row in 0..visible) {
            val index = (start + row - emulator.firstLine).toInt()
            if (index !in 0 until emulator.lineCount) continue
            val isCursor = cursor && emulator.cursorVisible && index == emulator.historySize + emulator.cursorY
            pen.draw(this, emulator.line(index), row * cell.height - shift, window.chosen?.columns(start + row, emulator.cols), if (isCursor) emulator.cursorX else -1)
        }
    }
}

private fun ClosedRange<Cell>.columns(line: Long, cols: Int): IntRange? =
    if (line < start.line || line > endInclusive.line) null
    else (if (line == start.line) start.col else 0)..(if (line == endInclusive.line) endInclusive.col else cols - 1)

/** Draws rows. Every letter has its cell; letters of the same look are written together. */
private class Pen(private val measurer: TextMeasurer, private val plain: TextStyle) {
    val cell: Size = measurer.measure("0".repeat(100), plain, softWrap = false, maxLines = 1).size.let { Size(it.width / 100f, it.height.toFloat()) }

    fun draw(scope: DrawScope, line: Line, y: Float, chosen: IntRange?, cursor: Int) = with(scope) {
        var at = 0
        while (at < line.size) {
            val style = line.styles[at]
            var end = at + 1
            while (end < line.size && line.styles[end] == style) end++
            TerminalPalette.background(style)?.let { drawRect(it, Offset(at * cell.width, y), Size((end - at) * cell.width, cell.height)) }
            at = end
        }
        if (chosen != null) drawRect(TerminalPalette.selection, Offset(chosen.first * cell.width, y), Size((chosen.last - chosen.first + 1) * cell.width, cell.height))
        if (cursor in 0 until line.size) {
            val wide = cursor + 1 < line.size && line.codes[cursor + 1] == Line.TAIL
            drawRect(TerminalPalette.text, Offset(cursor * cell.width, y + cell.height / 19), Size(cell.width * if (wide) 2 else 1, cell.height * 17 / 19))
        }
        letters(line, y, cursor)
    }

    private fun DrawScope.letters(line: Line, y: Float, cursor: Int) {
        val end = line.used()
        var at = 0
        while (at < end) {
            val code = line.codes[at]
            val style = line.styles[at]
            if (code == Line.EMPTY || code == Line.TAIL || code == ' '.code && !lined(style) || CellStyle.has(style, CellStyle.HIDDEN)) {
                at++
                continue
            }
            val color = if (at == cursor) TerminalPalette.background else TerminalPalette.foreground(style)
            var next = at + 1
            if (simple(line, at)) {
                while (next < end && next != cursor && at != cursor && line.styles[next] == style && simple(line, next)) next++
                write(line.text(at, next), at, y, style, color)
            } else if (!drawSymbol(code, at * cell.width, y, cell, color)) write(line.text(at, next), at, y, style, color)
            at = next
        }
    }

    /** In the font, one cell wide: safe to write with its neighbors. */
    private fun simple(line: Line, at: Int) = line.codes[at] in 0x20..0x24F && line.mark(at) == null
    private fun lined(style: Long) = CellStyle.has(style, CellStyle.UNDERLINE or CellStyle.STRIKE)

    private fun DrawScope.write(text: String, col: Int, y: Float, style: Long, color: Color) {
        var look = plain
        if (style and (CellStyle.BOLD or CellStyle.ITALIC or CellStyle.UNDERLINE or CellStyle.STRIKE) != 0L) {
            val lines = listOfNotNull(TextDecoration.Underline.takeIf { CellStyle.has(style, CellStyle.UNDERLINE) }, TextDecoration.LineThrough.takeIf { CellStyle.has(style, CellStyle.STRIKE) })
            look = plain.copy(
                fontWeight = if (TerminalPalette.bold(style)) FontWeight(500) else plain.fontWeight,
                fontStyle = if (CellStyle.has(style, CellStyle.ITALIC)) FontStyle.Italic else null,
                textDecoration = if (lines.isEmpty()) null else TextDecoration.combine(lines),
            )
        }
        drawText(measurer.measure(text, look, softWrap = false, maxLines = 1), color, Offset(col * cell.width, y))
    }
}
