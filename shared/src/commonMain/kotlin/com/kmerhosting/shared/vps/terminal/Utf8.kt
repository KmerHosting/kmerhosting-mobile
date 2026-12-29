package com.kmerhosting.shared.vps.terminal

/** Reads UTF-8 piece by piece: a character cut at the end of a piece is completed by the next one. */
internal class Utf8 {
    private var code = 0
    private var missing = 0
    private var least = 0

    fun decode(bytes: ByteArray, out: (Int) -> Unit) {
        for (byte in bytes) {
            val value = byte.toInt() and 0xFF
            if (missing > 0) {
                if (value and 0xC0 == 0x80) {
                    code = code shl 6 or (value and 0x3F)
                    if (--missing == 0) out(if (code < least || code > 0x10FFFF || code in 0xD800..0xDFFF) UNKNOWN else code)
                    continue
                }
                missing = 0
                out(UNKNOWN)
            }
            when {
                value < 0x80 -> out(value)
                value in 0xC2..0xDF -> start(value and 0x1F, 1, 0x80)
                value in 0xE0..0xEF -> start(value and 0x0F, 2, 0x800)
                value in 0xF0..0xF4 -> start(value and 0x07, 3, 0x10000)
                else -> out(UNKNOWN)
            }
        }
    }

    private fun start(first: Int, more: Int, smallest: Int) {
        code = first
        missing = more
        least = smallest
    }

    private companion object {
        const val UNKNOWN = 0xFFFD
    }
}
