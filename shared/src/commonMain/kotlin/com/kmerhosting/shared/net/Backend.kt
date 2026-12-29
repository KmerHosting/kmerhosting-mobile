package com.kmerhosting.shared.net

import com.kmerhosting.shared.Config
import com.kmerhosting.shared.auth.SessionManager
import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

/** What the app may do by itself when nobody answers a call. */
enum class Repeat {
    /** Nothing changes on the server: sent once more after two seconds. */
    Read,

    /** Sets a state, so a repeat is harmless: sent once more when the server is reachable again. */
    Write,

    /** The customer decides. */
    Never,
}

/** Calls to the KmerHosting Edge Functions, with the customer's session. */
class Backend(
    private val http: HttpEngine,
    private val sessions: SessionManager,
    private val userAgent: String,
) {
    /** Account of somebody else that is open (its owner's id), or null on one's own account. */
    var memberAccount: String? = null

    /**
     * `call("dashboard-auth-v2", "/account/summary")`.
     * [personal]: the call is about the signed-in person, whatever account is open.
     */
    suspend fun call(
        function: String,
        path: String,
        body: JsonObject = JsonObject(emptyMap()),
        repeat: Repeat = Repeat.Never,
        personal: Boolean = false,
        timeoutMillis: Long = 30_000,
    ): JsonObject {
        val answer = raw(function, path, body, repeat, personal, timeoutMillis)
        return runCatching { json.parseToJsonElement(answer.text).jsonObject }
            .getOrElse { throw ApiError("unreadable_answer", status = answer.status) }
    }

    /** Same call, for a file (PDF). */
    suspend fun file(function: String, path: String, body: JsonObject): HttpResponse =
        raw(function, path, body, Repeat.Read, personal = false, timeoutMillis = 60_000)

    private suspend fun raw(function: String, path: String, body: JsonObject, repeat: Repeat, personal: Boolean, timeoutMillis: Long): HttpResponse {
        var refreshed = false
        while (true) {
            val token = sessions.accessToken()
            val headers = buildMap {
                put("Content-Type", "application/json")
                put("apikey", Config.SUPABASE_KEY)
                put("Authorization", "Bearer $token")
                put("User-Agent", userAgent)
                memberAccount?.takeIf { !personal }?.let { put("x-kmerhosting-account", it) }
            }
            val request = HttpRequest("POST", "${Config.SUPABASE_URL}/functions/v1/$function$path", headers, body.toString(), timeoutMillis)
            val answer = sendWithRepeat(request, repeat)
            if (answer.status in 200..299) return answer
            val error = ApiError.of(answer.status, answer.text, answer.header("Retry-After"))
            // A refusal of the product behind the call (hosting, email) says nothing about the customer's session.
            if (error.code in PRODUCT_REFUSALS) throw error
            // The token may just be too old: one new token, one more try, then the session is over.
            if (error.status == 401 && !refreshed) {
                refreshed = true
                sessions.refreshAfterRefusal(token)
                continue
            }
            if (error.status == 401) sessions.end()
            throw error
        }
    }

    private suspend fun sendWithRepeat(request: HttpRequest, repeat: Repeat): HttpResponse {
        val first = attempt(request)
        if (first != null || repeat == Repeat.Never) return first ?: throw ApiError(ApiError.NO_ANSWER)
        if (repeat == Repeat.Read) delay(2_000) else if (!waitUntilReachable()) throw ApiError(ApiError.NO_ANSWER)
        return attempt(request) ?: throw ApiError(ApiError.NO_ANSWER)
    }

    private suspend fun attempt(request: HttpRequest): HttpResponse? =
        try {
            http.send(request).takeUnless { unanswered(it.status, it.text) }
        } catch (_: NoAnswer) {
            null
        }

    private suspend fun waitUntilReachable(): Boolean {
        repeat(4) {
            delay(5_000)
            if (reachable()) return true
        }
        return false
    }

    /** The platform answers, whatever it says. */
    suspend fun reachable(): Boolean = try {
        http.send(HttpRequest("GET", "${Config.SUPABASE_URL}/auth/v1/health", mapOf("apikey" to Config.SUPABASE_KEY), timeoutMillis = 5_000)).status < 500
    } catch (_: NoAnswer) {
        false
    }

    /** Rows the customer may read directly (row security on the server). */
    suspend fun rows(pathAndQuery: String): String {
        val token = sessions.accessToken()
        val request = HttpRequest(
            "GET", "${Config.SUPABASE_URL}/rest/v1/$pathAndQuery",
            mapOf("apikey" to Config.SUPABASE_KEY, "Authorization" to "Bearer $token", "User-Agent" to userAgent),
        )
        val answer = attempt(request) ?: throw ApiError(ApiError.NO_ANSWER)
        if (answer.status !in 200..299) throw ApiError.of(answer.status, answer.text, answer.header("Retry-After"))
        return answer.text
    }

    private companion object {
        val PRODUCT_REFUSALS = setOf("product_request_failed", "password_too_short", "password_too_long", "mailbox_not_found", "mail_service_error")
    }
}
