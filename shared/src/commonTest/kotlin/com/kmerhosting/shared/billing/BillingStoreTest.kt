package com.kmerhosting.shared.billing

import com.kmerhosting.shared.Kmer
import com.kmerhosting.shared.account.TeamAccount
import com.kmerhosting.shared.auth.Clock
import com.kmerhosting.shared.auth.Crypto
import com.kmerhosting.shared.auth.Prefs
import com.kmerhosting.shared.auth.SecretStore
import com.kmerhosting.shared.auth.Session
import com.kmerhosting.shared.net.HttpEngine
import com.kmerhosting.shared.net.HttpRequest
import com.kmerhosting.shared.net.HttpResponse
import com.kmerhosting.shared.net.NoAnswer
import com.kmerhosting.shared.net.Socket
import com.kmerhosting.shared.net.int
import com.kmerhosting.shared.net.json
import com.kmerhosting.shared.store.Cache
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.jsonObject

class BillingStoreTest {
    private class Server : HttpEngine {
        /** Newest first, like the real history. */
        var movements = (60 downTo 1).map { "m$it" }
        var pdf = "%PDF-1.7"
        var online = true
        val asked = mutableListOf<String>()

        override suspend fun send(request: HttpRequest): HttpResponse {
            if (!online) throw NoAnswer()
            val path = request.url.substringAfter("/functions/v1/")
            asked += path
            val body = json.parseToJsonElement(request.body ?: "{}").jsonObject
            val answer = when (path) {
                "dashboard-auth-v2/account/credit/history" -> {
                    val rows = movements.drop(body.int("page")!! * body.int("limit")!!).take(body.int("limit")!!)
                    val entries = rows.joinToString { """{"id":"$it","type":"service_debit","amountMicros":-4990000,"balanceAfterMicros":1,"product":"lxc","description":"","createdAt":"2026-12-11T06:00:00.123456+00:00"}""" }
                    """{"entries":[$entries],"total":${movements.size},"page":0,"limit":25}"""
                }
                "dashboard-auth-v2/account/billing-documents" -> DOCUMENTS
                "dashboard-auth-v2/account/billing-documents/download" -> pdf
                else -> return HttpResponse(404, emptyMap(), """{"error":{"code":"route_not_found","message":"No."}}""".encodeToByteArray())
            }
            return HttpResponse(200, emptyMap(), answer.encodeToByteArray())
        }

        override suspend fun socket(url: String, headers: Map<String, String>, protocol: String?): Socket = throw NoAnswer()
    }

    private class Memory : SecretStore, Prefs, Cache {
        val files = mutableMapOf<String, String>()
        override fun read(name: String) = files[name]
        override fun write(name: String, value: String?) { if (value == null) files.remove(name) else files[name] = value }
        override fun get(name: String) = files[name]
        override fun set(name: String, value: String?) = write(name, value)
        override fun clear() = files.clear()
    }

    private object NoCrypto : Crypto {
        override fun random(size: Int) = ByteArray(size)
        override fun sha256(bytes: ByteArray) = bytes
        override fun sha1(bytes: ByteArray) = bytes
    }

    private val server = Server()
    private val files = Memory()
    private val kmer = Kmer(server, Memory(), Memory(), files, object : Clock { override fun now() = 1_000L }, NoCrypto, "test")
        .apply { sessions.save(Session("token", "refresh", 9_999_999_999, "user", "aicha@agence.example")) }
    private val store = newStore()

    private fun newStore() = BillingStore(BillingApi(kmer.backend), files, kmer.store)

    @Test fun readsPagesWithoutRepeatingAMovement() = runTest {
        store.refresh()
        assertEquals(25, store.state.value.history?.size)
        assertEquals("INV-20261211-7F21A9C4B0", store.state.value.documents?.first()?.number)
        assertEquals(listOf("s1" to 3, null to null), store.state.value.documents?.map { it.serviceId to it.billingMonths })
        // Two movements arrive while the customer reads: the pages move by two.
        server.movements = listOf("m62", "m61") + server.movements
        while (store.state.value.hasMore) store.loadMore()
        val ids = store.state.value.history!!.map { it.id }
        assertEquals(ids.distinct(), ids)
        assertEquals("m1", ids.last())
        store.refresh()
        assertEquals("m62", store.state.value.history!!.first().id)
        assertEquals(62, store.state.value.history!!.size)
        assertFalse(store.state.value.hasMore)
    }

    @Test fun showsWhatThePhoneKnowsWithoutANetwork() = runTest {
        store.refresh()
        server.online = false
        val later = newStore()
        later.enter()
        assertEquals(25, later.state.value.history?.size)
        later.refresh()
        assertTrue(later.state.value.error!!.offline)
        assertEquals(2, later.state.value.documents?.size)
    }

    @Test fun anotherAccountSeesNothingOfThePreviousOne() = runTest {
        store.refresh()
        val document = store.state.value.documents!!.first()
        store.pdf(document)
        kmer.store.openAccount(TeamAccount("other", "Studio Mballa"))
        store.enter()
        assertNull(store.state.value.history)
        assertNull(store.savedPdf(document))
    }

    @Test fun preparesAPdfOncePerStatus() = runTest {
        val document = BillingDocument("d1", "invoice", "INV-1", status = "issued")
        assertContentEquals("%PDF-1.7".encodeToByteArray(), store.pdf(document))
        store.pdf(document)
        assertEquals(1, server.asked.size)
        store.pdf(document.copy(status = "paid"))
        assertEquals(2, server.asked.size)
        server.pdf = "<html>"
        assertEquals("unreadable_answer", runCatching { store.pdf(document.copy(id = "d2")) }.exceptionOrNull()?.message)
    }

    private companion object {
        const val DOCUMENTS = """{"documents":[
            {"id":"d1","kind":"invoice","number":"INV-20261211-7F21A9C4B0","product":"lxc","status":"paid","amount_usd_micros":4990000,"currency":"USD","description":"Automatic renewal for vps-douala-01","issued_at":"2026-12-11T06:00:00+00:00","serviceId":"s1","billingMonths":3},
            {"id":"d2","kind":"new_kind","number":"RCT-1","product":"later","status":"paid","amount_usd_micros":1,"currency":"USD","description":null,"issued_at":null}]}"""
    }
}
