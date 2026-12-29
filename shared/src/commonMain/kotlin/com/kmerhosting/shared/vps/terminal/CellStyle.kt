package com.kmerhosting.shared.vps.terminal

/**
 * Look of a cell in one number, so a line stays two flat arrays: text color (26 bits), background (26 bits),
 * then one bit per effect. A color is 0 (the default), a place in the 256 colors, or a 24-bit value.
 */
object CellStyle {
    const val PLAIN = 0L
    const val BOLD = 1L shl 52
    const val FAINT = 1L shl 53
    const val ITALIC = 1L shl 54
    const val UNDERLINE = 1L shl 55
    const val INVERSE = 1L shl 56
    const val HIDDEN = 1L shl 57
    const val STRIKE = 1L shl 58

    private const val COLOR = 0x3FFFFFFL
    private const val INDEXED = 1 shl 24
    private const val RGB = 2 shl 24

    const val DEFAULT_COLOR = 0
    fun indexed(index: Int): Int = INDEXED or (index and 0xFF)
    fun rgb(red: Int, green: Int, blue: Int): Int = RGB or ((red and 0xFF) shl 16) or ((green and 0xFF) shl 8) or (blue and 0xFF)

    fun foreground(style: Long): Int = (style and COLOR).toInt()
    fun background(style: Long): Int = (style shr 26 and COLOR).toInt()
    fun withForeground(style: Long, color: Int): Long = style and COLOR.inv() or color.toLong()
    fun withBackground(style: Long, color: Int): Long = style and (COLOR shl 26).inv() or (color.toLong() shl 26)
    fun has(style: Long, effect: Long): Boolean = style and effect != 0L

    /** What an erased cell keeps: only the background. */
    fun blank(style: Long): Long = style and (COLOR shl 26)

    /** Place in the 256 colors, or -1. */
    fun index(color: Int): Int = if (color and INDEXED != 0) color and 0xFF else -1

    /** 0xRRGGBB of a 24-bit color or of a place from 16 to 255; the first 16 belong to the theme. */
    fun value(color: Int): Int {
        val index = index(color)
        return when {
            index < 0 -> color and 0xFFFFFF
            index < 232 -> {
                val cube = index - 16
                fun step(level: Int) = if (level == 0) 0 else 55 + level * 40
                (step(cube / 36) shl 16) or (step(cube / 6 % 6) shl 8) or step(cube % 6)
            }
            else -> (8 + (index - 232) * 10) * 0x010101
        }
    }
}
