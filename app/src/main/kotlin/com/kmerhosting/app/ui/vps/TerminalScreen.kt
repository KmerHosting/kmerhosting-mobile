package com.kmerhosting.app.ui.vps

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.kmerhosting.app.ui.components.Icon
import com.kmerhosting.app.ui.components.IconButton
import com.kmerhosting.app.ui.components.Item
import com.kmerhosting.app.ui.components.Line
import com.kmerhosting.app.ui.components.Kind
import com.kmerhosting.app.ui.components.Modal
import com.kmerhosting.app.ui.components.ModalButton
import com.kmerhosting.app.ui.components.ModalText
import com.kmerhosting.app.ui.components.Mood
import com.kmerhosting.app.ui.components.Sheet
import com.kmerhosting.app.ui.components.Toast
import com.kmerhosting.app.ui.components.ToastMessage
import com.kmerhosting.app.ui.components.tap
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.icons.Carbon
import com.kmerhosting.app.ui.platform.LocalBars
import com.kmerhosting.app.ui.theme.DarkSurface
import com.kmerhosting.app.ui.theme.Txt
import com.kmerhosting.app.ui.theme.kh
import com.kmerhosting.shared.vps.terminal.Emulator
import com.kmerhosting.shared.vps.terminal.TerminalClient
import com.kmerhosting.shared.vps.terminal.TerminalKey
import com.kmerhosting.shared.vps.terminal.TerminalKeys

/** What the keys above the keyboard do. Ctrl and Alt wait for the next key. */
class TerminalPad(
    val ctrl: Boolean = false, val alt: Boolean = false, val onCtrl: () -> Unit = {}, val onAlt: () -> Unit = {},
    val onKey: (TerminalKey) -> Unit = {}, val onText: (String) -> Unit = {},
)

/** Always dark, in every theme. [input] is the hidden field that receives the keyboard. */
@Composable
fun TerminalScreen(
    name: String, emulator: Emulator, status: TerminalClient.Status, window: TerminalWindow = remember(emulator) { TerminalWindow(emulator) }, version: () -> Int = { 0 },
    pad: TerminalPad = TerminalPad(), onSize: (Int, Int) -> Unit = { _, _ -> }, onTap: () -> Unit = {}, onArrows: (Int) -> Unit = {},
    onCopy: () -> Unit = {}, onMenu: () -> Unit = {}, onReconnect: () -> Unit = {}, onClose: () -> Unit = {},
    input: @Composable () -> Unit = {}, over: @Composable BoxScope.() -> Unit = {},
) = DarkSurface {
    val bars = LocalBars.current
    val open = status == TerminalClient.Status.Open
    Box(Modifier.fillMaxSize().background(TerminalPalette.background)) {
        Column(Modifier.fillMaxSize()) {
            Spacer(Modifier.height(bars.top))
            Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 8.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
                IconButton(Carbon.Close, t("Close"), onClick = onClose)
                Txt(name, Modifier.weight(1f).padding(start = 4.dp), 18, 24, 600, maxLines = 1)
                IconButton(Carbon.Copy, t("Copy"), size = 20.dp, onClick = onCopy)
                IconButton(Carbon.OverflowMenuVertical, t("More actions"), onClick = onMenu)
            }
            // A terminal is written from left to right in every language.
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Box(Modifier.weight(1f)) {
                    TerminalText(emulator, window, version, cursor = open, onSize = onSize, onTap = onTap, onArrows = onArrows)
                    if (open) input()
                }
                if (open) Pad(pad)
            }
            Spacer(Modifier.height(maxOf(bars.keyboard, bars.bottom)))
        }
        if (status == TerminalClient.Status.Closed) Toast(ToastMessage(Mood.Error, t("Terminal disconnected."), t("Reconnect"), onReconnect), maxOf(bars.keyboard, bars.bottom) + 24.dp)
        over()
    }
}

/** The keys that the keyboard of a phone does not have. */
@Composable
private fun Pad(pad: TerminalPad) = Row(
    Modifier.fillMaxWidth().background(kh.l2).horizontalScroll(rememberScrollState()).padding(8.dp), Arrangement.spacedBy(6.dp),
) {
    PadKey("esc") { pad.onText(TerminalKeys.ESCAPE) }
    PadKey("tab") { pad.onText(TerminalKeys.TAB) }
    PadKey("ctrl", pad.ctrl, onClick = pad.onCtrl)
    PadKey("alt", pad.alt, onClick = pad.onAlt)
    for (sign in listOf("|", "/", "-")) PadKey(sign) { pad.onText(sign) }
    PadKey("Up", icon = Carbon.ArrowUp) { pad.onKey(TerminalKey.Up) }
    PadKey("Down", icon = Carbon.ArrowDown) { pad.onKey(TerminalKey.Down) }
    PadKey("Left", icon = Carbon.ArrowLeft) { pad.onKey(TerminalKey.Left) }
    PadKey("Right", icon = Carbon.ArrowRight) { pad.onKey(TerminalKey.Right) }
}

/** The words are those printed on keyboards everywhere: not translated. The keyboard stays with the text. */
@Composable
private fun PadKey(name: String, held: Boolean = false, icon: ImageVector? = null, onClick: () -> Unit) {
    val shape = RoundedCornerShape(8.dp)
    val small = icon != null || name.length == 1
    Box(
        Modifier.focusProperties { canFocus = false }.height(36.dp).defaultMinSize(minWidth = if (small) 36.dp else 44.dp).clip(shape).background(if (held) kh.brand else kh.field).tap(shape = shape, onClick = onClick)
            .padding(horizontal = if (small) 0.dp else 6.dp),
        Alignment.Center,
    ) { if (icon != null) Icon(icon, 16.dp, label = name) else Txt(name, size = 13, line = 17, maxLines = 1, mono = true) }
}

/** Several lines run one after the other as soon as they are pasted: they are shown before. */
@Composable
fun BoxScope.TerminalPaste(lines: List<String>, onPaste: () -> Unit = {}, onClose: () -> Unit = {}) = Modal(
    t("Paste {0} lines?", lines.size),
    listOf(ModalButton(t("Cancel"), Kind.Outline, onClick = onClose), ModalButton(t("Paste"), onClick = onPaste)), onClose,
) {
    ModalText(t("Each line runs as soon as it is pasted."))
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Txt(
            remember(lines) { lines.joinToString("\n").take(2_000) },
            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(kh.bg).padding(12.dp), 12.5, 19, mono = true,
        )
    }
}

@Composable
fun BoxScope.TerminalMenu(name: String, onPaste: () -> Unit, onReconnect: () -> Unit, onClose: () -> Unit) = Sheet(name, onClose) {
    Item(t("Paste"), icon = Carbon.Document, inset = 0.dp, minHeight = 56.dp, onClick = onPaste)
    Line()
    Item(t("Reconnect"), icon = Carbon.Restart, inset = 0.dp, minHeight = 56.dp, onClick = onReconnect)
}
