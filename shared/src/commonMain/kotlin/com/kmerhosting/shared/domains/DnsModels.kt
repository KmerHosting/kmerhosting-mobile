package com.kmerhosting.shared.domains

import kotlinx.serialization.Serializable

/** Types the form can write, in the order they are proposed. Any other type is shown and never changed. */
enum class DnsType {
    A, AAAA, CNAME, ALIAS, MX, TXT;

    /** The value is a host name: letter case and a final dot do not count. */
    val pointsToHost: Boolean get() = this == CNAME || this == ALIAS || this == MX

    companion object {
        fun of(type: String): DnsType? = entries.firstOrNull { it.name == type.uppercase() }
    }
}

/** One line of the zone: one type, one name, one value. */
@Serializable
data class DnsRecord(
    val type: String,
    /** Relative to the domain; "@" is the domain itself. */
    val name: String,
    /** Without the priority of a mail server. */
    val value: String,
    val ttl: Int,
    val priority: Int? = null,
    /** Row of the server that holds this value, when several values share one row. */
    val row: String? = null,
    /** Kept by KmerHosting: read only. */
    val locked: Boolean = false,
    /** Kept because the customer's email service needs it. */
    val email: Boolean = false,
) {
    val kind: DnsType? get() = DnsType.of(type)
    val readOnly: Boolean get() = locked || kind == null

    /** "10 mail.example.com" for a mail server, the value itself otherwise. */
    val content: String get() = if (priority != null) "$priority $value" else value

    /** Same record, whatever its TTL. */
    fun sameAs(other: DnsRecord): Boolean =
        type == other.type && name == other.name && priority == other.priority && comparable == other.comparable

    private val comparable: String
        get() = when {
            kind == DnsType.AAAA -> ipv6Groups(value)?.joinToString(":") ?: value.lowercase()
            kind?.pointsToHost == true -> value.lowercase().removeSuffix(".")
            kind == DnsType.TXT -> value.removeSurrounding("\"")
            else -> value
        }
}

/** The records of a domain, as last read. */
@Serializable
data class Zone(
    val records: List<DnsRecord>,
    /** The domain uses the KmerHosting nameservers. Null when the answer does not say it. */
    val managed: Boolean? = null,
    val readAt: Long = 0,
) {
    /** The domain itself first, then by name and type. */
    fun sorted(): Zone = copy(records = records.sortedWith(compareBy({ it.name != "@" }, { it.name }, { it.type }, { it.priority ?: 0 })))

    operator fun contains(record: DnsRecord): Boolean = records.any(record::sameAs)
}

/** A line to add ([old] null), to replace, or to remove ([new] null). */
data class DnsChange(val old: DnsRecord?, val new: DnsRecord?) {
    /** The zone already shows the result. */
    fun doneIn(zone: Zone): Boolean {
        val added = new == null || zone.records.any { it.sameAs(new) && it.ttl == new.ttl }
        val removed = old == null || (new != null && new.sameAs(old)) || old !in zone
        return added && removed
    }
}
