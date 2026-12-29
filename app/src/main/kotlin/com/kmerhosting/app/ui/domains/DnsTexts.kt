package com.kmerhosting.app.ui.domains

import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.i18n.tn
import com.kmerhosting.shared.domains.DnsProblem
import com.kmerhosting.shared.domains.DnsProblems
import com.kmerhosting.shared.domains.DnsType

/** Name of the value field, for each type. */
fun valueLabel(type: String): String = t(
    when (DnsType.of(type)) {
        DnsType.A -> "IPv4 address"
        DnsType.AAAA -> "IPv6 address"
        DnsType.CNAME, DnsType.ALIAS -> "Target"
        DnsType.MX -> "Mail server"
        DnsType.TXT, null -> "Value"
    },
)

internal fun DnsType.example(): String = when (this) {
    DnsType.A -> "203.0.113.24"
    DnsType.AAAA -> "2001:db8::24"
    DnsType.CNAME, DnsType.ALIAS -> "www.example.com"
    DnsType.MX -> "mail.example.com"
    DnsType.TXT -> "v=spf1 ~all"
}

internal fun DnsType.explained(): String = t(
    when (this) {
        DnsType.A -> "Points to an IPv4 address"
        DnsType.AAAA -> "Points to an IPv6 address"
        DnsType.CNAME -> "Points to another name"
        DnsType.ALIAS -> "Like CNAME, for the domain itself"
        DnsType.MX -> "Receives email"
        DnsType.TXT -> "Text, often for verification"
    },
)

/** What is expected, with an example. */
fun DnsProblem.sentence(): String = when (this) {
    DnsProblem.Host -> t("Use letters, numbers and hyphens, such as {0}.", "shop")
    DnsProblem.Wildcard -> t("Names with * are not available for this domain.")
    DnsProblem.CnameAtRoot -> t("A CNAME record cannot be used for the domain itself.")
    DnsProblem.NameTaken -> t("A CNAME record must be alone on its name.")
    DnsProblem.Ipv4 -> t("Enter a full IPv4 address, such as 203.0.113.24.")
    DnsProblem.Ipv6 -> t("Enter a full IPv6 address, such as {0}.", DnsType.AAAA.example())
    DnsProblem.Target -> t("Enter a full name, such as {0}.", DnsType.CNAME.example())
    DnsProblem.UnderscoreTarget -> t("Names with _ are not available for this domain.")
    DnsProblem.MailServer -> t("Enter a full name, such as {0}.", DnsType.MX.example())
    DnsProblem.Priority -> t("Enter a number from 0 to 65535.")
    DnsProblem.TextTooLong -> t("The text is too long.")
    DnsProblem.Refused -> t("The record was refused. Check the value and try again.")
}

/** The field a refusal of the server is about, or null when it is about none. */
internal fun fieldProblem(code: String): DnsProblems? = when (code) {
    "invalid_record_name" -> DnsProblems(host = DnsProblem.Host)
    "apex_cname_blocked" -> DnsProblems(host = DnsProblem.CnameAtRoot)
    "cname_conflict" -> DnsProblems(host = DnsProblem.NameTaken)
    "invalid_a_record" -> DnsProblems(value = DnsProblem.Ipv4)
    "invalid_aaaa_record" -> DnsProblems(value = DnsProblem.Ipv6)
    "invalid_cname" -> DnsProblems(value = DnsProblem.Target)
    "invalid_mx_record" -> DnsProblems(value = DnsProblem.MailServer)
    "invalid_mx_priority" -> DnsProblems(priority = DnsProblem.Priority)
    "invalid_txt_record", "dns_value_required", "invalid_dns_records", "provider_request_failed", "provider_error" -> DnsProblems(value = DnsProblem.Refused)
    else -> null
}

fun ttlLabel(seconds: Int): String =
    if (seconds >= 3_600 && seconds % 3_600 == 0) tn(seconds / 3_600, "1 hour", "{0} hours") else t("{0} min", minutes(seconds))

/** Resolvers keep the old answer for the whole TTL, so it is the time to announce. */
fun savedSentence(ttl: Int): String = when (val minutes = minutes(ttl)) {
    30 -> t("Record saved. It can take up to 30 minutes to apply everywhere.")
    else -> tn(minutes, "Record saved. It can take up to 1 minute to apply everywhere.", "Record saved. It can take up to {0} minutes to apply everywhere.")
}

private fun minutes(seconds: Int) = (seconds + 59) / 60
