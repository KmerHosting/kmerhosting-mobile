package com.kmerhosting.shared.vps

import com.kmerhosting.shared.auth.AuthApi
import com.kmerhosting.shared.auth.Clock
import com.kmerhosting.shared.auth.SecretStore
import com.kmerhosting.shared.auth.Session
import com.kmerhosting.shared.auth.SessionManager
import com.kmerhosting.shared.net.Backend
import com.kmerhosting.shared.net.HttpEngine
import com.kmerhosting.shared.net.HttpRequest
import com.kmerhosting.shared.net.HttpResponse
import com.kmerhosting.shared.net.Socket
import com.kmerhosting.shared.store.Cache

internal object FixedClock : Clock { override fun now() = 1_798_536_240_000L }

internal class Memory : SecretStore, Cache {
    val values = mutableMapOf<String, String>()
    override fun read(name: String) = values[name]
    override fun write(name: String, value: String?) { if (value == null) values.remove(name) else values[name] = value }
    override fun clear() = values.clear()
}

/** Plays the Edge Functions and the VPS portal: a ticket works once, a cookie as long as it is not refused. */
internal class FakeServer(private val portal: (HttpRequest) -> HttpResponse) : HttpEngine {
    val requests = mutableListOf<HttpRequest>()
    val refusedCookies = mutableSetOf<String>()
    private var count = 0

    val paths get() = requests.map { it.method + " " + it.url.substringAfter("//").substringAfter('/').removePrefix("functions/v1/") }

    override suspend fun send(request: HttpRequest): HttpResponse {
        requests += request
        return when {
            request.url.endsWith("/sso/launch") -> answer("""{"authorizeUrl":"https://lxc.kmerhosting.com/login?kh_sso=ticket%2D${++count}&return_to=%2Fdashboard","expiresAt":"2026-12-29T09:30:00Z"}""")
            request.url.endsWith("/api/auth/kmerhosting") -> {
                check(request.body == """{"ticket":"ticket-$count"}""") { "Wrong ticket: ${request.body}" }
                answer("""{"ok":true}""", headers = mapOf("set-cookie" to "other=1; Path=/\nyts_session=cookie-$count; Path=/; HttpOnly; Max-Age=604800"))
            }
            request.url.endsWith("/api/auth/logout") -> answer("""{"ok":true}""")
            request.headers["Cookie"]?.removePrefix("yts_session=") in refusedCookies -> answer("""{"error":"Session expired"}""", 401)
            else -> portal(request)
        }
    }

    override suspend fun socket(url: String, headers: Map<String, String>, protocol: String?): Socket = error("Not used")
}

internal fun answer(body: String, status: Int = 200, headers: Map<String, String> = emptyMap()) = HttpResponse(status, headers, body.encodeToByteArray())

internal class Phone(val server: FakeServer, val secrets: Memory = Memory()) {
    val sessions = SessionManager(AuthApi(server, FixedClock, "test"), secrets, FixedClock).apply { save(Session("token", "refresh", FixedClock.now() / 1000 + 3600, "person-1", "a@example.com")) }
    val backend = Backend(server, sessions, "test")
    val session = VpsSession(server, backend, sessions, secrets, "test")
}
