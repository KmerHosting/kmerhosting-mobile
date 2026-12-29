package com.kmerhosting.shared.notifications

import com.kmerhosting.shared.auth.AuthApi
import com.kmerhosting.shared.auth.Clock
import com.kmerhosting.shared.auth.Prefs
import com.kmerhosting.shared.auth.SecretStore
import com.kmerhosting.shared.auth.Session
import com.kmerhosting.shared.auth.SessionManager
import com.kmerhosting.shared.format.Formats
import com.kmerhosting.shared.net.Backend
import com.kmerhosting.shared.net.HttpEngine
import com.kmerhosting.shared.net.HttpRequest
import com.kmerhosting.shared.net.HttpResponse
import com.kmerhosting.shared.net.NoAnswer
import com.kmerhosting.shared.net.Socket

internal class FakePrefs : Prefs {
    val values = mutableMapOf<String, String?>()
    override fun get(name: String) = values[name]
    override fun set(name: String, value: String?) { values[name] = value }
}

internal class FakeServer : HttpEngine {
    val sent = mutableListOf<HttpRequest>()
    val sockets = mutableListOf<Socket>()
    var answer: (HttpRequest) -> String? = { null }
    var open: () -> Socket = { throw NoAnswer() }
    override suspend fun send(request: HttpRequest): HttpResponse {
        sent += request
        return HttpResponse(200, emptyMap(), (answer(request) ?: throw NoAnswer()).encodeToByteArray())
    }
    override suspend fun socket(url: String, headers: Map<String, String>, protocol: String?): Socket = open().also { sockets += it }
}

internal class FakeSession(http: HttpEngine, var now: () -> Long = { 0 }) {
    private val clock = object : Clock { override fun now() = this@FakeSession.now() }
    private val secrets = object : SecretStore {
        override fun read(name: String): String? = null
        override fun write(name: String, value: String?) = Unit
    }
    val sessions = SessionManager(AuthApi(http, clock, "test"), secrets, clock)
    val backend = Backend(http, sessions, "test")
    fun signIn(token: String = "a.b.c", expiresAt: Long = 9_999_999) = sessions.save(Session(token, "refresh", expiresAt, "me", "a@example.com"))
}

/** Plain English, enough to read the sentences. */
internal object PlainFormats : Formats {
    override fun millis(iso: String?): Long? = iso?.let { text -> runCatching { kotlin.time.Instant.parse(if ('T' in text) text else "${text}T00:00:00Z") }.getOrNull()?.toEpochMilliseconds() }
    override fun day(millis: Long) = kotlin.time.Instant.fromEpochMilliseconds(millis).toString().take(10)
    override fun fullDay(millis: Long) = day(millis)
    override fun longDay(millis: Long) = day(millis)
    override fun time(millis: Long) = ""
    override fun isToday(millis: Long) = false
    override fun money(micros: Long, signed: Boolean) = "$${micros / 1_000_000}.${(micros / 10_000 % 100).toString().padStart(2, '0')}"
    override fun size(bytes: Long) = "$bytes"
    override fun number(value: Double, decimals: Int) = "$value"
}

internal const val TICKET = "7f21a9c4-0000-4000-8000-000000000001"
internal const val SERVICE = "11111111-0000-4000-8000-000000000002"
