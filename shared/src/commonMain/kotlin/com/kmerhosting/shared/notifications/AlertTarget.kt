package com.kmerhosting.shared.notifications

import com.kmerhosting.shared.Config

/** Screen of the app behind a notification. Never a web page, never a page that sells. */
sealed interface AlertTarget {
    data class Ticket(val id: String) : AlertTarget
    data object Tickets : AlertTarget
    data object Billing : AlertTarget
    data object Renewals : AlertTarget
    data object Documents : AlertTarget

    /** [filter]: "vps", "hosting", "domains", "email", or null for all. */
    data class Services(val filter: String? = null) : AlertTarget
    data object Notifications : AlertTarget

    /** Address used by the notifications of the phone: "kmerhosting://open/ticket/<id>". */
    val link: String get() = PREFIX + when (this) {
        is Ticket -> "ticket/$id"
        Tickets -> "tickets"
        Billing -> "billing"
        Renewals -> "renewals"
        Documents -> "documents"
        is Services -> if (filter == null) "services" else "services/$filter"
        Notifications -> "notifications"
    }

    companion object {
        private const val PREFIX = "kmerhosting://open/"
        private val uuid = Regex("[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}")
        private val filters = setOf("vps", "hosting", "domains", "email")

        /** Reads back [link]. Null for anything else: other apps can also open an address in this one. */
        fun ofLink(link: String): AlertTarget? {
            if (!link.startsWith(PREFIX)) return null
            val parts = link.removePrefix(PREFIX).trimEnd('/').split('/')
            val detail = parts.getOrNull(1)
            return when (parts[0]) {
                "ticket" -> detail?.takeIf(uuid::matches)?.let(::Ticket)
                "tickets" -> Tickets
                "billing" -> Billing
                "renewals" -> Renewals
                "documents" -> Documents
                "services" -> Services(detail?.takeIf { it in filters })
                "notifications" -> Notifications
                else -> null
            }
        }

        /** The server writes the address of a dashboard page; some events have none. */
        fun of(event: Event): AlertTarget? {
            val url = event.actionUrl.orEmpty().trim().removePrefix(Config.DASH_URL)
            if ("://" in url || url.startsWith("//")) return null
            val query = url.substringAfter('?', "").substringBefore('#').split('&').associate { it.substringBefore('=') to it.substringAfter('=', "") }
            val path = url.substringBefore('?').substringBefore('#').trim('/')
            return when (query["view"]) {
                "support-requests" -> query["ticket"]?.takeIf(uuid::matches)?.let(::Ticket) ?: Tickets
                "credit" -> Billing
                "renewals" -> Renewals
                "billing-documents" -> Documents
                "services" -> Services(filterOf(event.product))
                null -> when (path) {
                    "" -> ofProduct(event.product)
                    "dashboard/billing", "dash/billing" -> Billing
                    "services" -> Services(filterOf(event.product))
                    "shared-hosting" -> Services("hosting")
                    "email-hosting" -> Services("email")
                    "domains", "dashboard/domains" -> Services("domains")
                    else -> null
                }
                else -> null
            }
        }

        private fun ofProduct(product: String): AlertTarget? = if (product == "billing") Billing else filterOf(product)?.let(::Services)

        private fun filterOf(product: String): String? = when (product) {
            "lxc", "kvm" -> "vps"
            "hosting" -> "hosting"
            "domain" -> "domains"
            "emails" -> "email"
            else -> null
        }
    }
}
