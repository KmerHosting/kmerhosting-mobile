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
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * Domains kept at a partner registrar. A record has no id: it is known by its content, so an edit saves
 * the new record, then removes the old one.
 */
internal class PartnerDomains(private val backend: Backend, recordId: String, private val name: String) : DomainProvider {
    override val abilities = DnsAbilities(DnsType.entries, wildcard = true, underscoreTarget = true)
    private val id = "domain-record:" + recordId.substringAfter(':')

    override suspend fun domain(): Domain {
        val row = call("/list", body(), Repeat.Read).list("domains").firstOrNull { it.str("id") == id } ?: throw ApiError(DomainErrors.NOT_CONNECTED, status = 409)
        return Domain(
            row.str("name") ?: name, (row.str("lifecycleStatus")?.lowercase()?.takeIf { it != "registered" } ?: row.str("status").orEmpty()).lowercase(),
            row.str("registeredAt"), row.str("expiresAt"), row.bool("locked"), row.str("privacyLevel")?.let { it == "high" },
            row.words("nameservers"), row.str("nameserverProvider")?.let { it == "basic" }, row.str("lastSyncedAt"),
        )
    }

    override suspend fun zone(refresh: Boolean): Zone {
        val records = mutableListOf<DnsRecord>()
        var read = 0
        do {
            val answer = call("/dns/list", body("domainId" to id, "take" to PAGE, "skip" to read), Repeat.Read)
            val page = answer.list("records")
            page.mapNotNullTo(records, ::parse)
            read += page.size
        } while (page.isNotEmpty() && read < (answer.int("total") ?: 0))
        return Zone(records).sorted()
    }

    private fun parse(row: JsonObject): DnsRecord? {
        val type = row.str("type")?.uppercase() ?: return null
        val value = VALUE[type]?.let(row::str)
            ?: row.filterKeys { it !in META }.values.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.joinToString(" ")
        val group = row.obj("group")?.str("type")?.lowercase()
        return DnsRecord(type, relativeName(row.str("name").orEmpty(), name), value, row.int("ttl") ?: 3_600, if (type == "MX") row.int("preference") ?: 0 else null, locked = group != null && group != "custom")
    }

    override suspend fun apply(zone: Zone, change: DnsChange): Zone {
        val (old, new) = change
        if (new != null) call("/dns/save", body("domainId" to id, "force" to false, "items" to listOf(item(new) + ("ttl" to new.ttl))))
        if (old != null && new?.sameAs(old) != true) {
            try {
                call("/dns/delete", body("domainId" to id, "items" to listOf(item(old))))
            } catch (error: ApiError) {
                throw if (new != null) oldRecordLeft(error) else error
            }
        }
        val kept = zone.records.filterNot { (old != null && it.sameAs(old)) || (new != null && it.sameAs(new)) }
        return zone.copy(records = kept + listOfNotNull(new)).sorted()
    }

    private fun item(record: DnsRecord): Map<String, Any?> = buildMap {
        put("type", record.type)
        put("name", record.name)
        put(VALUE.getValue(record.type), record.value)
        if (record.priority != null) put("preference", record.priority)
    }

    private suspend fun call(path: String, body: JsonObject, repeat: Repeat = Repeat.Never): JsonObject =
        backend.call("dashboard-spaceship-provider", "?path=" + path.replace("/", "%2F"), body, repeat, timeoutMillis = WRITE_TIMEOUT)

    private companion object {
        const val PAGE = 100
        val META = setOf("type", "name", "ttl", "group")

        /** Field that holds the value of each type. */
        val VALUE = mapOf("A" to "address", "AAAA" to "address", "CNAME" to "cname", "ALIAS" to "aliasName", "MX" to "exchange", "TXT" to "value", "NS" to "nameserver")
    }
}
