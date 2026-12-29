package com.kmerhosting.shared.hosting

import com.kmerhosting.shared.account.Service
import com.kmerhosting.shared.auth.SessionManager
import com.kmerhosting.shared.net.ApiError
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

private const val MB = 1024.0 * 1024

class HostingTest {
    private fun api(phone: FakeProducts) = HostingApi(phone.kmer.backend, phone, phone)

    @Test
    fun usageReadsNumbersWordsAndMissingValues() = runTest {
        val phone = FakeProducts(answer = """{"account":{"diskUsedMb":9625.6,"diskLimitMb":"10240","bandwidthUsedMb":18432,"bandwidthLimitMb":"unlimited","emailsUsed":6,"emailsLimit":0,"databasesUsed":null,"databasesLimit":10}}""")
        val usage = api(phone).usage("s1")
        assertEquals(94, usage.disk.percent)
        assertEquals(Quota(18432 * MB, null), usage.bandwidth)
        assertEquals(Quota(6.0, null), usage.emails)
        assertNull(usage.databases.used)
        assertNull(usage.databases.part)
        assertEquals(usage, api(phone).savedUsage("s1"))
    }

    @Test
    fun usageWithoutAnyMeasureIsAFailure() = runTest {
        assertEquals("stats_unavailable", assertFailsWith<ApiError> { api(FakeProducts(answer = """{"account":{}}""")).usage("s1") }.code)
    }

    @Test
    fun warningsStartAtEightyAndNinety() {
        assertEquals(listOf(Level.Normal, Level.High, Level.High, Level.Full), listOf(79.9, 80.0, 89.9, 90.0).map { Quota(it, 100.0).level })
        assertEquals(99, Quota(99.9, 100.0).percent)
        assertEquals(100, Quota(120.0, 100.0).percent)
        assertEquals(Level.Normal, Quota(null, 100.0).level)
    }

    @Test
    fun panelAddressIsAskedOnceAndKeptNowhere() = runTest {
        val phone = FakeProducts(answer = """{"url":"https://panel.example.com/once","reactivated":false}""")
        assertEquals("https://panel.example.com/once", api(phone).openPanel("s1").url)
        assertEquals(1, phone.sent.size)
        assertTrue(phone.files.isEmpty())
        phone.answer = """{"url":"http://panel.example.com/once"}"""
        assertFailsWith<ApiError> { api(phone).openPanel("s1") }
        phone.status = 503
        phone.answer = ""
        assertTrue(assertFailsWith<ApiError> { api(phone).openPanel("s1") }.offline)
        assertEquals(3, phone.sent.size)
    }

    @Test
    fun passwordIsOnlyAskedForOnDemandAndKeptNowhere() = runTest {
        val phone = FakeProducts(answer = """{"username":"agencengu","panelUrl":"https://cpanel.example.com/","passwordAvailable":true}""")
        assertEquals(PanelSignIn("https://cpanel.example.com/", "agencengu", true), api(phone).signIn("s1"))
        assertFalse("reveal" in phone.sent.single().body!!)
        assertEquals("cpanel.example.com", api(phone).signIn("s1").shortUrl)
        phone.answer = """{"password":"secret"}"""
        assertEquals("secret", api(phone).password("s1"))
        assertTrue(phone.files.isEmpty())
    }

    @Test
    fun refusalOfAProductKeepsTheSession() = runTest {
        val phone = FakeProducts(401, """{"error":{"code":"product_request_failed","message":"Invalid password."}}""")
        assertFailsWith<ApiError> { api(phone).signIn("s1") }
        assertEquals(1, phone.sent.size)
        assertIs<SessionManager.State.SignedIn>(phone.kmer.sessions.state.value)
    }

    @Test
    fun recordsAreReadSavedAndKeptApartByAccount() = runTest {
        val phone = FakeProducts(answer = """{"services":[{"id":"s1","source_record_id":"m1","status":"suspended","plan_name":null,"renewal_price":"12.00","renews_at":"2026-12-20T00:00:00Z","auto_renew":true,"grace_ends_at":"2027-01-16T00:00:00Z","details":{"control_panel":"directadmin","storage_gb":"10"},"unknown":1},{"no":"id"}],"legacyDomains":[]}""")
        val records = ServiceRecords(phone.kmer.backend, phone)
        val record = records.load().single()
        assertEquals("m1", record.productId)
        assertEquals("directadmin", record.details?.controlPanel)
        assertEquals(listOf(record), records.saved())
        phone.kmer.backend.memberAccount = "someone"
        assertTrue(records.saved().isEmpty())
    }

    @Test
    fun recordWinsOverTheListAndDecidesWhatThePageOffers() {
        val service = Service("service:s1", "cPanel Shared Hosting · example.com", "Business", "active", "cPanel Shared Hosting", "2027-03-02T00:00:00Z", true)
        val listed = ServiceDetails(service)
        assertEquals("example.com", listed.name)
        assertEquals(ControlPanel.CPanel, listed.panel)
        assertTrue(listed.panelOpens)

        fun with(status: String, plan: String? = null) = ServiceDetails(service, ServiceRecord("s1", status = status, plan = plan))
        assertEquals(listOf(Phase.Preparing, Phase.Suspended, Phase.Ended, Phase.Ended, Phase.Running), listOf("pending", "suspended", "cancelled", "expired", "past_due").map { with(it).phase })
        assertFalse(with("suspended").panelOpens)
        assertTrue(with("suspended", "Free Hosting").panelOpens)
        assertFalse(with("past_due").panelOpens)
    }

    @Test
    fun causeAndDatesComeFromTheRecordThenFromTheList() {
        val service = Service("service:s1", "example.com", status = "suspended", category = "cPanel Shared Hosting", dataKeptUntil = "2027-01-16", suspensionSource = "billing", cancelAt = "2027-03-02")
        val listed = ServiceDetails(service, ServiceRecord("s1", status = "suspended"))
        assertEquals(Triple("2027-01-16", true, "2027-03-02"), Triple(listed.keptUntil, listed.unpaid, listed.cancelAt))
        val record = ServiceDetails(service, ServiceRecord("s1", status = "suspended", graceEndsAt = "2027-01-20", suspensionSource = "admin", cancelAt = "2027-02-01"))
        assertEquals(Triple("2027-01-20", false, "2027-02-01"), Triple(record.keptUntil, record.unpaid, record.cancelAt))
        assertNull(ServiceDetails(service.copy(suspensionSource = null)).unpaid)
    }
}
