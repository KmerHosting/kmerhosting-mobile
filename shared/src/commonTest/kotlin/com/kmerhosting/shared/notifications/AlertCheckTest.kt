package com.kmerhosting.shared.notifications

import com.kmerhosting.shared.account.AccountApi
import com.kmerhosting.shared.auth.Clock
import com.kmerhosting.shared.format.Translator
import com.kmerhosting.shared.net.ApiError
import com.kmerhosting.shared.store.AppStore
import com.kmerhosting.shared.store.Cache
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class AlertCheckTest {
    private val server = FakeServer()
    private val prefs = FakePrefs()
    private val session = FakeSession(server).apply { signIn() }
    private val api = NotificationsApi(session.backend)
    private var rows = listOf<String>()
    private var list = """{"events":[],"hasMore":false}"""

    init {
        server.answer = { request -> if ("/rest/v1/" in request.url) "[${rows.joinToString(",")}]" else list }
    }

    private fun row(n: Int, type: String = "service_suspended", read: Boolean = false) =
        """{"id":"e$n","product":"hosting","event_type":"$type","title":"Title $n","message":"","severity":"warning","action_url":"/","occurred_at":"2026-12-29T08:0$n:00+00:00","created_at":"2026-12-29T08:0$n:00.5+00:00","read_at":${if (read) "\"2026-12-29T09:00:00+00:00\"" else "null"},"metadata":{}}"""

    private suspend fun check() = AlertCheck(api, prefs, "me").run(Translator("en"), PlainFormats, emptyList()).map { it.id }

    @Test
    fun firstRunSaysNothingThenOnlyWhatIsNew() = runTest {
        rows = listOf(row(1))
        assertTrue(check().isEmpty())
        rows = listOf(row(2), row(3, read = true))
        assertEquals(listOf("central:e2"), check())
        assertTrue("created_at=gt.2026-12-29T08%3A01%3A00.5%2B00%3A00" in server.sent.last().url)
        rows = emptyList()
        assertTrue(check().isEmpty())
        assertTrue("08%3A03" in server.sent.last().url)
    }

    @Test
    fun whatTheAppShowedIsNotAnnounced() = runTest {
        check()
        AlertLog(prefs, "me").add(listOf("central:e2"))
        rows = listOf(row(2), row(4))
        assertEquals(listOf("central:e4"), check())
        assertEquals(emptyList(), check())
    }

    @Test
    fun choicesOfThePhoneAreRespectedButSecurityStays() = runTest {
        check()
        prefs.set("alerts.me.suspensions", "off")
        prefs.set("alerts.me.security", "off")
        rows = listOf(row(2), row(3, "service_password_changed"), row(4, "service_renewal_failed"))
        assertEquals(listOf("central:e3", "central:e4"), check())
    }

    @Test
    fun aFailureLosesNothing() = runTest {
        check()
        val before = prefs.get("alerts.me.since")
        server.answer = { null }
        assertFailsWith<ApiError> { check() }
        assertEquals(before, prefs.get("alerts.me.since"))
    }

    @Test
    fun domainAndEmailEventsComeWithTheSixthCheck() = runTest {
        fun event(id: String) = """{"id":"$id","product":"domain","title":"Domain","message":"m","occurredAt":"2026-12-29T08:00:00Z","readAt":null,"severity":"warning","actionUrl":null}"""
        list = """{"events":[${event("domain:old")}],"hasMore":false}"""
        check()
        list = """{"events":[${event("domain:new")},${event("domain:old")},${event("central:x")}],"hasMore":false}"""
        val found = (1..6).map { check() }
        assertEquals(List(5) { emptyList<String>() } + listOf(listOf("domain:new")), found)
    }

    @Test
    fun listTranslatesReadsAndDeletes() = runTest {
        val none = object : Cache {
            override fun read(name: String): String? = null
            override fun write(name: String, value: String?) = Unit
            override fun clear() = Unit
        }
        val clock = object : Clock { override fun now() = 1_798_536_240_000L }
        val store = NotificationsStore(api, AppStore(AccountApi(session.backend), session.backend, none, clock), none, prefs, clock).apply { follow("me") }
        rows = listOf(row(2), row(1))
        fun event(n: Int) = """{"id":"central:e$n","product":"hosting","title":"Title $n","message":"","occurredAt":"2026-12-29T08:0$n:00+00:00","readAt":null,"severity":"warning","actionUrl":"/"}"""
        list = """{"events":[${event(2)},${event(1)}],"hasMore":true}"""
        store.refresh()
        assertEquals(listOf("service_suspended", "service_suspended"), store.state.value.all.events?.map { it.type })
        assertTrue(AlertLog(prefs, "me").has("central:e1"))
        // The next page may repeat a line that moved.
        list = """{"events":[${event(1)},${event(0)}],"hasMore":false}"""
        store.more()
        assertEquals(listOf("central:e2", "central:e1", "central:e0"), store.state.value.all.events?.map { it.id })
        // A silent refresh keeps the pages already loaded.
        list = """{"events":[${event(3)},${event(2)}],"hasMore":true}"""
        store.refresh(keepOlder = true)
        assertEquals(listOf(3, 2, 1, 0).map { "central:e$it" }, store.state.value.all.events?.map { it.id })
        assertEquals(false, store.state.value.all.hasMore)
        store.markRead(listOf("central:e3"))
        assertEquals(listOf(false, true, true, true), store.state.value.all.events?.map { it.unread })
        list = """{"deleted":true,"deletedIds":["central:e2","central:e1"]}"""
        store.delete(setOf("central:e2", "central:e1"))
        assertEquals(listOf("central:e3", "central:e0"), store.state.value.all.events?.map { it.id })
    }
}
