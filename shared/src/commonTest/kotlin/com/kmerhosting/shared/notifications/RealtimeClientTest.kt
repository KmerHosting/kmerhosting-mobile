package com.kmerhosting.shared.notifications

import com.kmerhosting.shared.net.NoAnswer
import com.kmerhosting.shared.net.Socket
import com.kmerhosting.shared.net.json
import com.kmerhosting.shared.net.obj
import com.kmerhosting.shared.net.str
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

@OptIn(ExperimentalCoroutinesApi::class)
class RealtimeClientTest {
    private val topic = "realtime:user:me:notifications"

    private class Line(val answers: Boolean = true) : Socket {
        val said = mutableListOf<JsonObject>()
        private val frames = Channel<String>(Channel.UNLIMITED)
        override val closeCode: Int? = null
        override suspend fun receive(): Socket.Frame? = frames.receiveCatching().getOrNull()?.let { Socket.Frame.Text(it) }
        override suspend fun send(text: String) {
            val message = json.parseToJsonElement(text).jsonObject
            said += message
            if (answers || message.str("event") == "phx_join") {
                push("""{"topic":"${message.str("topic")}","event":"phx_reply","payload":{"status":"ok","response":{}},"ref":"${message.str("ref")}"}""")
            }
        }
        override suspend fun close() { frames.close() }
        fun push(text: String) { frames.trySend(text) }
        fun events() = said.map { it.str("event") }
    }

    @Test
    fun joinsThePrivateChannelAndSaysWhatIsNew() = runTest {
        val server = FakeServer()
        val line = Line()
        server.open = { line }
        val signals = mutableListOf<RealtimeClient.Signal>()
        val job = launch { RealtimeClient(server, FakeSession(server) { currentTime }.apply { signIn() }.sessions).listen(signals::add) }
        runCurrent()
        val join = line.said.single()
        assertEquals(topic, join.str("topic"))
        assertEquals("a.b.c", join.obj("payload")?.str("access_token"))
        assertEquals("true", join.obj("payload")?.obj("config")?.str("private"))
        assertTrue(signals.isEmpty())
        line.push("""{"topic":"$topic","event":"broadcast","payload":{"type":"broadcast","event":"INSERT","payload":{"table":"dashboard_product_events","record":{"id":"e1","event_type":"support_reply","title":"t"}}},"ref":null}""")
        line.push("""{"topic":"$topic","event":"broadcast","payload":{"type":"broadcast","event":"INSERT","payload":{"table":"other","record":{"id":"x"}}},"ref":null}""")
        line.push("not json")
        runCurrent()
        assertEquals(listOf("central:e1", null), signals.map { (it as RealtimeClient.Signal.New).event?.id })
        advanceTimeBy(60_000)
        assertEquals(listOf("phx_join", "heartbeat", "heartbeat"), line.events())
        job.cancel()
    }

    @Test
    fun comesBackLaterAndLaterThenSaysSo() = runTest {
        val server = FakeServer()
        val lines = mutableListOf<Line>()
        val tries = mutableListOf<Long>()
        var network = true
        server.open = {
            tries += currentTime
            if (!network) throw NoAnswer()
            Line().also { lines += it }
        }
        val signals = mutableListOf<RealtimeClient.Signal>()
        val job = launch { RealtimeClient(server, FakeSession(server) { currentTime }.apply { signIn() }.sessions, Random(1)).listen(signals::add) }
        runCurrent()
        network = false
        lines.single().close()
        advanceTimeBy(40_000)
        val waits = tries.zipWithNext { a, b -> b - a }
        assertTrue(waits.size in 4..6 && waits.zipWithNext().all { (a, b) -> b > a }, "$waits")
        network = true
        advanceTimeBy(90_000)
        assertEquals(listOf<RealtimeClient.Signal>(RealtimeClient.Signal.Back), signals)
        job.cancel()
    }

    @Test
    fun aSilentNetworkIsNoticed() = runTest {
        val server = FakeServer()
        server.open = { Line(answers = server.sockets.isNotEmpty()) }
        val job = launch { RealtimeClient(server, FakeSession(server) { currentTime }.apply { signIn() }.sessions).listen { } }
        advanceTimeBy(55_000)
        assertEquals(2, server.sockets.size)
        job.cancel()
    }

    @Test
    fun aNewTokenIsGivenToTheChannelAndTheEndOfTheSessionStops() = runTest {
        val server = FakeServer()
        val line = Line()
        server.open = { line }
        val session = FakeSession(server) { currentTime }.apply { signIn(expiresAt = 60) }
        server.answer = { """{"access_token":"d.e.f","refresh_token":"r2","expires_in":3600,"expires_at":9999,"user":{"id":"me","email":"a@example.com"}}""" }
        val job = launch { RealtimeClient(server, session.sessions).listen { } }
        advanceTimeBy(55_000)
        assertEquals("d.e.f", line.said.last { it.str("event") == "access_token" }.obj("payload")?.str("access_token"))
        session.sessions.end()
        line.close()
        advanceTimeBy(5_000)
        assertTrue(job.isCompleted)
    }
}
