package com.kmerhosting.shared.notifications

import com.kmerhosting.shared.account.Service
import com.kmerhosting.shared.account.Tone
import com.kmerhosting.shared.format.Translator
import com.kmerhosting.shared.net.body
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

class EventWordsTest {
    private val domain = Service("service:$SERVICE", "boutique-nguemo.cm", category = "Domain")
    private val server = Service("service:$SERVICE", "LXC VPS · vps-douala-01", category = "LXC VPS")
    private fun words(service: Service = domain) = EventWords(Translator("en"), PlainFormats, listOf(service))

    private fun reminder(auto: Boolean, days: Int = 6, message: String = "") = Event(
        "central:1", "domain", "Renewal due in 6 days", message, type = "service_renewal_reminder", actionUrl = "/?view=renewals",
        metadata = body("serviceId" to SERVICE, "renewsAt" to "2027-01-04T06:00:00+00:00", "daysRemaining" to days, "noticeKind" to "due", "autoRenew" to auto),
    )

    @Test
    fun remindersAreWrittenByTheApp() {
        assertEquals(Words("Domain renewal due in 6 days", "boutique-nguemo.cm expires on 2027-01-04. Automatic renewal is off."), words().list(reminder(false)))
        assertEquals(Words("boutique-nguemo.cm expires in 6 days", "Automatic renewal is off."), words().phone(reminder(false)))
        assertEquals("vps-douala-01 expires in 1 day", words(server).phone(reminder(false, 1)).title)
        assertEquals(Tone.Warn, reminder(false).tone)
    }

    @Test
    fun nothingInvitesToAddCredit() {
        val short = words().list(reminder(true, message = "x (Domain) is due on Jan 04, 2027 for $11.50. Your account credit is short by $3.10. Add credit so it can renew."))
        assertEquals(Words("Not enough credit for upcoming renewals", "boutique-nguemo.cm, renews 2027-01-04"), short)
        val unknown = words().list(Event("central:2", "billing", "Automatic renewal needs more credit", "Your balance is $2.00. Add $5.00 of credit now. Top up at https://example.com. Contact support.", severity = "warning"))
        assertEquals(Words("Your balance is $2.00. Contact support.", ""), unknown)
        listOf("add", "top up", "http").forEach { assertFalse(it in "${unknown.title} ${unknown.text}".lowercase()) }
        assertEquals(Words("Refund", "$4.00 was added to your account credit."), words().list(Event("central:3", title = "Refund", message = "$4.00 was added to your account credit.")))
    }

    @Test
    fun repliesRenewalsAndCredit() {
        val reply = Event("central:4", "dashboard", "New reply on KH-7F21A9C4", "Restore my site", type = "support_reply", actionUrl = "/?view=support-requests&ticket=$TICKET")
        assertEquals(Words("New reply on KH-7F21A9C4", "Restore my site"), words().list(reply))
        assertEquals(Words("New reply from support", "Restore my site"), words().phone(reply))
        val renewed = Event("central:5", "lxc", "Service renewed", type = "service_renewal_succeeded", metadata = body("serviceId" to SERVICE, "chargeMicros" to 4_990_000))
        assertEquals(Words("vps-douala-01 renewed", "$4.99 from your account credit"), words(server).list(renewed))
        val credit = Event("central:6", "billing", "$20.00 top-up completed", type = "camerpay_topup_completed")
        assertEquals(Words("Account credit added", "$20.00"), words().list(credit))
    }

    @Test
    fun aNewSignInSaysWhere() {
        fun event(vararg details: Pair<String, Any?>) = Event("central:9", "dashboard", "New sign-in", "Someone signed in.", type = "new_sign_in", metadata = body(*details))
        val full = event("browser" to "Chrome", "device" to "Windows", "ip" to "2c0f:2a80:10:5a00::1")
        assertEquals(Words("New sign-in", "Chrome on Windows, 2c0f:2a80:10…"), words().list(full))
        assertEquals(Words("New sign-in to your account", "Chrome on Windows, 2c0f:2a80:10…. Was it you?"), words().phone(full))
        assertEquals("KmerHosting on Pixel 8", words().phone(event("browser" to "KmerHosting", "device" to "Pixel 8")).text)
        assertEquals("Someone signed in.", words().list(event("ip" to "41.202.0.1")).text)
        assertEquals("Someone signed in.", words().list(event().copy(metadata = null)).text)
        assertEquals(AlertCategory.Security, AlertCategory.of(full))
    }

    @Test
    fun aFreeVpsNobodyUsedIsStopped() {
        fun event(reason: String) = Event("central:10", "lxc", "x", "x", type = "service_suspended", metadata = body("serviceId" to SERVICE, "reason" to reason))
        assertEquals("vps-douala-01 is stopped", words(server).list(event("inactivity")).title)
        assertEquals("vps-douala-01 is suspended", words(server).list(event("billing")).title)
    }

    @Test
    fun unknownServiceKeepsTheServersWords() {
        val event = Event("central:7", "hosting", "Service suspended", "old-site is now suspended.", type = "service_suspended", metadata = body("serviceId" to TICKET))
        assertEquals(Words("Service suspended", "old-site is now suspended."), words().list(event))
    }

    @Test
    fun categoriesAndFilters() {
        fun event(type: String? = null, product: String = "dashboard", severity: String = "info", url: String? = null, kind: String? = null) =
            Event("central:8", product, type = type, severity = severity, actionUrl = url, metadata = body("serviceType" to kind))
        assertEquals(AlertCategory.Expirations, AlertCategory.of(event("service_renewal_failed")))
        assertEquals(AlertCategory.Suspensions, AlertCategory.of(event("service_suspended")))
        assertEquals(AlertCategory.Security, AlertCategory.of(event("service_password_changed")))
        assertEquals(AlertCategory.Orders, AlertCategory.of(event("hosting_order_paid", "hosting")))
        assertEquals(AlertCategory.Orders, AlertCategory.of(event("something_new", "billing")))
        assertEquals(AlertCategory.Expirations, AlertCategory.of(event("something_new", severity = "warning")))
        assertNull(AlertCategory.of(event("something_new")))
        assertEquals(EventArea.Vps, EventArea.of(event("service_renewal_issue", "hosting", kind = "kvm_vps"), emptyList()))
        assertEquals(listOf(EventFilter.All, EventFilter.Unread, EventFilter.Billing), EventFilter.entries.filter { it.accepts(event("spending_cashback"), emptyList()) })
        assertEquals(listOf(EventFilter.All, EventFilter.Unread, EventFilter.Domains), EventFilter.entries.filter { it.accepts(event(product = "domain"), emptyList()) })
    }

    @Test
    fun targets() {
        fun of(url: String?, product: String = "dashboard") = AlertTarget.of(Event("central:9", product, actionUrl = url))
        assertEquals(AlertTarget.Ticket(TICKET), of("/?view=support-requests&ticket=$TICKET"))
        assertEquals(AlertTarget.Tickets, of("/?view=support-requests&ticket=../x"))
        assertEquals(AlertTarget.Billing, of("https://dash.kmerhosting.com/?view=credit"))
        assertEquals(AlertTarget.Billing, of("/dashboard/billing/"))
        assertEquals(AlertTarget.Renewals, of("/?view=renewals"))
        assertEquals(AlertTarget.Documents, of("/?view=billing-documents"))
        assertEquals(AlertTarget.Services("vps"), of("/services", "kvm"))
        assertEquals(AlertTarget.Services("hosting"), of("/shared-hosting/"))
        assertEquals(AlertTarget.Services("domains"), of(null, "domain"))
        assertNull(of("/"))
        assertNull(of("/?view=pricing"))
        assertNull(of("https://example.com/?view=credit", "billing"))
        listOf(AlertTarget.Ticket(TICKET), AlertTarget.Services("email"), AlertTarget.Services(), AlertTarget.Notifications).forEach { assertEquals(it, AlertTarget.ofLink(it.link)) }
        assertNull(AlertTarget.ofLink("kmerhosting://open/ticket/1%2F2"))
        assertNull(AlertTarget.ofLink("https://open/billing"))
    }
}
