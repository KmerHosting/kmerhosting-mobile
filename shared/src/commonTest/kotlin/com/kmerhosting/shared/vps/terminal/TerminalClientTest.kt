package com.kmerhosting.shared.vps.terminal

import com.kmerhosting.shared.net.ApiError
import com.kmerhosting.shared.net.HttpEngine
import com.kmerhosting.shared.net.HttpRequest
import com.kmerhosting.shared.net.HttpResponse
import com.kmerhosting.shared.net.NoAnswer
import com.kmerhosting.shared.net.Socket
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class TerminalClientTest {
    private class Line : Socket {
        val incoming = Channel<Socket.Frame>(Channel.UNLIMITED)
        val sent = mutableListOf<String>()
        var closed = false
        override var closeCode: Int? = null
        override suspend fun receive(): Socket.Frame? = incoming.receiveCatching().getOrNull()
        override suspend fun send(text: String) { sent += text }
        override suspend fun close() { closed = true }
        fun output(text: String) = incoming.trySend(Socket.Frame.Text("""{"type":"output","data":"$text"}"""))
        fun end(code: Int?) { closeCode = code; incoming.close() }
    }

    private class Server(val refusals: Int = 0) : HttpEngine {
        val line = Line()
        val asked = mutableListOf<String?>()
        override suspend fun send(request: HttpRequest): HttpResponse = throw NoAnswer()
        override suspend fun socket(url: String, headers: Map<String, String>, protocol: String?): Socket {
            assertEquals("wss://lxc.kmerhosting.com/terminal-ws", url)
            assertEquals(mapOf("Origin" to "https://lxc.kmerhosting.com"), headers)
            asked += protocol
            if (asked.size <= refusals) throw NoAnswer()
            return line
        }
    }

    private val words = TerminalWords("Connecting…", "Lost.")
    private var tickets = 0
    private fun client(server: Server) = TerminalClient(server, words) { "ticket${++tickets}" }

    @Test fun aSession() = runTest {
        val server = Server()
        val client = client(server)
        client.resize(46, 30)
        val job = launch { client.run() }
        runCurrent()
        assertEquals(TerminalClient.Status.Open, client.status.value)
        assertEquals("""{"type":"resize","cols":46,"rows":30}""", server.line.sent.single())
        server.line.output("""$ \u001b[6n""")
        runCurrent()
        assertEquals("$", client.emulator.text())
        client.send("ls\r")
        runCurrent()
        assertEquals(listOf("""{"type":"input","data":"\u001b[1;3R"}""", """{"type":"input","data":"ls\r"}"""), server.line.sent.drop(1))
        client.resize(46, 20); client.resize(46, 15)
        advanceTimeBy(200)
        assertEquals("""{"type":"resize","cols":46,"rows":15}""", server.line.sent.last())
        assertEquals(4, server.line.sent.size)
        server.line.end(1000)
        job.join()
        assertEquals(TerminalClient.Status.Closed, client.status.value)
        assertEquals("$", client.emulator.text())
        assertTrue(server.line.closed)
    }

    @Test fun aLostConnectionIsWrittenUnderTheText() = runTest {
        val server = Server()
        val client = client(server)
        val job = launch { client.run() }
        runCurrent()
        server.line.output("$ tail")
        runCurrent()
        server.line.end(null)
        job.join()
        assertEquals("$ tail\n\nLost.", client.emulator.text())
    }

    @Test fun leavingTheScreenClosesTheConnection() = runTest {
        val server = Server()
        val client = client(server)
        val job = launch { client.run() }
        runCurrent()
        job.cancel()
        job.join()
        assertTrue(server.line.closed)
        assertEquals(TerminalClient.Status.Closed, client.status.value)
    }

    @Test fun aRefusedTicketIsReplacedOnce() = runTest {
        val once = Server(refusals = 1)
        val job = launch { client(once).run() }
        runCurrent()
        assertEquals(listOf<String?>("ticket1", "ticket2"), once.asked)
        job.cancel()
        val never = Server(refusals = 9)
        val client = client(never)
        client.run()
        assertEquals(2, never.asked.size)
        assertEquals("Connecting…\n\nLost.", client.emulator.text())
        val stopped = TerminalClient(Server(), words) { throw ApiError("vps_409", status = 409) }
        stopped.run()
        assertEquals("Connecting…", stopped.emulator.text())
        assertEquals(TerminalClient.Status.Closed, stopped.status.value)
    }

    @Test fun aLongPasteGoesSlowlyAndWhole() = runTest {
        val server = Server()
        val client = client(server)
        val job = launch { client.run() }
        runCurrent()
        client.paste("a".repeat(2_047) + "👍" + "b".repeat(3_000))
        runCurrent()
        assertEquals(2, server.line.sent.size)
        advanceTimeBy(1_000)
        assertEquals(1 + 3, server.line.sent.size)
        assertTrue(server.line.sent[2].startsWith("""{"type":"input","data":"👍b"""))
        job.cancel()
    }

    @Test fun keys() {
        assertEquals("\u001b[A", TerminalKeys.key(TerminalKey.Up, application = false))
        assertEquals("\u001bOA", TerminalKeys.key(TerminalKey.Up, application = true))
        assertEquals("\u001b[1;5C", TerminalKeys.key(TerminalKey.Right, application = true, ctrl = true))
        assertEquals("\u001b[3~", TerminalKeys.key(TerminalKey.Delete, application = false))
        assertEquals("\u0003", TerminalKeys.text("c", ctrl = true))
        assertEquals("\u0003", TerminalKeys.text("C", ctrl = true))
        assertEquals("\u001bb", TerminalKeys.text("b", alt = true))
        assertEquals("a\rb", TerminalKeys.text("a\nb"))
        assertEquals("a\rb", TerminalKeys.paste("a\r\nb", bracketed = false))
        assertEquals("\u001b[200~a[201~b\u001b[201~", TerminalKeys.paste("a\u001b[201~b", bracketed = true))
        assertEquals(listOf("apt update", "reboot"), TerminalKeys.lines("apt update\r\nreboot\r\n"))
    }

    @Test fun editsBecomeKeys() {
        fun change(before: String, after: String) = TypedChange.of(before, after).let { it.erased to it.added }
        assertEquals(0 to "l", change("  ", "  l"))
        assertEquals(1 to "", change("  ", " "))
        assertEquals(2 to "he ", change("  teh", "  the ").let { (n, t) -> n to t })
        assertEquals(1 to "👎", change("👍", "👎"))
    }
}
