package com.kmerhosting.shared.store

import com.kmerhosting.shared.account.AccountApi
import com.kmerhosting.shared.account.TeamAccount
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
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

class AppStoreTest {
    private class Memory : SecretStore, Cache {
        val files = mutableMapOf<String, String>()
        override fun read(name: String) = files[name]
        override fun write(name: String, value: String?) { if (value == null) files.remove(name) else files[name] = value }
        override fun clear() = files.clear()
    }

    private val clock = object : Clock { override fun now() = 1_000_000L }

    private inner class Phone(answer: suspend (HttpRequest) -> String) {
        val cache = Memory()
        val calls = mutableListOf<String>()
        private val http = object : HttpEngine {
            override suspend fun send(request: HttpRequest): HttpResponse {
                calls += request.url.substringAfter("/v1/")
                val text = answer(request)
                return HttpResponse(if ("\"error\"" in text) 403 else 200, emptyMap(), text.encodeToByteArray())
            }
            override suspend fun socket(url: String, headers: Map<String, String>, protocol: String?): Socket = error("No socket")
        }
        private val sessions = SessionManager(AuthApi(http, clock, "test"), Memory(), clock).apply { save(Session("a.b.c", "r", 9_999_999_999, "me", "me@example.com")) }
        private val backend = Backend(http, sessions, "test")
        val store = AppStore(AccountApi(backend), backend, cache, clock)
    }

    private fun summary(name: String, services: String = "") = """{"profile":{"firstName":"$name"},"services":[$services],"member":null}"""
    private val HttpRequest.owner get() = headers["x-kmerhosting-account"]

    @Test
    fun anotherAccountOpenedDuringARefreshIsReadInstead() = runTest {
        val gate = CompletableDeferred<Unit>()
        val phone = Phone { request ->
            if ("summary" !in request.url || "renewals" in request.url) "{}"
            else if (request.owner == null) { gate.await(); summary("Mine") } else summary("Studio")
        }
        val first = launch { phone.store.refresh() }
        runCurrent()
        phone.store.openAccount(TeamAccount("studio", "Studio Mballa"))
        launch { phone.store.refresh() }
        gate.complete(Unit)
        first.join()
        assertEquals("Studio", phone.store.state.value.data?.summary?.profile?.firstName)
        assertEquals(setOf("account-studio"), phone.cache.files.keys)
        assertEquals(false, phone.store.state.value.loading)
    }

    @Test
    fun theNextScreenGoesOnWhenTheFirstOneCloses() = runTest {
        val gate = CompletableDeferred<Unit>()
        val phone = Phone { request ->
            if ("summary" !in request.url || "renewals" in request.url) "{}" else { gate.await(); summary("Mine") }
        }
        val first = launch { phone.store.refresh() }
        runCurrent()
        val second = launch { phone.store.refresh() }
        runCurrent()
        first.cancel()
        gate.complete(Unit)
        second.join()
        assertEquals("Mine", phone.store.state.value.data?.summary?.profile?.firstName)
        // A refresh that waited for another one does not ask again.
        val calls = phone.calls.size
        val both = List(2) { launch { phone.store.refresh() } }
        both.forEach { it.join() }
        assertEquals(calls + 3, phone.calls.size)
    }

    @Test
    fun lostAccessReturnsToOnesOwnAccount() = runTest {
        val phone = Phone { request ->
            if (request.owner != null) """{"error":{"code":"member_access_ended","message":"No"}}"""
            else if ("summary" in request.url && "renewals" !in request.url) summary("Mine") else "{}"
        }
        phone.store.openAccount(TeamAccount("studio", "Studio Mballa"))
        phone.store.refresh()
        val state = phone.store.state.value
        assertEquals("Studio Mballa", state.lostAccess)
        assertNull(state.open)
        assertEquals("Mine", state.data?.summary?.profile?.firstName)
    }

    @Test
    fun datesOfSuspendedServices() = runTest {
        val phone = Phone { request ->
            when {
                "hosting" in request.url -> """{"services":[{"id":"h","service_type":"shared_hosting","grace_ends_at":"2027-01-16T06:00:00+00:00"},{"id":"l","service_type":"lxc_vps","grace_ends_at":"2026-12-20T06:00:00+00:00"}]}"""
                "summary" in request.url && "renewals" !in request.url -> summary("Mine", """{"id":"service:h","status":"suspended","category":"cPanel Shared Hosting"},{"id":"service:l","status":"suspended","category":"LXC VPS"}""")
                else -> "{}"
            }
        }
        phone.store.refresh()
        assertEquals(listOf("2027-01-16T06:00:00+00:00", null), phone.store.state.value.data?.summary?.services?.map { it.dataKeptUntil })
    }

    @Test
    fun whatTheSummarySaysIsNotAskedAgain() = runTest {
        val phone = Phone { request ->
            if ("summary" in request.url && "renewals" !in request.url) summary(
                "Mine",
                """{"id":"service:l","status":"suspended","category":"LXC VPS","dataKeptUntil":"2027-01-16T06:00:00Z","cancelAt":null,"suspensionSource":"billing"},
                   {"id":"service:h","status":"suspended","category":"cPanel Shared Hosting","dataKeptUntil":null,"suspensionSource":"admin"},
                   {"id":"service:m","status":"active","category":"Email Hosting","mailboxCount":6}""",
            ) else "{}"
        }
        phone.store.refresh()
        val services = phone.store.state.value.data!!.summary.services
        assertEquals(listOf("2027-01-16T06:00:00Z", null, null), services.map { it.dataKeptUntil })
        assertEquals(listOf("billing", "admin", null), services.map { it.suspensionSource })
        assertEquals(6, services.last().mailboxes)
        assertEquals(0, phone.calls.count { "hosting" in it })
    }

    @Test
    fun anUnreadableAnswerIsAFailureNotACrash() = runTest {
        val phone = Phone { """{"services":"none"}""" }
        phone.store.refresh()
        assertEquals("unreadable_answer", phone.store.state.value.error?.code)
    }
}
