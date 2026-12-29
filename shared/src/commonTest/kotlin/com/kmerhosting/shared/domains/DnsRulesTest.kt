package com.kmerhosting.shared.domains

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DnsRulesTest {
    private val strict = DnsAbilities(DnsType.entries - DnsType.ALIAS, wildcard = false, underscoreTarget = false)
    private val open = DnsAbilities(DnsType.entries, wildcard = true, underscoreTarget = true)

    private fun check(type: DnsType, host: String, value: String, priority: String = "10", abilities: DnsAbilities = strict, others: List<DnsRecord> = emptyList()) =
        DnsDraft(type, host, value, priority).check("agence.com", abilities, others)

    @Test
    fun namesAreRelativeToTheDomain() {
        assertEquals("www", relativeName("WWW.agence.com.", "agence.com"))
        assertEquals("@", relativeName("agence.com", "agence.com"))
        assertEquals("@", relativeName(" @ ", "agence.com"))
        assertEquals("mail.other.com", relativeName("mail.other.com", "agence.com"))
        assertEquals("notagence.com", relativeName("notagence.com", "agence.com"))
    }

    @Test
    fun addresses() {
        listOf("203.0.113.24", "0.0.0.0", "255.255.255.255").forEach { assertTrue(check(DnsType.A, "app", it).none, it) }
        listOf("203.0.113", "203.0.113.256", "203.0.113.024", "a.b.c.d", "2001:db8::1").forEach { assertEquals(DnsProblem.Ipv4, check(DnsType.A, "app", it).value, it) }
        listOf("2001:db8::1", "::", "::1", "2001:DB8:0:0:0:0:0:1", "fe80::").forEach { assertTrue(check(DnsType.AAAA, "app", it).none, it) }
        listOf("2001:db8", "1::2::3", ":1:2:3:4:5:6:7", "2001:db8::12345", "1:2:3:4:5:6:7:8:9", "1:2:3:4::5:6:7:8", "203.0.113.24").forEach { assertEquals(DnsProblem.Ipv6, check(DnsType.AAAA, "app", it).value, it) }
    }

    @Test
    fun hosts() {
        listOf("@", "app", "_dmarc", "a.b-c.d", "app.agence.com").forEach { assertNull(check(DnsType.A, it, "203.0.113.24").host, it) }
        listOf("-app", "app-", "a..b", "a b", "é", "_", "a".repeat(64)).forEach { assertEquals(DnsProblem.Host, check(DnsType.A, it, "203.0.113.24").host, it) }
        assertEquals(DnsProblem.Wildcard, check(DnsType.A, "*", "203.0.113.24").host)
        assertNull(check(DnsType.A, "*.shop", "203.0.113.24", abilities = open).host)
        assertEquals(DnsProblem.Host, check(DnsType.A, "shop.*", "203.0.113.24", abilities = open).host)
    }

    @Test
    fun targets() {
        assertTrue(check(DnsType.CNAME, "shop", "stores.example.net.").none)
        assertEquals(DnsProblem.CnameAtRoot, check(DnsType.CNAME, "@", "stores.example.net").host)
        assertEquals(DnsProblem.Target, check(DnsType.CNAME, "shop", "https://stores.example.net").value)
        assertEquals(DnsProblem.Target, check(DnsType.CNAME, "shop", "203.0.113.24").value)
        assertEquals(DnsProblem.UnderscoreTarget, check(DnsType.CNAME, "k1", "k1._domainkey.example.net").value)
        assertTrue(check(DnsType.CNAME, "k1", "k1._domainkey.example.net", abilities = open).none)
        assertEquals(DnsProblem.MailServer, check(DnsType.MX, "@", "10 mail.example.net").value)
        assertEquals(DnsProblem.Priority, check(DnsType.MX, "@", "mail.example.net", "70000").priority)
        assertEquals(DnsProblem.TextTooLong, check(DnsType.TXT, "@", "a".repeat(2_049)).value)
    }

    @Test
    fun aCnameIsAloneOnItsName() {
        val a = DnsRecord("A", "www", "203.0.113.60", 1800)
        val cname = DnsRecord("CNAME", "shop", "stores.example.net", 1800)
        assertEquals(DnsProblem.NameTaken, check(DnsType.CNAME, "www", "x.example.net", others = listOf(a, cname)).host)
        assertEquals(DnsProblem.NameTaken, check(DnsType.TXT, "shop", "hello", others = listOf(a, cname)).host)
        assertNull(check(DnsType.A, "www", "203.0.113.61", others = listOf(a, cname)).host)
    }

    @Test
    fun theFormGivesACleanRecord() {
        val record = DnsDraft(DnsType.MX, "agence.com.", " Mail.Example.NET. ", "5", 300).record("agence.com")
        assertEquals(DnsRecord("MX", "@", "mail.example.net", 300, 5), record)
        assertEquals("5 mail.example.net", record.content)
        assertEquals("@", DnsDraft(host = "app").withType(DnsType.ALIAS).host)
        assertEquals(listOf(60, 300, 900, 1800, 3600, 14_400), ttlChoices(14_400))
        assertTrue(DnsRecord("AAAA", "@", "2001:DB8::1", 60).sameAs(DnsRecord("AAAA", "@", "2001:db8:0:0:0:0:0:1", 300)))
    }

    @Test
    fun theEmailOfTheCustomerIsProtected() {
        val zone = Zone(
            listOf(
                DnsRecord("MX", "@", "mail.kmerhosting.com", 1800, 10),
                DnsRecord("TXT", "@", "v=spf1 mx a:mail.kmerhosting.com ~all", 1800),
                DnsRecord("TXT", "@", "google-site-verification=abc", 1800),
                DnsRecord("TXT", "dkim._domainkey", "v=DKIM1; k=rsa; p=abc", 1800),
                DnsRecord("MX", "news", "mx.example.net", 1800, 10),
            ),
        )
        assertEquals(listOf(true, true, false, true, false), zone.protectingEmail(true).records.map { it.readOnly })
        assertTrue(zone.protectingEmail(false).records.none { it.readOnly })
        // The email is elsewhere: nothing here belongs to us.
        assertFalse(Zone(zone.records.drop(1)).protectingEmail(true).records.any { it.readOnly })
    }
}
