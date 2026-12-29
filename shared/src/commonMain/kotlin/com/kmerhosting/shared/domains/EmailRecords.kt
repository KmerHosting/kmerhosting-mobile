package com.kmerhosting.shared.domains

private const val HOME = "kmerhosting.com"

/**
 * Locks the records that carry the customer's KmerHosting email: the mail server, the sender policy and
 * the signature. [hasEmail]: an email service of the account runs on this domain; without it the records
 * are the customer's to remove. When the server marks these records itself, only its marks count.
 */
fun Zone.protectingEmail(hasEmail: Boolean): Zone {
    if (!hasEmail || records.any { it.email } || records.none { it.isOurMailServer }) return this
    return copy(records = records.map { if (it.isOurMailServer || it.isOurSenderPolicy || it.isOurSignature) it.copy(locked = true, email = true) else it })
}

private fun String.isOurs(): Boolean = lowercase().removeSuffix(".").let { it == HOME || it.endsWith(".$HOME") }

private val DnsRecord.isOurMailServer get() = kind == DnsType.MX && name == "@" && value.isOurs()

private val DnsRecord.isOurSenderPolicy: Boolean
    get() = kind == DnsType.TXT && name == "@" && value.removeSurrounding("\"").lowercase().let { text ->
        text.startsWith("v=spf1") && text.split(' ').any { it.substringAfter(':', "").isOurs() || it.substringAfter('=', "").isOurs() }
    }

private val DnsRecord.isOurSignature get() = name == "dkim._domainkey" && (kind == DnsType.TXT || (kind == DnsType.CNAME && value.isOurs()))
