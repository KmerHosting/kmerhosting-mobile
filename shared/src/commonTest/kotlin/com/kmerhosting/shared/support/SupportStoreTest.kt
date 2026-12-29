package com.kmerhosting.shared.support

import com.kmerhosting.shared.auth.AuthApi
import com.kmerhosting.shared.auth.Clock
import com.kmerhosting.shared.auth.Prefs
import com.kmerhosting.shared.auth.SecretStore
import com.kmerhosting.shared.auth.Session
import com.kmerhosting.shared.auth.SessionManager
import com.kmerhosting.shared.net.ApiError
import com.kmerhosting.shared.net.Backend
import com.kmerhosting.shared.net.HttpEngine
import com.kmerhosting.shared.net.HttpRequest
import com.kmerhosting.shared.net.HttpResponse
import com.kmerhosting.shared.net.NoAnswer
import com.kmerhosting.shared.net.Socket
import com.kmerhosting.shared.store.Cache
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class SupportStoreTest {
    private val sent = mutableListOf<HttpRequest>()
    private var answer: (String) -> String? = { null }

    private val http = object : HttpEngine {
        override suspend fun send(request: HttpRequest): HttpResponse {
            sent += request
            val path = request.url.substringAfterLast('/')
            val text = answer(path) ?: throw NoAnswer()
            return HttpResponse(if (text.startsWith("{\"error\"")) 400 else 200, emptyMap(), text.encodeToByteArray())
        }
        override suspend fun socket(url: String, headers: Map<String, String>, protocol: String?): Socket = throw NoAnswer()
    }
    private val memory = mutableMapOf<String, String?>()
    private val prefs = object : Prefs {
        override fun get(name: String) = memory[name]
        override fun set(name: String, value: String?) { memory[name] = value }
    }
    private val files = mutableMapOf<String, String?>()
    private val cache = object : Cache {
        override fun read(name: String) = files[name]
        override fun write(name: String, value: String?) { files[name] = value }
        override fun clear() = files.clear()
    }
    private val clock = object : Clock { override fun now() = 1_000_000L }

    private fun store(): SupportStore {
        val secrets = object : SecretStore {
            override fun read(name: String): String? = null
            override fun write(name: String, value: String?) = Unit
        }
        val sessions = SessionManager(AuthApi(http, clock, "test"), secrets, clock)
        sessions.save(Session("a.b.c", "refresh", 9_999_999, "user", "a@example.com"))
        return SupportStore(SupportApi(Backend(http, sessions, "test"), http), cache, prefs, clock).apply { follow("user") }
    }

    private fun ticket(id: String, by: String = "staff", at: String = "2026-12-29T08:20:00+00:00", subject: String = "Restore my site") =
        """{"id":"$id","reference":"KH-7F21A9C4","department":"support@kmerhosting.com","subject":"$subject","status":"answered","createdAt":"2026-12-29T07:41:00Z","updatedAt":"$at","lastReplyAt":"$at","lastReplyBy":"$by","closedAt":null,"rating":null,"ratingComment":null,"ratedAt":null}"""

    private fun thread(vararg bodies: String) =
        """{"ticket":${ticket("t1")},"messages":[${bodies.withIndex().joinToString(",") { (i, body) -> """{"id":"m$i","author":"customer","authorName":null,"body":"$body","createdAt":"2026-12-29T07:41:00Z","attachments":[{"id":"f1","name":"error-page.png","contentType":"image/png","size":430080}]}""" }}]}"""

    private fun calls(path: String) = sent.count { it.url.endsWith("/account/support/$path") }

    @Test
    fun firstListHasNoDotThenANewReplyHasOneUntilItIsOpened() = runTest {
        val store = store()
        answer = { """{"tickets":[${ticket("t1")}]}""" }
        store.refresh()
        assertTrue(store.state.value.unread.isEmpty())
        answer = { """{"tickets":[${ticket("t1", at = "2026-12-29T09:00:00+00:00")}]}""" }
        store.refresh()
        assertEquals(setOf("t1"), store.state.value.unread)
        answer = { """{"ticket":${ticket("t1", at = "2026-12-29T09:00:00+00:00")},"messages":[]}""" }
        store.opened = "t1"
        store.open("t1")
        assertTrue(store.state.value.unread.isEmpty())
    }

    @Test
    fun savedListIsReadableWithoutNetwork() = runTest {
        store().apply { answer = { """{"tickets":[${ticket("t1")}]}""" }; refresh() }
        val later = store()
        answer = { null }
        later.refresh()
        assertEquals("Restore my site", later.state.value.tickets?.single()?.subject)
        assertTrue(later.state.value.error?.offline == true)
        assertEquals(1_000_000L, later.state.value.savedAt)
    }

    @Test
    fun requestThatArrivedDespiteALostAnswerIsNotSentTwice() = runTest {
        val store = store()
        answer = { """{"tickets":[]}""" }
        store.refresh()
        answer = { path -> if (path == "list") """{"tickets":[${ticket("t9", subject = "Move my domain")}]}""" else null }
        val created = store.create(Department.Migrations, " Move my domain ", "Can you move my domain?", emptyList())
        assertEquals(CreatedTicket("t9", "KH-7F21A9C4"), created)
        assertEquals(1, calls("tickets"))
        val body = sent.first { it.url.endsWith("/tickets") }.body.orEmpty()
        assertTrue("\"recipient\":\"migrations@kmerhosting.com\"" in body && "\"subject\":\"Move my domain\"" in body)
    }

    @Test
    fun secondTryOfADoubtfulRequestLooksForItFirst() = runTest {
        val store = store()
        answer = { """{"tickets":[]}""" }
        store.refresh()
        answer = { null }
        assertFailsWith<ApiError> { store.create(Department.Support, "Subject", "A long message", emptyList()) }
        answer = { path -> if (path == "list") """{"tickets":[${ticket("t9", subject = "Subject")}]}""" else null }
        assertEquals("t9", store.create(Department.Support, "Subject", "A long message", emptyList()).id)
        assertEquals(1, calls("tickets"))
    }

    private fun keys(path: String) = sent.filter { it.url.endsWith("/account/support/$path") }.map { it.body.orEmpty().substringAfter("\"requestKey\":\"").substringBefore('"') }

    @Test
    fun oneKeyForOneDraftAndItsNextTries() = runTest {
        val store = store()
        answer = { """{"tickets":[]}""" }
        store.refresh()
        answer = { path -> if (path == "list") """{"tickets":[]}""" else null }
        repeat(2) { assertFailsWith<ApiError> { store.create(Department.Support, "Subject", "A long message", emptyList(), "s1") } }
        assertFailsWith<ApiError> { store.create(Department.Support, "Subject", "Another message", emptyList(), "s1") }
        answer = { path -> if (path == "list") """{"tickets":[]}""" else """{"ticketId":"t1","reference":"KH-1"}""" }
        repeat(2) { store.create(Department.Support, "Subject", "Another message", emptyList(), "s1") }
        val keys = keys("tickets")
        assertEquals(36, keys.first().length)
        assertEquals(listOf(0, 0, 1, 1, 2), keys.map { keys.distinct().indexOf(it) })
        assertTrue("\"serviceId\":\"s1\"" in sent.last { it.url.endsWith("/tickets") }.body.orEmpty())
    }

    @Test
    fun aReplySentAgainKeepsItsKey() = runTest {
        val store = store()
        answer = { path -> if (path == "view") thread("Hello") else null }
        assertFailsWith<ApiError> { store.reply("t1", "Thank you", emptyList()) }
        answer = { path -> if (path == "view") thread("Hello") else thread("Hello", "Thank you") }
        store.retry("t1")
        store.reply("t1", "Thank you", emptyList())
        val keys = keys("reply")
        assertEquals(listOf(0, 0, 1), keys.map { keys.distinct().indexOf(it) })
    }

    @Test
    fun replyThatFailedIsKeptAndLeavesOnce() = runTest {
        val store = store()
        answer = { thread("Hello") }
        store.open("t1")
        answer = { null }
        assertFailsWith<ApiError> { store.reply("t1", "Thank you", emptyList()) }
        assertEquals("Thank you", store.state.value.unsent["t1"]?.text)
        // It had arrived after all: the next try only reads the conversation.
        answer = { path -> if (path == "view") thread("Hello", "Thank you") else null }
        store.retry("t1")
        assertNull(store.state.value.unsent["t1"])
        assertEquals(2, store.state.value.threads["t1"]?.messages?.size)
        assertEquals(1, calls("reply"))
    }

    @Test
    fun sameWordsSentEarlierAreNotTakenForTheNewReply() = runTest {
        val store = store()
        answer = { thread("Hello") }
        store.open("t1")
        answer = { path -> if (path == "view") thread("Hello") else null }
        assertFailsWith<ApiError> { store.reply("t1", "Hello", emptyList()) }
        assertEquals("Hello", store.state.value.unsent["t1"]?.text)
    }

    @Test
    fun filesLeaveInOneBase64LineAndFiltersWorkOnThePhone() = runTest {
        val store = store()
        answer = { thread("Hello") }
        store.reply("t1", "See this", listOf(Upload("a.png", "image/png", ByteArray(100) { it.toByte() })))
        val body = sent.last().body.orEmpty()
        assertFalse("\\n" in body || "\\r" in body)
        assertTrue("\"contentType\":\"image/png\"" in body)
        val list = listOf(Ticket("1", "KH-A", "billing@kmerhosting.com", "Invoice", "closed"), Ticket("2", "KH-B", "support@kmerhosting.com", "Site", "open"))
        assertEquals(listOf("1"), list.matching(TicketFilter.All, "billing").map { it.id })
        assertEquals(listOf("2"), list.matching(TicketFilter.Active, "").map { it.id })
        assertEquals(emptyList(), list.matching(TicketFilter.Closed, "kh-b"))
    }
}
