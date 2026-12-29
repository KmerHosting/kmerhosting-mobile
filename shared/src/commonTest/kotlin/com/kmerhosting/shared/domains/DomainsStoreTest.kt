package com.kmerhosting.shared.domains

import com.kmerhosting.shared.account.AccountApi
import com.kmerhosting.shared.account.Service
import com.kmerhosting.shared.auth.AuthApi
import com.kmerhosting.shared.auth.Clock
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
import com.kmerhosting.shared.net.json
import com.kmerhosting.shared.store.AppStore
import com.kmerhosting.shared.store.Cache
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

private const val HOUR = 3_600_000L

class DomainsStoreTest {
    private var now = 1_798_536_240_000L
    private val clock = object : Clock { override fun now() = this@DomainsStoreTest.now }
    private val memory = object : Cache, SecretStore {
        val files = mutableMapOf<String, String>()
        override fun read(name: String) = files[name]
        override fun write(name: String, value: String?) { if (value == null) files -= name else files[name] = value }
        override fun clear() = files.clear()
    }

    /** Requests received, as "METHOD path payload", and the answers to give, by the start of that line. */
    private val calls = mutableListOf<String>()
    private val answers = mutableMapOf<String, () -> Pair<Int, String>>()

    private val engine = object : HttpEngine {
        override suspend fun send(request: HttpRequest): HttpResponse {
            val sent = json.parseToJsonElement(request.body!!).jsonObject
            val line = if ("gateway" in request.url) "${sent.text("method")} ${sent.text("path")} ${sent["payload"] ?: ""}"
            else "${request.url.substringAfter("path=").replace("%2F", "/")} $sent"
            calls += line
            val (status, text) = answers.entries.filter { line.startsWith(it.key) }.maxByOrNull { it.key.length }?.value?.invoke() ?: error("No answer for $line")
            return HttpResponse(status, emptyMap(), text.encodeToByteArray())
        }
        override suspend fun socket(url: String, headers: Map<String, String>, protocol: String?): Socket = throw NoAnswer()
    }

    private fun JsonObject.text(name: String) = getValue(name).toString().trim('"')
    private fun answer(start: String, text: String, status: Int = 200) { answers[start] = { status to text } }

    private fun store(): DomainsStore {
        val sessions = SessionManager(AuthApi(engine, clock, "test"), memory, clock)
        sessions.save(Session("token", "refresh", now / 1000 + 9 * HOUR, "user", "aicha@agence.example"))
        val backend = Backend(engine, sessions, "test")
        val account = AccountApi(backend)
        return DomainsStore(backend, account, AppStore(account, backend, memory, clock), memory, clock)
    }

    private val service = Service("service:s1", "Domain · agence.com", status = "active", category = "Domain")

    private fun row(source: String) = answer("/hosting/summary", """{"services":[{"id":"s1","source_system":"$source","source_record_id":"d1","activated_at":"2024-03-02T00:00:00Z","renews_at":"2027-03-02T00:00:00Z"}]}""")

    private fun zone(vararg records: String, synced: Boolean = true, managed: Boolean = true) =
        answer("GET /domains/d1/dns", """{"records":[${records.joinToString()}],"dns":{"dnsManagedActive":$managed,"domainConfirmed":true},"synced":$synced}""")

    private val twoAddresses = """{"id":"r1","name":"app","type":"A","contents":["203.0.113.24","203.0.113.25"],"ttl":1800,"status":"active"}"""

    private suspend fun native(): DomainsStore {
        row("domain-store")
        answer("GET /domains/d1 ", """{"domain":{"id":"d1","domain_name":"agence.com","status":"active","expires_at":"2027-03-02T00:00:00Z","locked":true,"privacy_enabled":false,"nameservers":["ns1.example.com"]}}""")
        return store().also { it.readDomain(service); it.readZone(service) }
    }

    private suspend fun partner(): DomainsStore {
        row("domain")
        answer("/list", """{"domains":[{"id":"domain-record:d1","name":"agence.com","status":"active","lifecycleStatus":"registered","expiresAt":"2027-03-02T00:00:00Z","locked":true,"privacyLevel":"high","nameserverProvider":"basic","nameservers":["ns1.example.com"]}]}""")
        answer("/dns/list", """{"total":3,"records":[{"type":"A","name":"app","ttl":1800,"address":"203.0.113.24","group":{"type":"custom"}},{"type":"MX","name":"@","ttl":1800,"exchange":"mail.agence.com","preference":10,"group":{"type":"product"}},{"type":"SRV","name":"_sip._tcp","ttl":60,"port":5060}]}""")
        return store().also { it.readDomain(service); it.readZone(service) }
    }

    private fun DomainsStore.lines(): List<String> = state(service).value.zone!!.records.map { "${it.type} ${it.name} ${it.content}" }

    @Test
    fun bothAnswersGiveTheSameModel() = runTest {
        zone(twoAddresses, """{"id":"r2","name":"@","type":"MX","contents":["10 mail.agence.com"],"ttl":"3600"}""", """{"id":"r3","name":"@","type":"SOA","contents":["x"],"ttl":3600}""")
        val first = native()
        assertEquals(listOf("MX @ 10 mail.agence.com", "A app 203.0.113.24", "A app 203.0.113.25"), first.lines())
        first.state(service).value.let {
            assertEquals(true, it.domain!!.transferLock)
            assertEquals(false, it.domain!!.privacy)
            assertEquals(true, it.managed)
        }
        assertFalse(DnsType.ALIAS in first.abilities(service).types)

        memory.clear()
        val second = partner()
        assertEquals(listOf("MX @ 10 mail.agence.com", "SRV _sip._tcp 5060", "A app 203.0.113.24"), second.lines())
        assertEquals(listOf(true, true, false), second.state(service).value.zone!!.records.map { it.readOnly })
        assertEquals(true, second.state(service).value.managed)
        assertTrue(DnsType.ALIAS in second.abilities(service).types)
    }

    @Test
    fun theOtherValuesOfARowAreKept() = runTest {
        zone(twoAddresses)
        val store = native()
        answer("PUT /domains/d1/dns/r1", """{"record":{"id":"r1","name":"app","type":"A","contents":["203.0.113.24","203.0.113.25","203.0.113.26"],"ttl":1800}}""")
        store.save(service, null, DnsRecord("A", "app", "203.0.113.26", 1800))
        assertEquals("""PUT /domains/d1/dns/r1 {"type":"A","name":"app","contents":["203.0.113.24","203.0.113.25","203.0.113.26"],"ttl":1800}""", calls.last())

        answer("PUT /domains/d1/dns/r1", """{"record":{"id":"r1","name":"app","type":"A","contents":["203.0.113.24","203.0.113.26"],"ttl":1800}}""")
        store.delete(service, DnsRecord("A", "app", "203.0.113.25", 1800))
        assertTrue(calls.last().contains(""""contents":["203.0.113.24","203.0.113.26"]"""), calls.last())
        assertEquals(listOf("A app 203.0.113.24", "A app 203.0.113.26"), store.lines())
    }

    @Test
    fun aLostAnswerIsCheckedInTheZoneAndNeverSentTwice() = runTest {
        zone(twoAddresses)
        val store = native()
        val text = DnsRecord("TXT", "@", "hello", 1800)
        // The server applied it, the phone never heard back.
        answers["POST /domains/d1/dns"] = { zone(twoAddresses, """{"id":"r9","name":"@","type":"TXT","contents":["hello"],"ttl":1800}"""); throw NoAnswer() }
        store.save(service, null, text)
        assertEquals(1, calls.count { it.startsWith("POST") })
        assertTrue(text in store.state(service).value.zone!!)

        // Neither the change nor the zone can be confirmed: the next attempt reads first.
        answers["DELETE /domains/d1/dns/r9"] = { answers["GET /domains/d1/dns"] = { throw NoAnswer() }; throw NoAnswer() }
        assertEquals(DomainErrors.UNCONFIRMED, assertFailsWith<ApiError> { store.delete(service, text) }.code)
        zone(twoAddresses)
        store.delete(service, text)
        assertEquals(1, calls.count { it.startsWith("DELETE") })
        assertFalse(text in store.state(service).value.zone!!)
    }

    @Test
    fun aRefusalChangesNothing() = runTest {
        zone(twoAddresses)
        val store = native()
        answer("PUT /domains/d1/dns/r1", """{"error":{"code":"invalid_a_record","message":"x"}}""", 400)
        assertEquals("invalid_a_record", assertFailsWith<ApiError> { store.save(service, null, DnsRecord("A", "app", "1.1.1.1", 1800)) }.code)
        assertEquals(2, store.lines().size)
    }

    @Test
    fun recordsOfTheEmailAreLockedByTheServer() = runTest {
        val mail = """{"id":"r2","name":"@","type":"MX","contents":["10 mail.kmerhosting.com"],"ttl":3600"""
        val signature = """{"id":"r3","name":"dkim._domainkey","type":"TXT","contents":["mine"],"ttl":3600}"""
        fun DomainsStore.locked() = state(service).value.zone!!.protectingEmail(true).records.filter { it.readOnly }.map { it.type }
        // An older server marks nothing: the app recognises them.
        zone("$mail}", signature)
        val store = native()
        assertEquals(listOf("MX", "TXT"), store.locked())
        // Marked meanwhile: the refusal brings the lock to the list.
        answer("DELETE /domains/d1/dns/r2", """{"error":{"code":"managed_dns_record","message":"No"}}""", 409)
        zone("$mail,\"managed\":true}", signature)
        assertEquals(DomainErrors.MANAGED, assertFailsWith<ApiError> { store.delete(service, DnsRecord("MX", "@", "mail.kmerhosting.com", 3600, 10)) }.code)
        assertEquals(listOf("MX"), store.locked())
        assertTrue(store.state(service).value.zone!!.records.single { it.type == "MX" }.email)
    }

    @Test
    fun anEditAtThePartnerSavesThenRemoves() = runTest {
        val store = partner()
        answer("/dns/save", """{"accepted":true}""")
        answer("/dns/delete", """{"accepted":true}""")
        val old = DnsRecord("A", "app", "203.0.113.24", 1800)
        store.save(service, old, old.copy(value = "203.0.113.30"))
        assertEquals("""/dns/save {"domainId":"domain-record:d1","force":false,"items":[{"type":"A","name":"app","address":"203.0.113.30","ttl":1800}]}""", calls[calls.size - 2])
        assertEquals("""/dns/delete {"domainId":"domain-record:d1","items":[{"type":"A","name":"app","address":"203.0.113.24"}]}""", calls.last())

        // The time to live alone: nothing to remove.
        store.save(service, old.copy(value = "203.0.113.30"), old.copy(value = "203.0.113.30", ttl = 60))
        assertTrue(calls.last().startsWith("/dns/save"))
    }

    @Test
    fun anUnreadableZoneIsNotAnEmptyOne() = runTest {
        zone(synced = false)
        val store = native()
        assertEquals(DomainErrors.ZONE_UNAVAILABLE, store.state(service).value.zoneError?.code)
        assertNull(store.state(service).value.zone)
        zone(managed = false)
        store.readZone(service)
        assertEquals(emptyList(), store.state(service).value.zone?.records)
        assertEquals(false, store.state(service).value.managed)
        assertNull(store.state(service).value.zoneError)
    }

    @Test
    fun states() {
        fun word(status: String, domain: String? = null, renew: Boolean = false, days: Int = 6) =
            domainState(service.copy(status = status, autoRenew = renew), domain?.let { Domain("agence.com", it) }, now, now + days * 24 * HOUR).word
        assertEquals("Expires soon", word("active"))
        assertEquals("Active", word("active", renew = true))
        assertEquals("Active", word("active", days = 60))
        assertEquals("Expired", word("active", "redemption"))
        assertEquals("Expired", word("grace"))
        assertEquals("Pending", word("active", "transfer_pending"))
        assertEquals("Cancelled", word("cancelled", "expired"))
    }
}
