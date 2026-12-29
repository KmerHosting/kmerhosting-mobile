package com.kmerhosting.shared.services

import com.kmerhosting.shared.account.LiveServer
import com.kmerhosting.shared.account.Renewal
import com.kmerhosting.shared.account.Service
import com.kmerhosting.shared.account.StatusGroup
import com.kmerhosting.shared.account.Summary
import com.kmerhosting.shared.store.AccountData
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

private fun millis(iso: String?) = iso?.let { Instant.parse(it).toEpochMilliseconds() }
private val NOW = millis("2026-12-29T09:24:00Z")!!

class ServiceFilterTest {
    private fun service(id: String, name: String, category: String, renews: String? = null, auto: Boolean = true, status: String = "active", plan: String? = null) =
        Service("service:$id", name, plan, status, category, renews?.let { "${it}T06:00:00.123456+00:00" }, auto)

    private val data = AccountData(
        Summary(
            services = listOf(
                service("1", "LXC VPS · vps-douala-01", "LXC VPS", "2027-01-11"),
                service("2", "LXC VPS · api-staging", "LXC VPS", "2027-01-20"),
                service("3", "agence-nguemo.com", "cPanel Shared Hosting", "2027-03-02"),
                service("4", "boutique-nguemo.cm", "Domain", "2027-01-04", auto = false),
                service("5", "agence-nguemo.com", "Email Hosting", "2027-03-02"),
                service("6", "old-agence", "DirectAdmin Reseller Hosting", "2026-05-01", status = "cancelled"),
            ),
        ),
        live = listOf(LiveServer("service:1", status = "running"), LiveServer("service:2", status = "stopped")),
    )
    private val lines = serviceLines(data, NOW, ::millis)
    private fun ids(filter: ServiceFilter) = lines.select(filter).map { it.service.uuid }

    @Test
    fun nextDateFirstAndEndedHidden() = assertEquals(listOf("4", "1", "2", "3", "5"), ids(ServiceFilter()))

    @Test
    fun typesAndStates() {
        assertEquals(listOf("4"), ids(ServiceFilter(ServiceType.Domains)))
        assertEquals(listOf("2"), ids(ServiceFilter(groups = setOf(StatusGroup.Stopped))))
        assertEquals(listOf("6"), ids(ServiceFilter(groups = setOf(StatusGroup.Ended))))
        assertEquals(ServiceType.Domains, ServiceType.of("domains"))
        assertEquals(ServiceType.All, ServiceType.of("unknown"))
    }

    @Test
    fun searchFindsEndedServicesToo() {
        assertEquals(listOf("3", "5", "6"), ids(ServiceFilter(query = " AGENCE ")))
        assertEquals(listOf("3", "5"), ids(ServiceFilter(query = "agence", groups = setOf(StatusGroup.Active))))
        assertTrue(ids(ServiceFilter(query = "ndokoti")).isEmpty())
    }

    @Test
    fun otherOrders() {
        assertEquals(listOf("3", "5", "2", "4", "1"), ids(ServiceFilter(sort = ServiceSort.Name)))
        assertEquals(listOf("2", "1", "3", "4", "5"), ids(ServiceFilter(sort = ServiceSort.Type)))
    }

    @Test
    fun datesOnlyWhenTheyMeanSomething() {
        assertTrue(lines[3].expires)
        assertFalse(lines[0].expires)
        assertNull(lines[5].date)
        // The renewals know that a free server does not renew.
        val free = service("7", "LXC VPS · demo", "LXC VPS", "2027-01-08", plan = "Free VPS")
        val late = service("8", "LXC VPS · late", "LXC VPS", "2027-01-08", status = "past_due")
        val off = service("9", "LXC VPS · off", "LXC VPS", "2027-01-08")
        val more = serviceLines(AccountData(Summary(services = listOf(free, late, off)), renewals = listOf(Renewal(serviceId = "9", autoRenew = false, renewalPriceUsd = 6.0))), NOW, ::millis)
        assertNull(more[0].date)
        assertNull(more[1].date)
        assertTrue(more[2].expires)
    }
}
