package com.kmerhosting.shared.domains

import com.kmerhosting.shared.net.ApiError

/**
 * The same questions to both domain services. A write never repeats itself and returns the zone as it
 * is after the change, without reading it again.
 */
internal interface DomainProvider {
    val abilities: DnsAbilities

    suspend fun domain(): Domain

    /** [refresh] asks the registrar even when the server just did. */
    suspend fun zone(refresh: Boolean = false): Zone
    suspend fun apply(zone: Zone, change: DnsChange): Zone

    /** Asks the registrar for the latest dates and options. Returns false when there is nothing to ask. */
    suspend fun sync(): Boolean = false
}

/** The new record is saved but the one it replaces is still there. */
internal fun oldRecordLeft(cause: ApiError) = ApiError(DomainErrors.OLD_RECORD_LEFT, cause.text, cause.status)

object DomainErrors {
    const val OLD_RECORD_LEFT = "old_record_left"

    /** Nobody can tell yet whether the change was made. */
    const val UNCONFIRMED = "unconfirmed"
    const val RECORD_GONE = "dns_record_not_found"

    /** Kept by KmerHosting for the email of the domain. */
    const val MANAGED = "managed_dns_record"
    const val NOT_CONNECTED = "provider_not_connected"
    const val ZONE_UNAVAILABLE = "zone_unavailable"
}
