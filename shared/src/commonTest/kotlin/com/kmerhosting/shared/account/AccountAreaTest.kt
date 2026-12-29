package com.kmerhosting.shared.account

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
import com.kmerhosting.shared.net.json
import com.kmerhosting.shared.net.read
import com.kmerhosting.shared.store.Cache
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

private class Memory : SecretStore, Prefs, Cache {
    val values = mutableMapOf<String, String>()
    private fun put(name: String, value: String?) { if (value == null) values.remove(name) else values[name] = value }
    override fun read(name: String) = values[name]
    override fun write(name: String, value: String?) = put(name, value)
    override fun get(name: String) = values[name]
    override fun set(name: String, value: String?) = put(name, value)
    override fun clear() = values.clear()
}

/** Answers by the end of the address; null means that nobody answers. */
private class Server(private val answer: (path: String, body: String) -> Pair<Int, String>?) : HttpEngine {
    val calls = mutableListOf<String>()
    override suspend fun send(request: HttpRequest): HttpResponse {
        val path = request.url.substringAfter("/v1/")
        calls += path
        val (status, text) = answer(path, request.body.orEmpty()) ?: throw NoAnswer()
        return HttpResponse(status, emptyMap(), text.encodeToByteArray())
    }
    override suspend fun socket(url: String, headers: Map<String, String>, protocol: String?): Socket = throw NoAnswer()
}

class AccountAreaTest {
    private val clock = object : Clock { override fun now() = 1_000_000L }

    private fun backend(server: Server): Backend {
        val sessions = SessionManager(AuthApi(server, clock, "test"), Memory(), clock)
        sessions.save(Session("token", "refresh", expiresAt = 9_999_999, userId = "u1", email = "a@b.example"))
        return Backend(server, sessions, "test")
    }

    private val chrome = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/143.0.0.0 Safari/537.36"

    @Test fun devicesAreNamedFromWhatTheBrowserSays() {
        fun name(agent: String) = Device("1", userAgent = agent).let { it.app to it.system }
        assertEquals("KmerHosting" to "Android", name("KmerHosting/1.0.0 (Android 15; Pixel 8)"))
        assertEquals("Chrome" to "Windows", name(chrome))
        assertEquals("Edge" to "Windows", name("$chrome Edg/143.0.0.0"))
        assertEquals("Chrome" to "iPhone", name("Mozilla/5.0 (iPhone; CPU iPhone OS 18_1 like Mac OS X) AppleWebKit/605.1.15 CriOS/143.0 Mobile/15E148 Safari/604.1"))
        assertEquals("Safari" to "macOS", name("Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 Version/18.1 Safari/605.1.15"))
        assertEquals(null to null, name("curl/8.5"))
        assertEquals("2c0f:2a80:10…", Device("1", ipAddress = "2c0f:2a80:10:5a00::1").address)
        assertNull(Device("1", ipAddress = " ").address)
    }

    @Test fun aDeviceAlreadyGoneLeavesTheList() = runTest {
        val server = Server { path, _ ->
            if (path.endsWith("/account/sessions")) 200 to """{"currentSessionId":"a","sessions":[{"id":"a","lastSeenAt":"2026-12-29T09:24:00Z","userAgent":null,"ipAddress":"41.0.0.1","current":true,"aal":"aal1"},{"id":"b","current":false}]}"""
            else 404 to """{"error":{"code":"session_not_found","message":"Gone"}}"""
        }
        val cache = Memory()
        val api = DevicesApi(backend(server), cache)
        val devices = api.load()
        assertEquals(listOf("a"), api.signOut(devices[1], devices).map { it.id })
        assertEquals(listOf("a"), api.saved()?.map { it.id })
    }

    @Test fun onlyWhatChangedIsSaved() {
        val saved = Profile(fullName = "Aïcha Nguemo", companyName = "Agence", countryCode = "237", phone = "670000000", country = "Cameroon")
        val form = ProfileForm.of(saved)
        assertEquals("+237", form.code)
        assertTrue(form.copy(phone = "6 70 00 00 00", name = "Aïcha Nguemo ").changes(saved).isEmpty())
        assertEquals(mapOf("company_name" to "", "country_code" to "234"), form.copy(company = "", code = "+234").changes(saved))
        assertEquals(mapOf("country_code" to "225", "phone" to "0700000000"), form.copy(code = "+225", phone = "07 00 00 00 00").changes(saved))
        assertTrue(form.copy(code = "+234").foreignCode("Cameroon"))
        assertFalse(form.copy(code = "+234").foreignCode("Somewhere"))
        assertFalse(form.foreignCode("CM"))
        assertTrue(form.copy(code = "+999").unknownCode)
        assertEquals("CI", Countries.of("Cote d’Ivoire")?.iso)
        assertEquals("ST", Countries.of("São Tomé & Príncipe")?.iso)
        assertEquals("237", Countries.callingCode("00237"))
    }

    @Test fun theLastLanguageChosenIsTheOneSent() = runTest {
        var online = false
        val sent = mutableListOf<String>()
        val server = Server { path, body ->
            if (!online) null
            else if (path.endsWith("/account/profile/update")) { sent += body; 200 to """{"profile":{"preferredLanguage":"en"}}""" }
            else 200 to "{}"
        }
        val prefs = Memory()
        val sync = LanguageSync(prefs, AccountApi(backend(server)))
        assertNull(sync.choose("fr"))
        online = true
        assertEquals("en", sync.choose("en")?.preferredLanguage)
        assertEquals(listOf("""{"preferred_language":"en","preferred_language_source":"user"}"""), sent)
        assertNull(sync.send())
        assertTrue(prefs.values.isEmpty())
    }

    @Test fun aServiceListedTwiceBlocksOnce() = runTest {
        val server = Server { _, _ ->
            200 to """{"exists":true,"eligible":false,"creditMicros":18400000,"activeServiceCount":3,"blockers":[
                {"source":"central","service_type":"lxc_vps","id":"1","name":"LXC VPS · vps-douala-01","status":"active"},
                {"source":"lxc","service_type":"lxc_vps","id":"9","name":"vps-douala-01","status":"active"},
                {"source":"email","service_type":"email_hosting","id":"3","name":"agence-nguemo.com","status":"active"}]}"""
        }
        val status = DeletionApi(backend(server)).status()
        assertEquals(listOf("1", "3"), status.services.map { it.id })
        assertEquals(listOf(Service.Kind.Lxc, Service.Kind.Email), status.services.map { it.kind })
    }

    @Test fun aNewAccountWaitsBeforeItsDeletion() {
        fun status(answer: String) = json.read(DeletionStatus.serializer(), json.parseToJsonElement(answer))
        val young = status("""{"exists":true,"eligible":false,"minimumAgeDays":60,"accountAgeDays":59,"createdAt":"2026-10-31T00:00:00Z","eligibleAt":"2026-12-30T00:00:00Z","blockers":[]}""")
        assertTrue(young.tooNew)
        assertEquals("2026-12-30T00:00:00Z", young.eligibleAt)
        assertFalse(status("""{"eligible":true,"minimumAgeDays":60,"accountAgeDays":60}""").tooNew)
        // Another reason, and a server without this rule.
        assertFalse(status("""{"eligible":false,"minimumAgeDays":60,"accountAgeDays":400}""").tooNew)
        assertFalse(status("""{"eligible":false,"minimumAgeDays":0,"accountAgeDays":0}""").tooNew)
    }

    @Test fun theDeletionIsNeverSentTwice() = runTest {
        // Nobody answered, but the account is gone.
        val gone = Server { path, _ -> if (path.endsWith("/account/delete")) null else 403 to """{"error":{"code":"account_unavailable","message":""}}""" }
        assertEquals(DeletionResult.Done(false), DeletionApi(backend(gone)).delete())
        assertEquals(1, gone.calls.count { it.endsWith("/account/delete") })
        // Nobody answered, and the account is still there.
        val kept = Server { path, _ -> if (path.endsWith("/account/delete")) null else 200 to """{"exists":true,"eligible":true}""" }
        assertTrue(assertFailsWith<ApiError> { DeletionApi(backend(kept)).delete() }.offline)
        assertEquals(1, kept.calls.count { it.endsWith("/account/delete") })
    }

    @Test fun theDeletionOfANewAccountIsKeptAndTakenBack() = runTest {
        var sent = ""
        val server = Server { path, body -> if (path.endsWith("/account/delete")) sent = body; 200 to """{"deleted":false,"scheduled":true,"scheduledFor":"2027-02-18T06:00:00Z","emailSent":true}""" }
        assertEquals(DeletionResult.Waiting, DeletionApi(backend(server)).delete())
        assertEquals("""{"confirmation":"DELETE","schedule":true}""", sent)
        DeletionApi(backend(server)).cancel()
        assertTrue(server.calls.last().endsWith("/account/deletion/cancel"))
        // Nobody answered, but the request is there.
        val kept = Server { path, _ -> if (path.endsWith("/account/delete")) null else 200 to """{"exists":true,"accountAgeDays":9,"minimumAgeDays":60,"scheduledFor":"2027-02-18T06:00:00Z"}""" }
        assertEquals(DeletionResult.Waiting, DeletionApi(backend(kept)).delete())
        assertEquals(1, kept.calls.count { it.endsWith("/account/delete") })
    }

    @Test fun aRefusedDeletionIsSaidAndNothingIsSentAgain() = runTest {
        var sent = ""
        val server = Server { _, body -> sent = body; 400 to """{"error":{"code":"account_deletion_confirmation_mismatch","message":"No"}}""" }
        assertEquals(400, assertFailsWith<ApiError> { DeletionApi(backend(server)).delete() }.status)
        assertEquals("""{"confirmation":"DELETE","schedule":true}""", sent)
        assertEquals(1, server.calls.size)
    }

    @Test fun theSessionIsMarkedAsMobile() = runTest {
        var sent = ""
        val server = Server { _, body -> sent = body; 200 to """{"profile":{},"created":false}""" }
        AccountApi(backend(server)).ensureProfile("fr")
        assertEquals("""{"client":"mobile","preferredLanguage":"fr"}""", sent)
    }

    @Test fun alertsBelongToOneCustomer() {
        val prefs = Memory()
        val mine = AlertChoices(prefs, "u1")
        assertFalse(mine.wants(Alert.Orders))
        mine.choose(Alert.Orders, true)
        mine.choose(Alert.Security, false)
        assertTrue(mine.wants(Alert.Orders) && mine.wants(Alert.Security))
        assertFalse(AlertChoices(prefs, "u2").wants(Alert.Orders))
        mine.forget()
        assertFalse(mine.wants(Alert.Orders))
    }
}
