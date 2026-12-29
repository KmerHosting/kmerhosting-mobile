package com.kmerhosting.shared.vps

import com.kmerhosting.shared.net.ApiError
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest

class VpsSessionTest {
    private val launch = "POST dashboard-auth-v2/sso/launch"
    private val exchange = "POST api/auth/kmerhosting"

    @Test
    fun aTicketGivesOneCookieForParallelCalls() = runTest {
        val phone = Phone(FakeServer { answer("{}") })
        List(3) { async { phone.session.call("GET", "/api/instances/$it") } }.awaitAll()
        assertEquals(listOf(launch, exchange), phone.server.paths.filter { "instances" !in it })
        val calls = phone.server.requests.filter { "/api/" in it.url }
        assertTrue(calls.none { call -> call.headers.keys.any { it.equals("Origin", true) || it.equals("Referer", true) || it.equals("Authorization", true) } })
        assertTrue(calls.filter { "instances" in it.url }.all { it.headers["Cookie"] == "yts_session=cookie-1" })
    }

    @Test
    fun theCookieSurvivesARestartAndIsRenewedOnceWhenRefused() = runTest {
        val phone = Phone(FakeServer { answer("""{"ok":true}""") })
        phone.session.call("GET", "/api/instances/a")
        val next = VpsSession(phone.server, phone.backend, phone.sessions, phone.secrets, "test")
        phone.server.requests.clear()
        next.call("GET", "/api/instances/a")
        assertEquals(listOf("GET api/instances/a"), phone.server.paths)

        // A refused change did not run: it is sent again with the new cookie.
        phone.server.requests.clear()
        phone.server.refusedCookies += "cookie-1"
        next.call("POST", "/api/instances/a/actions")
        assertEquals(listOf("POST api/instances/a/actions", launch, exchange, "POST api/instances/a/actions"), phone.server.paths)
    }

    @Test
    fun aSecondRefusalIsAnErrorAndNotTheEndOfTheAccountSession() = runTest {
        val phone = Phone(FakeServer { answer("""{"error":"Authentication required"}""", 401) })
        val error = assertFailsWith<ApiError> { phone.session.call("GET", "/api/instances/a") }
        assertEquals(VpsSession.REFUSED, error.code)
        assertEquals(false, error.sessionEnded)
        assertEquals("person-1", phone.sessions.session?.userId)
    }

    @Test
    fun anotherAccountGetsItsOwnCookie() = runTest {
        val phone = Phone(FakeServer { answer("{}") })
        phone.session.call("GET", "/api/instances/a")
        phone.backend.memberAccount = "owner-2"
        phone.session.call("GET", "/api/instances/b")
        assertEquals("yts_session=cookie-2", phone.server.requests.last().headers["Cookie"])
        assertEquals("owner-2", phone.server.requests.last { it.url.endsWith("/sso/launch") }.headers["x-kmerhosting-account"])
    }

    @Test
    fun signOutTellsThePortalAndForgets() = runTest {
        val phone = Phone(FakeServer { answer("{}") })
        phone.session.call("GET", "/api/instances/a")
        phone.session.close()
        assertEquals("POST api/auth/logout", phone.server.paths.last())
        assertNull(phone.secrets.values["vps-session"])
    }

    @Test
    fun anHtmlFailureAndAPlainRefusalKeepTheirStatus() = runTest {
        val html = Phone(FakeServer { answer("<html>", 500) })
        assertEquals("vps_500", assertFailsWith<ApiError> { html.session.call("GET", "/a") }.code)
        val busy = Phone(FakeServer { answer("""{"error":"Another action is already in progress"}""", 409) })
        assertEquals("vps_409", assertFailsWith<ApiError> { busy.session.call("POST", "/a") }.code)
        val member = Phone(FakeServer { answer("""{"error":"No","code":"member_permission_required"}""", 403) })
        assertTrue(assertFailsWith<ApiError> { member.session.call("POST", "/a") }.forbidden)
    }
}
