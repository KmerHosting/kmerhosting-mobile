package com.kmerhosting.shared.domains

/** What the DNS service of a domain accepts. */
data class DnsAbilities(
    val types: List<DnsType>,
    /** "*" as a host. */
    val wildcard: Boolean,
    /** "_" in the target of a CNAME. */
    val underscoreTarget: Boolean,
)

/** Why a field cannot be sent. The screens turn it into a sentence. */
enum class DnsProblem { Host, Wildcard, CnameAtRoot, NameTaken, Ipv4, Ipv6, Target, UnderscoreTarget, MailServer, Priority, TextTooLong, Refused }

data class DnsProblems(val host: DnsProblem? = null, val value: DnsProblem? = null, val priority: DnsProblem? = null) {
    val none: Boolean get() = host == null && value == null && priority == null
}

/** The form, as typed. */
data class DnsDraft(
    val type: DnsType = DnsType.A,
    val host: String = "",
    val value: String = "",
    val priority: String = "10",
    val ttl: Int = DEFAULT_TTL,
) {
    val complete: Boolean get() = host.isNotBlank() && value.isNotBlank() && (type != DnsType.MX || priority.isNotBlank())

    /** An ALIAS exists for the domain itself only. */
    fun withType(type: DnsType) = copy(type = type, host = if (type == DnsType.ALIAS) "@" else host)

    fun record(domain: String): DnsRecord {
        val text = value.trim()
        return DnsRecord(
            type.name, relativeName(host, domain),
            when {
                type.pointsToHost -> text.lowercase().removeSuffix(".")
                type == DnsType.AAAA -> text.lowercase()
                else -> text
            },
            ttl, if (type == DnsType.MX) priority.trim().toIntOrNull() else null,
        )
    }

    /** Checks everything that can be checked without the server. [others]: the zone without the record being edited. */
    fun check(domain: String, abilities: DnsAbilities, others: List<DnsRecord>): DnsProblems {
        val name = relativeName(host, domain)
        val text = value.trim()
        return DnsProblems(
            host = when {
                "*" in name && !abilities.wildcard -> DnsProblem.Wildcard
                !hostIsValid(name, domain) -> DnsProblem.Host
                type == DnsType.CNAME && name == "@" -> DnsProblem.CnameAtRoot
                others.any { it.name == name && (type == DnsType.CNAME || it.kind == DnsType.CNAME) } -> DnsProblem.NameTaken
                else -> null
            },
            value = when (type) {
                DnsType.A -> DnsProblem.Ipv4.unless(ipv4IsValid(text))
                DnsType.AAAA -> DnsProblem.Ipv6.unless(ipv6Groups(text) != null)
                DnsType.CNAME -> if ("_" in text && !abilities.underscoreTarget) DnsProblem.UnderscoreTarget else DnsProblem.Target.unless(targetIsValid(text, underscore = true))
                DnsType.ALIAS -> DnsProblem.Target.unless(targetIsValid(text))
                DnsType.MX -> DnsProblem.MailServer.unless(targetIsValid(text))
                DnsType.TXT -> DnsProblem.TextTooLong.unless(text.length <= MAX_TEXT)
            },
            priority = DnsProblem.Priority.unless(type != DnsType.MX || (priority.trim().toIntOrNull() ?: -1) in 0..65_535),
        )
    }

    private fun DnsProblem.unless(valid: Boolean): DnsProblem? = takeUnless { valid }

    companion object {
        const val DEFAULT_TTL = 1_800
        const val MAX_TEXT = 2_048

        fun of(record: DnsRecord) = DnsDraft(record.kind ?: DnsType.A, record.name, record.value, (record.priority ?: 10).toString(), record.ttl)
    }
}

private val TTLS = listOf(60, 300, 900, 1_800, 3_600)

/** Durations proposed. A record that already has another one keeps it as a choice. */
fun ttlChoices(current: Int): List<Int> = (TTLS + current).distinct().sorted()

/** "www.example.com." and "www" are the same name in the zone of example.com. */
fun relativeName(host: String, domain: String): String {
    val name = host.trim().lowercase().removeSuffix(".")
    val root = domain.lowercase().removeSuffix(".")
    return if (name == root) "@" else name.removeSuffix(".$root").ifEmpty { "@" }
}

private val LABEL = Regex("[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?")

private fun hostIsValid(name: String, domain: String): Boolean {
    if (name == "@") return true
    if (name.length + 1 + domain.length > 253) return false
    return name.split('.').withIndex().all { (index, label) -> (index == 0 && label == "*") || (label.length <= 63 && LABEL.matches(label.removePrefix("_"))) }
}

private fun targetIsValid(target: String, underscore: Boolean = false): Boolean {
    val name = target.lowercase().removeSuffix(".")
    return name.length in 1..253 && '.' in name && !ipv4IsValid(name) &&
        name.split('.').all { label -> label.length <= 63 && LABEL.matches(if (underscore) label.removePrefix("_") else label) }
}

private val BYTE = Regex("0|[1-9][0-9]{0,2}")

internal fun ipv4IsValid(text: String): Boolean = text.split('.').let { parts -> parts.size == 4 && parts.all { BYTE.matches(it) && it.toInt() <= 255 } }

private val GROUP = Regex("[0-9a-f]{1,4}")

/** The eight groups of an IPv6 address, or null when it is not one. */
internal fun ipv6Groups(text: String): List<Int>? {
    fun groups(part: String): List<Int>? =
        if (part.isEmpty()) emptyList() else part.split(':').map { if (GROUP.matches(it)) it.toInt(16) else return null }

    val halves = text.trim().lowercase().split("::")
    val start = groups(halves[0]) ?: return null
    if (halves.size == 1) return start.takeIf { it.size == 8 }
    val end = groups(halves[1]) ?: return null
    if (halves.size > 2 || start.size + end.size > 7) return null
    return start + List(8 - start.size - end.size) { 0 } + end
}
