package com.kmerhosting.shared.billing

import com.kmerhosting.shared.account.Renewal
import com.kmerhosting.shared.account.ServiceState
import com.kmerhosting.shared.format.usdToMicros

/** A service that reaches its date within thirty days. [charged]: it renews by itself, from the account credit. */
data class DueService(val renewal: Renewal, val at: Long, val charged: Boolean, /** Null when the price is not known yet. */ val priceMicros: Long?)

/** The next thirty days: what is taken from the credit, and what simply ends. */
class RenewalPlan(val due: List<DueService>, /** Last day of the period. */ val until: Long) {
    val charged: List<DueService> = due.filter { it.charged }
    val totalMicros: Long = charged.sumOf { it.priceMicros ?: 0 }

    fun exceeds(creditMicros: Long): Boolean = totalMicros > creditMicros

    companion object {
        private const val DAYS = 30
        private val ended = Regex("cancel|terminat|delet|expired|closed", RegexOption.IGNORE_CASE)
        private val free = Regex("\\bfree\\b", RegexOption.IGNORE_CASE)

        fun of(renewals: List<Renewal>, now: Long, millis: (String?) -> Long?): RenewalPlan {
            val until = now + DAYS * ServiceState.DAY
            val due = renewals.mapNotNull { renewal ->
                val at = millis(renewal.renewsAt) ?: return@mapNotNull null
                val price = renewal.renewalPriceUsd?.let(::usdToMicros)
                // A free service has no renewal to announce, and an ended one keeps its old date.
                if (at !in now..until || price == 0L || ended.containsMatchIn(renewal.status) || free.containsMatchIn(renewal.plan.orEmpty())) null
                else DueService(renewal, at, renewal.autoRenew, price)
            }
            return RenewalPlan(due.sortedBy { it.at }, until)
        }
    }
}
