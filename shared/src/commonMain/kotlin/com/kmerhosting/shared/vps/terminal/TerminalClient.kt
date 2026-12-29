package com.kmerhosting.shared.vps.terminal

import com.kmerhosting.shared.Config
import com.kmerhosting.shared.net.ApiError
import com.kmerhosting.shared.net.HttpEngine
import com.kmerhosting.shared.net.Socket
import com.kmerhosting.shared.net.body
import com.kmerhosting.shared.net.json
import com.kmerhosting.shared.net.str
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.jsonObject

/** Sentences written in the terminal itself, in the language of the app. */
class TerminalWords(val connecting: String, val lost: String)

/**
 * Terminal of one LXC server. The text stays from one connection to the next, but each connection is a new shell.
 * Everything here runs where [run] is called: the screen draws [emulator] from that same thread.
 */
class TerminalClient(private val http: HttpEngine, private val words: TerminalWords, private val ticket: suspend () -> String) {
    enum class Status { Connecting, Open, Closed }

    private val _status = MutableStateFlow(Status.Connecting)
    val status: StateFlow<Status> = _status.asStateFlow()

    private val _version = MutableStateFlow(0)

    /** Grows each time the text changes. */
    val version: StateFlow<Int> = _version.asStateFlow()

    val emulator = Emulator(onAnswer = ::send)
    private val size = MutableStateFlow(emulator.cols to emulator.rows)
    private var outbox: Channel<String>? = null

    /** Connects and stays until the end of the session. Cancel it to close. Call it again only when the customer asks. */
    suspend fun run() {
        _status.value = Status.Connecting
        emulator.prepareForNewSession()
        write("\u001b7${words.connecting}")
        var lost = true
        try {
            val socket = open()
            write("\u001b8\u001b[J")
            lost = try {
                talk(socket)
                socket.closeCode != NORMAL_END
            } finally {
                outbox = null
                withContext(NonCancellable) { withTimeoutOrNull(2_000) { quietly { socket.close() } } }
            }
        } catch (error: ApiError) {
            lost = error.offline
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            // The network gave up, in one of the many ways it can.
        } finally {
            if (lost) {
                emulator.prepareForNewSession()
                write("\r\n\u001b[91m${words.lost}\u001b[0m")
            }
            _status.value = Status.Closed
        }
    }

    /** A ticket works once, for a minute. A refused connection is tried once more with a new one. */
    private suspend fun open(): Socket {
        try {
            return connect()
        } catch (error: ApiError) {
            throw error
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            return connect()
        }
    }

    private suspend fun connect() = http.socket(ADDRESS, mapOf("Origin" to Config.VPS_URL), ticket())

    private suspend fun talk(socket: Socket) = coroutineScope {
        val typed = Channel<String>(Channel.UNLIMITED)
        outbox = typed
        val sizes = launch {
            var first = true
            size.collectLatest { (cols, rows) ->
                // The keyboard slides: only the last size matters.
                if (!first) delay(120)
                first = false
                socket.send(body("type" to "resize", "cols" to cols, "rows" to rows).toString())
            }
        }
        val keys = launch {
            for (text in typed) TerminalKeys.pieces(text).forEachIndexed { index, piece ->
                if (index > 0) delay(100)
                socket.send(body("type" to "input", "data" to piece).toString())
            }
        }
        _status.value = Status.Open
        try {
            while (true) read(socket.receive() ?: break)
        } catch (error: CancellationException) {
            // Either this screen is closing, or only the connection was cut.
            currentCoroutineContext().ensureActive()
        }
        sizes.cancel()
        keys.cancel()
    }

    private fun read(frame: Socket.Frame) {
        when (frame) {
            is Socket.Frame.Text -> {
                val message = runCatching { json.parseToJsonElement(frame.value).jsonObject }.getOrNull() ?: return
                if (message.str("type") == "output") message.str("data")?.let(::write)
            }
            is Socket.Frame.Binary -> {
                emulator.feed(frame.value)
                _version.update { it + 1 }
            }
        }
    }

    private fun write(text: String) {
        emulator.feed(text)
        _version.update { it + 1 }
    }

    /** Sends what a key gives. Lost when nothing is connected. */
    fun send(text: String) {
        if (text.isNotEmpty()) outbox?.trySend(text)
    }

    fun paste(text: String) = send(TerminalKeys.paste(text, emulator.bracketedPaste))

    /** The server has the same limits. */
    fun resize(cols: Int, rows: Int) {
        val wanted = cols.coerceIn(20, 300) to rows.coerceIn(5, 100)
        if (wanted == size.value) return
        emulator.resize(wanted.first, wanted.second)
        size.value = wanted
        _version.update { it + 1 }
    }

    private suspend fun quietly(action: suspend () -> Unit) {
        try {
            action()
        } catch (_: Exception) {
            // Already closed.
        }
    }

    private companion object {
        val ADDRESS = Config.VPS_URL.replaceFirst("https", "wss") + "/terminal-ws"
        const val NORMAL_END = 1000
    }
}
