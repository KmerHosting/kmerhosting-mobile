package com.kmerhosting.shared.vps

import com.kmerhosting.shared.Config
import com.kmerhosting.shared.auth.SecretStore
import com.kmerhosting.shared.auth.SessionManager
import com.kmerhosting.shared.net.ApiError
import com.kmerhosting.shared.net.Backend
import com.kmerhosting.shared.net.HttpEngine
import com.kmerhosting.shared.net.HttpRequest
import com.kmerhosting.shared.net.HttpResponse
import com.kmerhosting.shared.net.NoAnswer
import com.kmerhosting.shared.net.body
import com.kmerhosting.shared.net.json
import com.kmerhosting.shared.net.str
import com.kmerhosting.shared.net.unanswered
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

/**
 * Calls to the VPS portal. It has its own session: the customer's session gives a ticket of one use, the ticket
 * gives a cookie. The cookie belongs to one person on one account, is encrypted on the phone and never logged.
 */
class VpsSession(
    private val http: HttpEngine,
    private val backend: Backend,
    private val sessions: SessionManager,
    private val secrets: SecretStore,
    private val userAgent: String,
) {
    @Serializable
    private data class Pass(val person: String, val account: String, val cookie: String)

    private val lock = Mutex()
    private var pass: Pass? = secrets.read(KEY)?.let { runCatching { json.decodeFromString(Pass.serializer(), it) }.getOrNull() }

    /**
     * One call. A refused session is renewed once and the call sent again: the server did nothing when it
     * answered 401. [repeat]: the call changes nothing, so it is also sent again when nobody answered.
     */
    suspend fun call(method: String, path: String, content: JsonObject? = null, repeat: Boolean = method == "GET", timeoutMillis: Long = 30_000): JsonObject {
        var used = current(refused = null)
        var renewed = false
        while (true) {
            val answer = send(method, path, content, used.cookie, repeat, timeoutMillis)
            if (answer.status == 401) {
                if (renewed) throw ApiError(REFUSED, status = 403)
                renewed = true
                used = current(refused = used)
                continue
            }
            if (answer.status in 200..299) return parse(answer) ?: throw ApiError("unreadable_answer", status = answer.status)
            throw refusal(answer)
        }
    }

    /** Sign-out: the portal is told when it can be reached, the phone forgets in any case. */
    suspend fun close() {
        val old = lock.withLock { pass.also { forget() } } ?: return
        try {
            http.send(HttpRequest("POST", "${Config.VPS_URL}/api/auth/logout", headers(old.cookie), "{}", timeoutMillis = 10_000))
        } catch (_: NoAnswer) {
        }
    }

    private fun forget() {
        pass = null
        secrets.write(KEY, null)
    }

    /** The cookie of the account that is open now. Parallel calls make one exchange. */
    private suspend fun current(refused: Pass?): Pass = lock.withLock {
        val person = sessions.session?.userId ?: throw ApiError("session_required", status = 401)
        val account = backend.memberAccount ?: person
        val known = pass
        if (known != null && known != refused && known.person == person && known.account == account) return known
        forget()
        val fresh = Pass(person, account, exchange())
        // The customer may have opened another account while the portal was answering.
        if ((backend.memberAccount ?: person) != account) throw ApiError(ApiError.NO_ANSWER)
        pass = fresh
        secrets.write(KEY, json.encodeToString(Pass.serializer(), fresh))
        fresh
    }

    /** A ticket works once and for two minutes, so a second try always takes a new one. */
    private suspend fun exchange(): String {
        var last: ApiError? = null
        repeat(2) {
            val launch = backend.call("dashboard-auth-v2", "/sso/launch", body("product" to "lxc", "returnPath" to "/dashboard"))
            val ticket = ticketOf(launch.str("authorizeUrl")) ?: throw ApiError("unreadable_answer", status = 200)
            val answer = try {
                http.send(HttpRequest("POST", "${Config.VPS_URL}/api/auth/kmerhosting", headers(null), body("ticket" to ticket).toString()))
            } catch (_: NoAnswer) {
                throw ApiError(ApiError.NO_ANSWER)
            }
            if (answer.status in 200..299) return cookieOf(answer) ?: throw ApiError("unreadable_answer", status = answer.status)
            val error = refusal(answer)
            if (error.status == 403 || error.status == 409 || error.tooMany) throw error
            last = error
        }
        throw last?.let { if (it.status == 401) ApiError(REFUSED, it.text, 403) else it } ?: ApiError(ApiError.NO_ANSWER)
    }

    private suspend fun send(method: String, path: String, content: JsonObject?, cookie: String, repeat: Boolean, timeoutMillis: Long): HttpResponse {
        val request = HttpRequest(method, Config.VPS_URL + path, headers(cookie), content?.toString(), timeoutMillis)
        attempt(request)?.let { return it }
        if (repeat) {
            delay(2_000)
            attempt(request)?.let { return it }
        }
        throw ApiError(ApiError.NO_ANSWER)
    }

    private suspend fun attempt(request: HttpRequest): HttpResponse? = try {
        http.send(request).takeUnless { unanswered(it.status, it.text) }
    } catch (_: NoAnswer) {
        null
    }

    // No Origin and no Referer: the portal compares them with its own address.
    private fun headers(cookie: String?) = buildMap {
        put("Content-Type", "application/json")
        put("Accept", "application/json")
        put("User-Agent", userAgent)
        cookie?.let { put("Cookie", "$COOKIE=$it") }
    }

    private fun parse(answer: HttpResponse): JsonObject? = runCatching { json.parseToJsonElement(answer.text).jsonObject }.getOrNull()

    /** Ordinary refusals have no code, only an English sentence: screens decide by the status. An HTML page is a failure. */
    private fun refusal(answer: HttpResponse): ApiError {
        val root = parse(answer)
        return ApiError(
            root?.str("code") ?: "vps_${answer.status}", root?.str("error").orEmpty(), answer.status,
            retryAfterSeconds = ApiError.seconds(answer.header("Retry-After"))?.takeIf { it > 0 },
        )
    }

    companion object {
        /** The portal still refuses a session it has just given. */
        const val REFUSED = "vps_session_refused"
        private const val KEY = "vps-session"
        private const val COOKIE = "yts_session"

        internal fun ticketOf(url: String?): String? =
            url?.substringAfter('?', "")?.substringBefore('#')?.split('&')?.firstOrNull { it.startsWith("kh_sso=") }?.substringAfter('=')?.let(::percentDecoded)?.takeIf { it.isNotEmpty() }

        internal fun cookieOf(answer: HttpResponse): String? =
            answer.header("Set-Cookie")?.lines()?.firstOrNull { it.trim().startsWith("$COOKIE=") }?.substringAfter('=')?.substringBefore(';')?.trim()?.takeIf { it.isNotEmpty() }

        private fun percentDecoded(text: String): String {
            if ('%' !in text) return text
            val bytes = mutableListOf<Byte>()
            var at = 0
            while (at < text.length) {
                val code = if (text[at] == '%' && at + 2 < text.length) text.substring(at + 1, at + 3).toIntOrNull(16) else null
                if (code != null) {
                    bytes += code.toByte()
                    at += 3
                } else {
                    bytes += text[at].toString().encodeToByteArray().toList()
                    at++
                }
            }
            return bytes.toByteArray().decodeToString()
        }
    }
}
