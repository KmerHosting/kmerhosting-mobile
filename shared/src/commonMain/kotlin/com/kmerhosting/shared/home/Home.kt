package com.kmerhosting.shared.home

import com.kmerhosting.shared.account.Renewal
import com.kmerhosting.shared.account.Service
import com.kmerhosting.shared.account.ServiceState
import com.kmerhosting.shared.account.Tone
import com.kmerhosting.shared.format.usdToMicros
import com.kmerhosting.shared.services.ServiceLine
import com.kmerhosting.shared.services.isFree
import com.kmerhosting.shared.services.serviceLines
import com.kmerhosting.shared.store.AccountData

/** Something the customer should do. The most serious comes first. */
sealed interface Alert {
    /** [keptUntil]: day the data is deleted, when it is known. */
    data class Suspended(val service: Service, val keptUntil: Long?) : Alert
    data class PaymentDue(val service: Service) : Alert
    data class Expired(val service: Service) : Alert
    data class Credit(val ahead: Upcoming, val creditMicros: Long) : Alert
    data class Expiring(val service: Service, val at: Long) : Alert
}

/** What the renewals of the next 30 days take from the credit. */
data class Upcoming(val count: Int, val until: Long, val costMicros: Long) {
    /** Missing credit, rounded up to the cent. */
    fun shortfall(creditMicros: Long): Long {
        val missing = (costMicros - creditMicros).coerceAtLeast(0)
        return (missing + CENT - 1) / CENT * CENT
    }

    private companion object {
        const val CENT = 10_000L
    }
}

data class Home(
    /** Services that have not ended, in the order of the server. */
    val services: List<ServiceLine>,
    val alerts: List<Alert>,
    /** Null when the person may not see the billing. */
    val creditMicros: Long?,
    val nextRenewal: Long?,
) {
    /** "4 services, 1 to watch": never more than there are services. */
    val toWatch: Int get() = minOf(alerts.size, services.size)
}

private const val SOON = 7 * ServiceState.DAY
private const val MONTH = 30 * ServiceState.DAY
private val over = Regex("cancel|terminat|delet|expired|closed", RegexOption.IGNORE_CASE)

/** Renewals to come within 30 days that take money from the credit. */
fun upcoming(renewals: List<Renewal>, now: Long, millis: (String?) -> Long?): Upcoming {
    val until = now + MONTH
    val due = renewals.filter { renewal ->
        val at = millis(renewal.renewsAt)
        at != null && at in now..until && renewal.autoRenew && !over.containsMatchIn(renewal.status) &&
            (renewal.renewalPriceUsd ?: 0.0) > 0 && renewal.plan?.startsWith("Free", ignoreCase = true) != true
    }
    return Upcoming(due.size, until, due.sumOf { usdToMicros(it.renewalPriceUsd ?: 0.0) })
}

/** The home page, from what the server said. [billing]: the person may see the credit. */
fun homeOf(data: AccountData, billing: Boolean, now: Long, millis: (String?) -> Long?): Home {
    val services = serviceLines(data, now, millis).filterNot { it.ended }
    val credit = data.summary.credit.balanceMicros
    val ahead = upcoming(data.renewals, now, millis)
    val alerts = buildList {
        services.filter { it.state.word == "Suspended" || it.service.unused }.mapTo(this) { Alert.Suspended(it.service, millis(it.service.dataKeptUntil)) }
        services.mapNotNullTo(this) {
            when (it.state.word) {
                "Payment due" -> Alert.PaymentDue(it.service)
                "Expired" -> Alert.Expired(it.service)
                else -> null
            }
        }
        if (billing && ahead.costMicros > credit) add(Alert.Credit(ahead, credit))
        services.filter { expiring(data, it, now) }.sortedBy { it.date }.mapTo(this) { Alert.Expiring(it.service, it.date!!) }
    }
    val next = services.filter { it.service.autoRenew && it.service.cancelAt == null && !data.isFree(it.service) }.mapNotNull { millis(it.service.renewsAt) }.filter { it >= now }.minOrNull()
    return Home(services, alerts, credit.takeIf { billing }, next.takeIf { billing })
}

/** Automatic renewal is off and the end is near: 30 days, or 7 for a service paid by the month. */
private fun expiring(data: AccountData, line: ServiceLine, now: Long): Boolean {
    val date = line.date ?: return false
    if (!line.expires || line.state.tone == Tone.Error) return false
    val long = line.service.kind == Service.Kind.Domain || (data.renewalOf(line.service)?.billingMonths ?: 1) >= 3
    return date - now <= if (long) MONTH else SOON
}
