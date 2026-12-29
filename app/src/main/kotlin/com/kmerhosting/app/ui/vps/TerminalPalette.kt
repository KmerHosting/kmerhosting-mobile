package com.kmerhosting.app.ui.vps

import androidx.compose.ui.graphics.Color
import com.kmerhosting.shared.vps.terminal.CellStyle

/** Colors of the terminal, the same in light and dark. */
internal object TerminalPalette {
    val background = Color(0xFF262626)
    val text = Color(0xFFF7F7F7)
    val selection = Color(0xFF666666)

    private val base = longArrayOf(
        0xFF262626, 0xFFDA1E28, 0xFF42BE65, 0xFFC4A000, 0xFF1A73E8, 0xFFAD7FA8, 0xFF06989A, 0xFFD3D7CF,
        0xFF8D8D8D, 0xFFFF8389, 0xFF6FCF7C, 0xFFFCE94F, 0xFF8AB4F8, 0xFFD4A5D0, 0xFF34E2E2, 0xFFFFFFFF,
    ).map(::Color)

    private fun of(color: Int): Color {
        val index = CellStyle.index(color)
        return if (index in 0..15) base[index] else Color(0xFF000000 or CellStyle.value(color).toLong())
    }

    /** Bold is the bright color when there is one, like most terminals. */
    fun foreground(style: Long): Color {
        var color = CellStyle.foreground(style)
        if (CellStyle.has(style, CellStyle.BOLD) && CellStyle.index(color) in 0..7) color = CellStyle.indexed(CellStyle.index(color) + 8)
        val shown = if (color == CellStyle.DEFAULT_COLOR) text else of(color)
        val back = CellStyle.background(style)
        val pair = if (CellStyle.has(style, CellStyle.INVERSE)) (if (back == CellStyle.DEFAULT_COLOR) background else of(back)) else shown
        return if (CellStyle.has(style, CellStyle.FAINT)) pair.copy(alpha = .6f) else pair
    }

    /** Null when the cell shows the background of the screen. */
    fun background(style: Long): Color? {
        val color = if (CellStyle.has(style, CellStyle.INVERSE)) CellStyle.foreground(style).let { if (it == CellStyle.DEFAULT_COLOR) return text else it } else CellStyle.background(style)
        return if (color == CellStyle.DEFAULT_COLOR) null else of(color)
    }

    /** Only where the color does not already say it. */
    fun bold(style: Long) = CellStyle.has(style, CellStyle.BOLD) && CellStyle.index(CellStyle.foreground(style)) !in 0..7
}
