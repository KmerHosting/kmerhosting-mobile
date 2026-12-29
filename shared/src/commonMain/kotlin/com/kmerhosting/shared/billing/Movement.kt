package com.kmerhosting.shared.billing

/**
 * What a movement of credit is, in a form the app can say in every language. The server describes movements in
 * English; the usual sentences are recognized here, and any other one is shown as it came.
 */
sealed interface Movement {
    data class Renewal(val name: String) : Movement
    data class Refund(val name: String) : Movement
    data object CreditAdded : Movement
    data class Other(val text: String) : Movement

    companion object {
        private val renewal = Regex("^Automatic (?:KVM VPS )?renewal for (.+)$")
        private val refund = Regex("^Refund(?: \\([^)]*guarantee\\))?: (.+)$")
        private val topUp = Regex("account credit top-up\\b", RegexOption.IGNORE_CASE)

        fun of(description: String, type: String = ""): Movement {
            val text = description.trim()
            fun name(match: MatchResult) = match.groupValues[1].substringAfterLast(" · ").trim()
            renewal.find(text)?.let { return Renewal(name(it)) }
            refund.find(text)?.let { return Refund(name(it)) }
            return when {
                topUp.containsMatchIn(text) || (text.isEmpty() && type == "manual_credit") -> CreditAdded
                text.isNotEmpty() -> Other(text)
                else -> Other(typeName(type))
            }
        }

        private fun typeName(type: String) = when (type) {
            "opening_balance" -> "Opening balance"
            "service_debit" -> "Purchase"
            "service_refund" -> "Refund"
            "reseller_hold" -> "Reserved"
            "reseller_hold_release" -> "Reservation released"
            else -> "Adjustment"
        }
    }
}
