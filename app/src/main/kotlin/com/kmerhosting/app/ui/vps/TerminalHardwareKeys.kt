package com.kmerhosting.app.ui.vps

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
import com.kmerhosting.shared.vps.terminal.TerminalKey
import com.kmerhosting.shared.vps.terminal.TerminalKeys

private val special = mapOf(
    Key.DirectionUp to TerminalKey.Up, Key.DirectionDown to TerminalKey.Down, Key.DirectionLeft to TerminalKey.Left, Key.DirectionRight to TerminalKey.Right,
    Key.MoveHome to TerminalKey.Home, Key.MoveEnd to TerminalKey.End, Key.PageUp to TerminalKey.PageUp, Key.PageDown to TerminalKey.PageDown,
    Key.Insert to TerminalKey.Insert, Key.Delete to TerminalKey.Delete,
    Key.F1 to TerminalKey.F1, Key.F2 to TerminalKey.F2, Key.F3 to TerminalKey.F3, Key.F4 to TerminalKey.F4, Key.F5 to TerminalKey.F5, Key.F6 to TerminalKey.F6,
    Key.F7 to TerminalKey.F7, Key.F8 to TerminalKey.F8, Key.F9 to TerminalKey.F9, Key.F10 to TerminalKey.F10, Key.F11 to TerminalKey.F11, Key.F12 to TerminalKey.F12,
)

/** Keys of a keyboard plugged to the phone, and those that some screen keyboards send. Letters go through the field. */
internal fun hardwareKey(event: KeyEvent, onText: (String) -> Unit, onKey: (TerminalKey, Boolean, Boolean, Boolean) -> Unit): Boolean {
    val known = special[event.key]
    val text = when {
        event.key == Key.Escape -> TerminalKeys.ESCAPE
        event.key == Key.Tab -> if (event.isShiftPressed) TerminalKeys.BACK_TAB else TerminalKeys.TAB
        event.isCtrlPressed && event.key.letter() != null -> TerminalKeys.text(event.key.letter().toString(), ctrl = true, alt = event.isAltPressed)
        event.isAltPressed && !event.isCtrlPressed && event.utf16CodePoint in 0x21..0x7E -> TerminalKeys.text(event.utf16CodePoint.toChar().toString(), alt = true)
        else -> null
    }
    if (known == null && text == null) return false
    if (event.type == KeyEventType.KeyDown) if (known != null) onKey(known, event.isCtrlPressed, event.isAltPressed, event.isShiftPressed) else onText(text!!)
    return true
}

private val letters = listOf(
    Key.A, Key.B, Key.C, Key.D, Key.E, Key.F, Key.G, Key.H, Key.I, Key.J, Key.K, Key.L, Key.M,
    Key.N, Key.O, Key.P, Key.Q, Key.R, Key.S, Key.T, Key.U, Key.V, Key.W, Key.X, Key.Y, Key.Z,
).withIndex().associate { (index, key) -> key to 'a' + index }

private fun Key.letter(): Char? = letters[this]
