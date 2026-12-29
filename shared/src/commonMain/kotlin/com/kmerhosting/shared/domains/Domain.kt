package com.kmerhosting.shared.domains

import com.kmerhosting.shared.account.Service
import com.kmerhosting.shared.account.ServiceState
import com.kmerhosting.shared.net.str
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/** A domain name, whatever the registrar behind it. Null values are unknown and not shown. */
@Serializable
data class Domain(
    val name: String,
    val status: String = "",
    val registeredAt: String? = null,
    val expiresAt: String? = null,
    val transferLock: Boolean? = null,
    val privacy: Boolean? = null,
    val nameservers: List<String> = emptyList(),
    /** The domain uses the KmerHosting nameservers. */
    val managed: Boolean? = null,
    val syncedAt: String? = null,
)

/** Which service answers for a domain, and under which id. */
@Serializable
data class DomainLink(val source: Source, val recordId: String = "") {
    /** [None]: the registrar is not connected, only the dates are known. */
    enum class Source { Native, Partner, None }

    companion object {
        /** From a line of the central inventory. */
        fun of(row: JsonObject, service: Service): DomainLink {
            val id = row.str("source_record_id")
            return when (row.str("source_system")) {
                "domain-store" -> if (id != null) DomainLink(Source.Native, id) else NONE
                "domain" -> if (id != null && !(service.billingHold && service.managementMode == "support_managed")) DomainLink(Source.Partner, id) else NONE
                else -> NONE
            }
        }

        private val NONE = DomainLink(Source.None)
    }
}

private val over = setOf("expired", "grace", "grace1", "grace2", "redemption", "pendingdelete")

/** A transfer from another registrar is running. */
fun transferring(service: Service, domain: Domain?): Boolean = service.status.lowercase() == "transfer_pending" || domain?.status == "transfer_pending"

/** One word and one dot, from the registrar first, then from the account. */
fun domainState(service: Service, domain: Domain?, nowMillis: Long, expiresAtMillis: Long?): ServiceState {
    val own = service.status.lowercase()
    val status = when {
        ServiceState.ended(service) || own == "suspended" -> own
        domain?.status in over || own in over -> "expired"
        transferring(service, domain) -> "pending"
        else -> own
    }
    return ServiceState.of(service.copy(status = status), null, nowMillis, expiresAtMillis)
}
