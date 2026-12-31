package com.kmerhosting.shared.home

import com.kmerhosting.shared.account.LiveServer
import com.kmerhosting.shared.account.Renewal
import com.kmerhosting.shared.account.Service
import com.kmerhosting.shared.account.Summary
import com.kmerhosting.shared.store.AccountData
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

private fun millis(iso: String?) = iso?.let { Instant.parse(it).toEpochMilliseconds() }
private val NOW = millis("2026-12-29T09:24:00Z")!!

private fun service(id: String, category: String, status: String = "active", renews: String? = null, auto: Boolean = true, plan: String? = null, kept: String? = null) =
    Service("service:$id", "$category · $id", plan, status, category, renews?.let { "${it}T06:00:00+00:00" }, auto, dataKeptUntil = kept)

private fun renewal(service: Service, price: Double?, months: Int = 1) =
    Renewal(serviceId = service.uuid, plan = service.plan, status = service.status, renewsAt = service.renewsAt, autoRenew = service.autoRenew, renewalPriceUsd = price, billingMonths = months)

private fun data(credit: Long, services: List<Service>, renewals: List<Renewal> = emptyList(), live: List<LiveServer> = emptyList()) =
    AccountData(Summary(credit = Summary.Credit(credit), services = services), live, renewals)

class HomeTest {
    private val vps = service("vps", "LXC VPS", renews = "2027-01-11", plan = "Tiny 4G")
    private val site = service("site", "cPanel Shared Hosting", renews = "2027-03-02")
    private val shop = service("shop.cm", "Domain", renews = "2027-01-04", auto = false)
    private val mail = service("mail", "Email Hosting", renews = "2027-03-02")

    @Test
    fun oneDomainToWatch() {
        val home = homeOf(data(18_400_000, listOf(vps, site, shop, mail), listOf(renewal(vps, 5.99))), true, NOW, ::millis)
        assertEquals(4, home.services.size)
        assertEquals(1, home.toWatch)
        assertEquals("shop.cm", (home.alerts.single() as Alert.Expiring).service.title)
        // The domain ends on January 4, but nothing renews before January 11.
        assertEquals(millis("2027-01-11T06:00:00Z"), home.nextRenewal)
        assertEquals(18_400_000, home.creditMicros)
    }

    @Test
    fun theMostSeriousFirst() {
        val stopped = vps.copy(status = "suspended", dataKeptUntil = "2027-01-16T06:00:00Z")
        val late = mail.copy(status = "past_due")
        val services = listOf(shop, late, site.copy(renewsAt = "2027-01-20T06:00:00Z"), stopped)
        val home = homeOf(data(18_400_000, services, services.map { renewal(it, 9.75) }), true, NOW, ::millis)
        assertEquals(listOf(Alert.Suspended::class, Alert.PaymentDue::class, Alert.Credit::class, Alert.Expiring::class), home.alerts.map { it::class })
        assertEquals(millis("2027-01-16T06:00:00Z"), (home.alerts[0] as Alert.Suspended).keptUntil)
        val credit = home.alerts[2] as Alert.Credit
        assertEquals(2, credit.ahead.count)
        assertEquals(19_500_000, credit.ahead.costMicros)
        assertEquals(1_100_000, credit.ahead.shortfall(credit.creditMicros))
    }

    @Test
    fun aFreeVpsNobodyUsedIsStoppedAndItsDateIsSaid() {
        val unused = vps.copy(status = "suspended", suspensionSource = "inactivity", dataKeptUntil = "2027-01-16T06:00:00Z")
        val home = homeOf(data(0, listOf(unused), listOf(renewal(unused, 0.0))), true, NOW, ::millis)
        assertEquals("Stopped", home.services.single().state.word)
        assertEquals(millis("2027-01-16T06:00:00Z"), (home.alerts.single() as Alert.Suspended).keptUntil)
        // Unpaid: still suspended.
        val unpaid = unused.copy(suspensionSource = "billing")
        assertEquals("Suspended", homeOf(data(0, listOf(unpaid), emptyList()), true, NOW, ::millis).services.single().state.word)
    }

    @Test
    fun billingStaysPrivate() {
        val home = homeOf(data(0, listOf(vps), listOf(renewal(vps, 5.99))), false, NOW, ::millis)
        assertNull(home.creditMicros)
        assertNull(home.nextRenewal)
        assertTrue(home.alerts.isEmpty())
    }

    @Test
    fun renewalsThatCount() {
        val free = service("free", "LXC VPS", renews = "2027-01-05", plan = "Free VPS")
        val gone = vps.copy(id = "service:gone", status = "cancelled")
        val later = site.copy(renewsAt = "2027-02-10T06:00:00Z")
        val all = listOf(vps, free, gone, later, shop).map { renewal(it, 6.0) } + renewal(vps.copy(id = "service:unknown"), null)
        assertEquals(1, upcoming(all, NOW, ::millis).count)
        assertEquals(6_000_000, upcoming(all, NOW, ::millis).costMicros)
        // Enough credit to the last cent: nothing to say.
        assertTrue(homeOf(data(6_000_000, listOf(vps), listOf(renewal(vps, 6.0))), true, NOW, ::millis).alerts.isEmpty())
    }

    @Test
    fun endingServicesWarnInTime() {
        val monthly = vps.copy(autoRenew = false, renewsAt = "2027-01-03T06:00:00Z")
        val notYet = monthly.copy(id = "service:b", renewsAt = "2027-01-11T06:00:00Z")
        val yearly = site.copy(autoRenew = false, renewsAt = "2027-01-20T06:00:00Z")
        val free = monthly.copy(id = "service:c", plan = "Free VPS")
        val services = listOf(yearly, monthly, notYet, free)
        val home = homeOf(data(0, services, listOf(renewal(yearly, 30.0, 12), renewal(monthly, 6.0), renewal(notYet, 6.0), renewal(free, 0.0))), true, NOW, ::millis)
        assertEquals(listOf(monthly, yearly), home.alerts.map { (it as Alert.Expiring).service })
    }

    @Test
    fun endedServicesAreNotCounted() {
        val home = homeOf(data(0, listOf(vps, vps.copy(id = "service:x", status = "expired"), site.copy(status = "terminated"))), true, NOW, ::millis)
        assertEquals(1, home.services.size)
        assertEquals(0, home.toWatch)
    }
}
