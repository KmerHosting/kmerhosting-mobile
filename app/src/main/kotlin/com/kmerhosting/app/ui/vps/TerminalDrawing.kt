package com.kmerhosting.app.ui.vps

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope

// Frames and blocks are drawn, not written: letters would leave gaps between the rows.

// Arms of ─ to ╿ and ═ to ╬: up, right, down, left. 1 is thin, 2 is thick, 3 is double.
private const val ARMS =
    "0101" + "0202" + "1010" + "2020" + "0101" + "0202" + "1010" + "2020" + "0101" + "0202" + "1010" + "2020" + // ─ to ┋
        "0110" + "0210" + "0120" + "0220" + "0011" + "0012" + "0021" + "0022" + "1100" + "1200" + "2100" + "2200" + "1001" + "1002" + "2001" + "2002" + // ┌ to ┛
        "1110" + "1210" + "2110" + "1120" + "2120" + "2210" + "1220" + "2220" + "1011" + "1012" + "2011" + "1021" + "2021" + "2012" + "1022" + "2022" + // ├ to ┫
        "0111" + "0112" + "0211" + "0212" + "0121" + "0122" + "0221" + "0222" + "1101" + "1102" + "1201" + "1202" + "2101" + "2102" + "2201" + "2202" + // ┬ to ┻
        "1111" + "1112" + "1211" + "1212" + "2111" + "1121" + "2121" + "2112" + "2211" + "1122" + "1221" + "2212" + "1222" + "2122" + "2221" + "2222" + // ┼ to ╋
        "0101" + "0202" + "1010" + "2020" + // ╌ to ╏
        "0303" + "3030" + "0310" + "0130" + "0330" + "0013" + "0031" + "0033" + "1300" + "3100" + "3300" + "1003" + "3001" + "3003" + // ═ to ╝
        "1310" + "3130" + "3330" + "1013" + "3031" + "3033" + "0313" + "0131" + "0333" + "1303" + "3101" + "3303" + "1313" + "3131" + "3333" + // ╞ to ╬
        "0110" + "0011" + "1001" + "1100" // ╭ to ╰, square corners

/** True when [code] was drawn here. */
internal fun DrawScope.drawSymbol(code: Int, x: Float, y: Float, cell: Size, color: Color): Boolean = when (code) {
    in 0x2500..0x2570 -> {
        frame(code - 0x2500, x, y, cell, color)
        true
    }
    in 0x2580..0x2590, in 0x2594..0x2595 -> {
        block(code, x, y, cell, color)
        true
    }
    0x25CF -> {
        // The sign of systemd. Other fonts make it wider than its cell.
        drawCircle(color, cell.width * .45f, Offset(x + cell.width / 2, y + cell.height / 2))
        true
    }
    in 0x2591..0x2593 -> {
        drawRect(color, Offset(x, y), cell, alpha = (code - 0x2590) * .25f)
        true
    }
    else -> false
}

private fun DrawScope.frame(index: Int, x: Float, y: Float, cell: Size, color: Color) {
    val thin = (density + .5f).toInt().coerceAtLeast(1).toFloat()
    val middleX = x + ((cell.width - thin) / 2).toInt()
    val middleY = y + ((cell.height - thin) / 2).toInt()
    fun arm(direction: Int) = ARMS[index * 4 + direction] - '0'
    fun line(across: Boolean, from: Float, to: Float, kind: Int) {
        val offsets = if (kind == 3) listOf(-thin * 1.5f, thin * 1.5f) else listOf(0f)
        val width = if (kind == 2) thin * 2 else thin
        for (offset in offsets) {
            if (across) drawRect(color, Offset(from, middleY + offset - (width - thin) / 2), Size(to - from, width))
            else drawRect(color, Offset(middleX + offset - (width - thin) / 2, from), Size(width, to - from))
        }
    }
    // Arms go a little past the middle, so they always meet.
    val reach = if ((0..3).any { arm(it) == 3 }) thin * 1.5f else 0f
    if (arm(0) > 0) line(false, y, middleY + thin + reach, arm(0))
    if (arm(2) > 0) line(false, middleY - reach, y + cell.height, arm(2))
    if (arm(3) > 0) line(true, x, middleX + thin + reach, arm(3))
    if (arm(1) > 0) line(true, middleX - reach, x + cell.width, arm(1))
}

private fun DrawScope.block(code: Int, x: Float, y: Float, cell: Size, color: Color) {
    val (w, h) = cell
    when (code) {
        0x2580 -> drawRect(color, Offset(x, y), Size(w, h / 2))
        in 0x2581..0x2588 -> (h * (code - 0x2580) / 8).let { drawRect(color, Offset(x, y + h - it), Size(w, it)) }
        in 0x2589..0x258F -> drawRect(color, Offset(x, y), Size(w * (0x2590 - code) / 8, h))
        0x2590 -> drawRect(color, Offset(x + w / 2, y), Size(w / 2, h))
        0x2594 -> drawRect(color, Offset(x, y), Size(w, h / 8))
        0x2595 -> drawRect(color, Offset(x + w * 7 / 8, y), Size(w / 8, h))
    }
}
