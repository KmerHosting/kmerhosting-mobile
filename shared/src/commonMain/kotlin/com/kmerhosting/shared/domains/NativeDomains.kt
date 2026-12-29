package com.kmerhosting.shared.domains

import com.kmerhosting.shared.net.ApiError
import com.kmerhosting.shared.net.Backend
import com.kmerhosting.shared.net.Repeat
import com.kmerhosting.shared.net.body
import com.kmerhosting.shared.net.bool
import com.kmerhosting.shared.net.int
import com.kmerhosting.shared.net.list
import com.kmerhosting.shared.net.obj
import com.kmerhosting.shared.net.str
import com.kmerhosting.shared.net.words
import kotlinx.serialization.json.JsonObject

/**
 * Domains registered at KmerHosting. One row of this service holds every value of a name and type, and a
 * write replaces the whole list: the values to keep are always sent with the new one.
 */
internal class NativeDomains(private val backend: Backend, private val id: String, private val name: String) : DomainProvider {
    override val abilities = DnsAbilities(DnsType.entries - DnsType.ALIAS, wildcard = false, underscoreTarget = false)

    override suspend fun domain(): Domain = parseDomain(gateway("api", "GET", "", repeat = Repeat.Read).obj("domain") ?: throw ApiError("unreadable_answer"))

    private fun parseDomain(row: JsonObject) = Domain(
        row.str("domain_name") ?: name, row.str("status").orEmpty().lowercase(), row.str("registered_at"), row.str("expires_at"),
        row.bool("locked"), row.bool("privacy_enabled"), row.words("nameservers"), syncedAt = row.str("last_synced_at"),
    )

    override suspend fun sync(): Boolean {
        gateway("customer", "POST", "/sync")
        return true
    }

    override suspend fun zone(refresh: Boolean): Zone {
        val answer = gateway("dns", "GET", "/dns", query = if (refresh) mapOf("refresh" to "1") else null, repeat = Repeat.Read)
        val records = answer.list("records").flatMap(::parseRow)
        // The stored records are still good when the registrar does not answer; an empty list is not.
        if (records.isEmpty() && !answer.bool("synced")) throw ApiError(DomainErrors.ZONE_UNAVAILABLE)
        val dns = answer.obj("dns")
        return Zone(records, dns?.takeIf { it.bool("domainConfirmed") }?.bool("dnsManagedActive")).sorted()
    }

    private fun parseRow(row: JsonObject): List<DnsRecord> {
        val type = row.str("type").orEmpty().uppercase()
        if (type in SYSTEM || row.str("status") == "deleting") return emptyList()
        val host = relativeName(row.str("name").orEmpty(), name)
        val managed = row.bool("managed")
        return row.words("contents").map { content ->
            val mail = if (type == "MX") MAIL.matchEntire(content) else null
            DnsRecord(
                type, host, mail?.groupValues?.get(2) ?: content, row.int("ttl") ?: 3_600,
                if (type == "MX") mail?.groupValues?.get(1)?.toInt() ?: row.int("priority") ?: 0 else null, row.str("id"),
                locked = managed, email = managed,
            )
        }
    }

    override suspend fun apply(zone: Zone, change: DnsChange): Zone {
        val new = change.new
        // The row may have changed since the form opened: only the zone knows it.
        val old = change.old?.let { zone.records.firstOrNull(it::sameAs) ?: throw ApiError(DomainErrors.RECORD_GONE, status = 404) }
        if (new == null) return remove(zone, old ?: return zone)
        if (old == null) return add(zone, new)
        val siblings = zone.row(old)
        return when {
            // Same row: only this value changes, the others travel with it.
            old.name == new.name -> write(zone, old.row, new, siblings.map { if (it.sameAs(old)) new else it })
            siblings.size == 1 && zone.row(new).isEmpty() -> write(zone, old.row, new, listOf(new))
            else -> {
                val added = add(zone, new)
                try {
                    remove(added, old)
                } catch (error: ApiError) {
                    throw oldRecordLeft(error)
                }
            }
        }
    }

    private suspend fun add(zone: Zone, new: DnsRecord): Zone {
        val row = zone.row(new)
        return write(zone, row.firstOrNull()?.row, new, row.filterNot(new::sameAs) + new)
    }

    private suspend fun remove(zone: Zone, old: DnsRecord): Zone {
        val left = zone.row(old).filterNot(old::sameAs)
        if (left.isNotEmpty()) return write(zone, old.row, left.first(), left)
        gateway("dns", "DELETE", "/dns/${old.row}")
        return zone.copy(records = zone.records.filterNot { it.row == old.row })
    }

    /** Creates the row, or replaces it when [row] is known. [model] gives its name, type and TTL. */
    private suspend fun write(zone: Zone, row: String?, model: DnsRecord, values: List<DnsRecord>): Zone {
        val payload = body("type" to model.type, "name" to model.name, "contents" to values.map { it.content }.distinct(), "ttl" to model.ttl)
        val answer = if (row == null) gateway("dns", "POST", "/dns", payload) else gateway("dns", "PUT", "/dns/$row", payload)
        val saved = answer.obj("record")?.let(::parseRow).orEmpty().ifEmpty { values.map { it.copy(row = row) } }
        return zone.copy(records = zone.records.filterNot { row != null && it.row == row } + saved).sorted()
    }

    private fun Zone.row(record: DnsRecord) = records.filter { it.name == record.name && it.type == record.type }

    /** Every route of a domain, through the one door open to the app. */
    private suspend fun gateway(service: String, method: String, path: String, payload: JsonObject? = null, query: Map<String, String>? = null, repeat: Repeat = Repeat.Never): JsonObject =
        backend.call(
            "dashboard-product-gateway", "",
            body("product" to "domain", "service" to service, "path" to "/domains/$id$path", "method" to method, "payload" to payload, "query" to query),
            repeat, timeoutMillis = WRITE_TIMEOUT,
        )

    private companion object {
        val SYSTEM = setOf("SOA", "RRSIG", "DNSKEY", "NSEC", "NSEC3")
        val MAIL = Regex("(\\d{1,5})\\s+(.+)")
    }
}

/** The registrar answers in its own time; the server gives up before the phone does. */
internal const val WRITE_TIMEOUT = 40_000L
