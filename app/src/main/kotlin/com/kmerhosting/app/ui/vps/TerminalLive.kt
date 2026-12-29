package com.kmerhosting.app.ui.vps

import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.kmerhosting.app.ui.LocalKmer
import com.kmerhosting.app.ui.LocalToasts
import com.kmerhosting.app.ui.components.Mood
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.nav.LocalNavigator
import com.kmerhosting.app.ui.platform.LocalPlatform
import com.kmerhosting.shared.vps.VpsStore
import com.kmerhosting.shared.vps.terminal.TerminalClient
import com.kmerhosting.shared.vps.terminal.TerminalKey
import com.kmerhosting.shared.vps.terminal.TerminalKeys
import com.kmerhosting.shared.vps.terminal.TerminalWords
import com.kmerhosting.shared.vps.terminal.TypedChange
import kotlin.math.abs

/** Turns what the customer does into what a keyboard would send. */
private class TerminalTyping(val client: TerminalClient, val window: TerminalWindow) {
    var ctrl by mutableStateOf(false)
    var alt by mutableStateOf(false)
    var pasting by mutableStateOf<String?>(null)
    var field by mutableStateOf(rest())
        private set

    private fun rest() = TextFieldValue(TypedChange.REST, TextRange(TypedChange.REST.length))

    private fun send(text: String) {
        client.send(text)
        window.clearChoice()
        window.follow()
        ctrl = false
        alt = false
    }

    fun text(text: String) = send(TerminalKeys.text(text, ctrl, alt))
    fun key(key: TerminalKey, ctrl: Boolean = this.ctrl, alt: Boolean = this.alt, shift: Boolean = false) =
        send(TerminalKeys.key(key, client.emulator.applicationCursor, ctrl, alt, shift))

    fun edited(value: TextFieldValue) {
        val change = TypedChange.of(field.text, value.text)
        // The keyboard may still be composing a word: its own text is kept until it is done.
        val done = value.composition == null && (value.text.length !in 2..64 || '\n' in value.text)
        field = if (done) rest() else value.copy(selection = TextRange(value.text.length))
        if (change.erased > 0) send(TerminalKeys.BACKSPACE.repeat(change.erased))
        when {
            change.added.length > 1 && TerminalKeys.lines(change.added).size > 1 -> pasting = change.added
            change.added.length > 1 && !ctrl && !alt && '\n' in change.added -> paste(change.added)
            change.added.isNotEmpty() -> text(change.added)
        }
    }

    fun paste(text: String) {
        client.paste(text)
        window.follow()
    }
}

@Composable
internal fun TerminalLive(store: VpsStore, title: String) {
    val kmer = LocalKmer.current
    val platform = LocalPlatform.current
    val toasts = LocalToasts.current
    val nav = LocalNavigator.current
    val name = store.state.collectAsState().value.detail?.hostname?.ifEmpty { null } ?: title
    platform.DarkBars()
    val client = remember(store) { TerminalClient(kmer.http, TerminalWords(t("Connecting to {0}…", name), t("Connection lost."))) { store.terminalTicket() } }
    val typing = remember(client) { TerminalTyping(client, TerminalWindow(client.emulator)) }
    val status by client.status.collectAsState()
    val version = client.version.collectAsState()
    var round by remember { mutableStateOf(0) }
    var ran by remember { mutableStateOf(-1) }
    var menu by remember { mutableStateOf(false) }

    // Leaving the app or losing the network ends the session. A new one starts only when the customer asks: it is another shell.
    val shown = platform.inForeground()
    val online = platform.isOnline()
    LaunchedEffect(client, round, shown, online) {
        if (shown && ran != round) {
            ran = round
            client.run()
        }
    }

    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    fun reconnect() {
        typing.window.follow()
        round++
    }
    TerminalScreen(
        name, client.emulator, status, typing.window, { version.value },
        TerminalPad(typing.ctrl, typing.alt, { typing.ctrl = !typing.ctrl }, { typing.alt = !typing.alt }, { typing.key(it) }, typing::text),
        onSize = client::resize,
        onTap = {
            // Taking the focus again is what brings back a keyboard that was closed.
            focusManager.clearFocus()
            if (status == TerminalClient.Status.Open) focus.requestFocus()
        },
        onArrows = { lines -> repeat(minOf(abs(lines), client.emulator.rows)) { client.send(TerminalKeys.key(if (lines > 0) TerminalKey.Up else TerminalKey.Down, client.emulator.applicationCursor)) } },
        onCopy = {
            val text = typing.window.text()
            if (text.isNotEmpty()) {
                platform.copy(text)
                typing.window.clearChoice()
                toasts.show(Mood.Ok, t("Text copied."))
            }
        },
        onMenu = { menu = true }, onReconnect = ::reconnect, onClose = { nav.up() },
        input = {
            BasicTextField(
                typing.field, typing::edited, Modifier.size(1.dp).alpha(0f).focusRequester(focus).onPreviewKeyEvent { hardwareKey(it, typing::text) { key, ctrl, alt, shift -> typing.key(key, ctrl, alt, shift) } },
                // A password keyboard proposes nothing, corrects nothing and learns nothing.
                keyboardOptions = KeyboardOptions(autoCorrect = false, keyboardType = KeyboardType.Password),
            )
            LaunchedEffect(Unit) {
                // The field is on the screen from the next frame only.
                withFrameNanos { }
                focus.requestFocus()
            }
        },
    ) {
        typing.pasting?.let { text ->
            TerminalPaste(remember(text) { TerminalKeys.lines(text) }, { typing.pasting = null; typing.paste(text) }) { typing.pasting = null }
        }
        if (menu) TerminalMenu(name, {
            menu = false
            val text = platform.paste().orEmpty()
            if (TerminalKeys.lines(text).size > 1) typing.pasting = text else if (text.isNotEmpty()) typing.paste(text)
        }, { menu = false; reconnect() }) { menu = false }
    }
}
