package com.kmerhosting.shared.notifications

import com.kmerhosting.shared.Config
import com.kmerhosting.shared.auth.SessionManager
import com.kmerhosting.shared.net.ApiError
import com.kmerhosting.shared.net.HttpEngine
import com.kmerhosting.shared.net.NoAnswer
import com.kmerhosting.shared.net.Socket
import com.kmerhosting.shared.net.body
import com.kmerhosting.shared.net.json
import com.kmerhosting.shared.net.obj
import com.kmerhosting.shared.net.str
import kotlin.random.Random
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

/**
 * Live announcements of Supabase Realtime, while the app is on the screen: the private channel of the
 * signed-in person says that an event was written, and the app reads its data again.
 * One web socket and a few JSON messages (Phoenix protocol, version 1): no push service is needed.
 */
class RealtimeClient(private val http: HttpEngine, private val sessions: SessionManager, private val random: Random = Random) {
    sealed interface Signal {
        /** The channel works again after an interruption: what was announced meanwhile is lost, so read everything. */
        data object Back : Signal

        /** [event]: null when the announcement comes from a table whose rows the app does not read. */
        data class New(val event: Event?) : Signal
    }

    /** Runs until it is cancelled or the session ends. A lost connection comes back alone, later and later. */
    suspend fun listen(onSignal: (Signal) -> Unit) {
        var wait = FIRST_WAIT
        var before = false
        while (sessions.session != null) {
            val steady = connect {
                if (it == null) {
                    if (before) onSignal(Signal.Back)
                    before = true
                } else onSignal(it)
            }
            if (steady) wait = FIRST_WAIT
            delay(wait + random.nextLong(wait / 2))
            wait = (wait * 2).coerceAtMost(LONGEST_WAIT)
        }
    }

    /** One connection, from its opening to its end. [onSignal] gets null when the channel is joined. True when it lasted. */
    private suspend fun connect(onSignal: (Signal?) -> Unit): Boolean {
        val userId = sessions.session?.userId ?: return false
        var joined = false
        var steady = false
        var socket: Socket? = null
        try {
            val token = sessions.accessToken()
            val line = http.socket("${Config.SUPABASE_URL.replaceFirst("http", "ws")}/realtime/v1/websocket?apikey=${Config.SUPABASE_KEY}&vsn=1.0.0").also { socket = it }
            val topic = "realtime:user:$userId:notifications"
            line.say(topic, "phx_join", JOIN, body("config" to CHANNEL, "access_token" to token))
            coroutineScope {
                var answered = true
                val pulse = launch {
                    var known = token
                    var count = JOIN.toInt()
                    while (true) {
                        delay(HEARTBEAT)
                        // Nothing came back since the last one: the network is gone without a word.
                        if (!answered || !joined) return@launch line.close()
                        answered = false
                        line.say("phoenix", "heartbeat", (++count).toString(), JsonObject(emptyMap()))
                        val fresh = try {
                            sessions.accessToken()
                        } catch (error: ApiError) {
                            if (error.sessionEnded) return@launch line.close() else known
                        }
                        if (fresh != known) line.say(topic, "access_token", (++count).toString(), body("access_token" to fresh))
                        known = fresh
                    }
                }
                while (true) {
                    val frame = line.receive() ?: break
                    val message = (frame as? Socket.Frame.Text)?.let { runCatching { json.parseToJsonElement(it.value).jsonObject }.getOrNull() } ?: continue
                    val payload = message.obj("payload")
                    if (message.str("topic") == "phoenix") {
                        answered = true
                        steady = joined
                    }
                    if (message.str("topic") != topic) continue
                    when (message.str("event")) {
                        "phx_reply" -> if (message.str("ref") == JOIN) {
                            if (payload?.str("status") != "ok") break
                            joined = true
                            onSignal(null)
                        }
                        "broadcast" -> if (payload?.str("event") == "INSERT") onSignal(Signal.New(row(payload)))
                        "phx_close", "phx_error" -> break
                    }
                }
                pulse.cancel()
            }
        } catch (stop: CancellationException) {
            throw stop
        } catch (_: NoAnswer) {
        } catch (_: ApiError) {
        } catch (_: Exception) {
            // A write on a socket that has just closed: the next connection starts afresh.
        } finally {
            withContext(NonCancellable) { withTimeoutOrNull(2_000) { runCatching { socket?.close() } } }
        }
        return steady
    }

    private fun row(broadcast: JsonObject): Event? {
        val change = broadcast.obj("payload") ?: return null
        return if (change.str("table") == "dashboard_product_events") change.obj("record")?.let(NotificationsApi::event) else null
    }

    private suspend fun Socket.say(topic: String, event: String, ref: String, payload: JsonObject) =
        send(body("topic" to topic, "event" to event, "payload" to payload, "ref" to ref, "join_ref" to JOIN).toString())

    private companion object {
        const val JOIN = "1"
        const val HEARTBEAT = 25_000L
        const val FIRST_WAIT = 1_000L
        const val LONGEST_WAIT = 60_000L
        val CHANNEL = mapOf(
            "broadcast" to mapOf("ack" to false, "self" to false),
            "presence" to mapOf("key" to "", "enabled" to false),
            "postgres_changes" to emptyList<Any>(),
            "private" to true,
        )
    }
}
