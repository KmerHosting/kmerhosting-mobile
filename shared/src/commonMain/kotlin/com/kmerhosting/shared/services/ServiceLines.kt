package com.kmerhosting.shared.services

import com.kmerhosting.shared.account.Service
import com.kmerhosting.shared.account.ServiceState
import com.kmerhosting.shared.account.StatusGroup
import com.kmerhosting.shared.store.AccountData

/** A service as the lists show it: its state, and its next date when there is one to say. */
data class ServiceLine(
    val service: Service,
    val state: ServiceState,
    /** Next renewal or expiry. Null when it is unknown, past, or without meaning (free, suspended, ended). */
    val date: Long? = null,
    /** Automatic renewal is off or a cancellation is planned: the service ends on [date]. */
    val expires: Boolean = false,
) {
    val ended: Boolean get() = state.group == StatusGroup.Ended
}

/** Free services never renew and never expire. A price that is not known says nothing. */
internal fun AccountData.isFree(service: Service): Boolean = service.free || renewalOf(service)?.renewalPriceUsd == 0.0

/** Every service of the account, in the order of the server. [millis] reads a date of the server. */
fun serviceLines(data: AccountData, now: Long, millis: (String?) -> Long?): List<ServiceLine> = data.summary.services.map { listed ->
    // The renewals turn automatic renewal off for free servers; the summary does not.
    val service = data.renewalOf(listed)?.let { listed.copy(autoRenew = it.autoRenew) } ?: listed
    val ends = millis(service.cancelAt)
    val date = ends ?: millis(service.renewsAt)
    val state = ServiceState.of(service, data.liveOf(service), now, date)
    val dated = date != null && date >= now && !data.isFree(service) && (state.group == StatusGroup.Active || state.group == StatusGroup.Stopped || state.expiresSoon)
    ServiceLine(service, state, date.takeIf { dated }, dated && (ends != null || !service.autoRenew))
}

private val ServiceState.expiresSoon get() = word == "Expires soon"
